package com.one3infinite.player

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Some MKV files keep their Tracks (and the Cues seek index) at the very END of the file and do not point to the
 * Cues from the first SeekHead. Players that read the file front to back must then read the whole file before they
 * know the tracks (slow start) and cannot seek. This builds a small "virtual view" of the same file in which the
 * header area (same length as before) holds SeekHead + Info + Tracks, and the old Tracks is blanked out.
 * Every byte offset stays identical, so the original Cues keep working. The file on disk is never changed.
 */
object MkvFix {
    class Patch(val start: Long, val data: ByteArray)
    class Plan(val size: Long, val patches: List<Patch>) {
        /** Reads from the virtual file at [pos]. Returns bytes read, or -1 at the end. */
        fun read(ch: FileChannel, pos: Long, dst: ByteArray, off: Int, len: Int): Int {
            if (pos >= size) return -1
            for (p in patches) {
                val pe = p.start + p.data.size
                if (pos >= p.start && pos < pe) {
                    val n = minOf(len.toLong(), pe - pos).toInt()
                    System.arraycopy(p.data, (pos - p.start).toInt(), dst, off, n)
                    return n
                }
            }
            var limit = size - pos
            for (p in patches) if (p.start > pos) limit = minOf(limit, p.start - pos)
            val n = minOf(len.toLong(), limit).toInt()
            if (n <= 0) return -1
            return ch.read(ByteBuffer.wrap(dst, off, n), pos)
        }
    }

    private class Span(val pos: Long, val len: Long)

    private fun sizeVint(n: Long): ByteArray {
        var len = 1
        while (len < 8 && n >= (1L shl (7 * len)) - 1) len++
        val out = ByteArray(len)
        var v = n
        for (i in len - 1 downTo 0) { out[i] = (v and 0xFF).toByte(); v = v shr 8 }
        out[0] = (out[0].toInt() or (0x80 shr (len - 1))).toByte()
        return out
    }

    private fun element(id: IntArray, content: ByteArray): ByteArray {
        val idb = ByteArray(id.size) { id[it].toByte() }
        return idb + sizeVint(content.size.toLong()) + content
    }

    private fun voidOf(total: Int): ByteArray {
        if (total <= 0) return ByteArray(0)
        val b = ByteArray(total)
        b[0] = 0xEC.toByte()
        if (total <= 128) {
            b[1] = (0x80 or (total - 2)).toByte()
        } else {
            b[1] = 0x01
            var v = (total - 9).toLong()
            for (i in 8 downTo 2) { b[i] = (v and 0xFF).toByte(); v = v shr 8 }
        }
        return b
    }

    private fun seekHeadForCues(cuesRelPos: Long): ByteArray {
        val pos = ByteArray(8)
        var v = cuesRelPos
        for (i in 7 downTo 0) { pos[i] = (v and 0xFF).toByte(); v = v shr 8 }
        val seekId = element(intArrayOf(0x53, 0xAB), byteArrayOf(0x1C, 0x53, 0xBB.toByte(), 0x6B))
        val seekPos = element(intArrayOf(0x53, 0xAC), pos)
        val seek = element(intArrayOf(0x4D, 0xBB), seekId + seekPos)
        return element(intArrayOf(0x11, 0x4D, 0x9B, 0x74), seek)
    }

    /** Returns a plan only when the file really needs the fix; null means "play it as it is". */
    fun analyze(ch: FileChannel): Plan? {
        val size = ch.size()
        val head = MkvScan.el(ch, 0L, size) ?: return null
        if (head.id != 0x1A45DFA3L || head.size < 0) return null
        val seg = MkvScan.el(ch, head.dataStart + head.size, size) ?: return null
        if (seg.id != 0x18538067L) return null
        val segStart = seg.dataStart
        val end = if (seg.size < 0) size else minOf(size, seg.dataStart + seg.size)
        var pos = segStart
        var firstCluster = -1L
        var info: Span? = null
        var tracks: Span? = null
        var cues: Span? = null
        var preludeHasCues = false
        var guard = 0
        while (pos < end && guard++ < 400000) {
            val e = MkvScan.el(ch, pos, end) ?: break
            val sp = Span(pos, (e.dataStart - pos) + maxOf(e.size, 0L))
            when (e.id) {
                0x1F43B675L -> if (firstCluster < 0) firstCluster = pos
                0x1549A966L -> if (info == null) info = sp
                0x1654AE6BL -> if (tracks == null) tracks = sp
                0x1C53BB6BL -> if (cues == null) cues = sp
                0x114D9B74L -> if (firstCluster < 0 && e.size > 0) {
                    MkvScan.children(ch, e.dataStart, e.dataStart + e.size, 64) { s ->
                        if (s.id == 0x4DBBL) MkvScan.children(ch, s.dataStart, s.dataStart + maxOf(s.size, 0L), 4) { x ->
                            if (x.id == 0x53ABL) {
                                var sid = 0L
                                for (b in MkvScan.readBytes(ch, x.dataStart, minOf(x.size, 4L).toInt())) sid = (sid shl 8) or (b.toLong() and 0xFF)
                                if (sid == 0x1C53BB6BL) preludeHasCues = true
                            }
                        }
                    }
                }
            }
            if (e.size < 0) return null
            pos = e.dataStart + e.size
        }
        val t = tracks ?: return null
        val i = info ?: return null
        if (firstCluster <= segStart) return null
        val tracksAtEnd = t.pos > firstCluster
        val cuesHidden = cues != null && !preludeHasCues && cues.pos > firstCluster
        if (!tracksAtEnd && !cuesHidden) return null
        if (t.len > 16L * 1024 * 1024 || i.len > 1024 * 1024) return null

        val preludeLen = firstCluster - segStart
        val seekHead = if (cues != null) seekHeadForCues(cues.pos - segStart) else ByteArray(0)
        val infoBytes = MkvScan.readBytes(ch, i.pos, i.len.toInt())
        val tracksBytes = MkvScan.readBytes(ch, t.pos, t.len.toInt())
        val used = seekHead.size.toLong() + infoBytes.size + tracksBytes.size
        val fill = preludeLen - used
        if (fill < 0 || fill == 1L) return null
        val prelude = seekHead + infoBytes + tracksBytes + voidOf(fill.toInt())
        if (prelude.size.toLong() != preludeLen) return null

        val patches = ArrayList<Patch>()
        patches.add(Patch(segStart, prelude))
        if (tracksAtEnd) patches.add(Patch(t.pos, voidOf(t.len.toInt())))
        patches.sortBy { it.start }
        return Plan(size, patches)
    }
}
