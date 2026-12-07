package com.one3infinite.player

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Reads only the top-level layout of an MKV file (no decoding) to show why a player may struggle with it. */
object MkvScan {
    internal class El(val id: Long, val dataStart: Long, val size: Long)

    private val names: Map<Long, String> = mapOf(
        0x1A45DFA3L to "EBML", 0x18538067L to "Segment", 0x114D9B74L to "SeekHead", 0x1549A966L to "Info",
        0x1654AE6BL to "Tracks", 0x1C53BB6BL to "Cues", 0x1F43B675L to "Cluster", 0x1254C367L to "Tags",
        0x1941A469L to "Attachments", 0x1043A770L to "Chapters", 0xECL to "Void"
    )

    internal fun el(ch: FileChannel, pos: Long, limit: Long): El? {
        if (pos < 0 || pos >= limit) return null
        val buf = ByteBuffer.allocate(16)
        val n = ch.read(buf, pos)
        if (n < 2) return null
        val a = buf.array()
        val idLen = Integer.numberOfLeadingZeros(a[0].toInt() and 0xFF) - 24 + 1
        if (idLen < 1 || idLen > 4 || n < idLen + 1) return null
        var id = 0L
        for (i in 0 until idLen) id = (id shl 8) or (a[i].toLong() and 0xFF)
        val sLen = Integer.numberOfLeadingZeros(a[idLen].toInt() and 0xFF) - 24 + 1
        if (sLen < 1 || sLen > 8 || n < idLen + sLen) return null
        val mask = (1L shl (8 - sLen)) - 1
        var sv = (a[idLen].toLong() and 0xFF) and mask
        var allOnes = sv == mask
        for (i in 1 until sLen) {
            val bt = a[idLen + i].toLong() and 0xFF
            sv = (sv shl 8) or bt
            if (bt != 0xFFL) allOnes = false
        }
        return El(id, pos + idLen + sLen, if (allOnes) -1L else sv)
    }

    internal fun readBytes(ch: FileChannel, pos: Long, len: Int): ByteArray {
        val buf = ByteBuffer.allocate(maxOf(len, 0))
        ch.read(buf, pos)
        return buf.array()
    }

    internal fun readUInt(ch: FileChannel, e: El): Long {
        if (e.size < 1 || e.size > 8) return -1L
        var v = 0L
        for (b in readBytes(ch, e.dataStart, e.size.toInt())) v = (v shl 8) or (b.toLong() and 0xFF)
        return v
    }

    private fun mb(x: Long): String = if (x >= 1048576L) "%.1fMB".format(x / 1048576.0) else "${x}B"

    internal fun children(ch: FileChannel, start: Long, end: Long, max: Int, cb: (El) -> Unit) {
        var pos = start
        var guard = 0
        while (pos < end && guard++ < max) {
            val e = el(ch, pos, end) ?: break
            cb(e)
            if (e.size < 0) break
            pos = e.dataStart + e.size
        }
    }

    private fun tracks(ch: FileChannel, t: El, fileSize: Long, sb: StringBuilder) {
        val end = if (t.size < 0) fileSize else minOf(fileSize, t.dataStart + t.size)
        children(ch, t.dataStart, end, 64) { te ->
            if (te.id != 0xAEL) return@children
            var num = -1L; var type = -1L; var codec = "?"; var enc = "none"; var w = -1L; var h = -1L
            children(ch, te.dataStart, minOf(end, te.dataStart + maxOf(te.size, 0L)), 64) { f ->
                when (f.id) {
                    0xD7L -> num = readUInt(ch, f)
                    0x83L -> type = readUInt(ch, f)
                    0x86L -> codec = String(readBytes(ch, f.dataStart, minOf(f.size, 40L).toInt()), Charsets.US_ASCII).trim { it.code == 0 }
                    0xE0L -> children(ch, f.dataStart, f.dataStart + maxOf(f.size, 0L), 16) { v ->
                        if (v.id == 0xB0L) w = readUInt(ch, v)
                        if (v.id == 0xBAL) h = readUInt(ch, v)
                    }
                    0x6D80L -> {
                        enc = "ENCODED"
                        children(ch, f.dataStart, f.dataStart + maxOf(f.size, 0L), 8) { ce ->
                            if (ce.id == 0x6240L) children(ch, ce.dataStart, ce.dataStart + maxOf(ce.size, 0L), 8) { x ->
                                if (x.id == 0x5034L) children(ch, x.dataStart, x.dataStart + maxOf(x.size, 0L), 4) { c ->
                                    if (c.id == 0x4254L) enc = "compression algo=" + readUInt(ch, c) + " (3=header-stripping, 0=zlib)"
                                }
                                if (x.id == 0x5035L) enc = "ENCRYPTED"
                            }
                        }
                    }
                }
            }
            val tn = when (type) { 1L -> "video"; 2L -> "audio"; 17L -> "sub"; else -> "type$type" }
            sb.append("  track #$num $tn $codec${if (w > 0) " ${w}x$h" else ""}  content-encoding=$enc\n")
        }
    }

    fun scan(ch: FileChannel): String {
        val sb = StringBuilder("MKV STRUCTURE\n")
        val size = ch.size()
        val head = el(ch, 0L, size)
        if (head == null || head.id != 0x1A45DFA3L) return sb.append("  not an EBML file\n").toString()
        val seg = el(ch, head.dataStart + head.size, size)
        if (seg == null || seg.id != 0x18538067L) return sb.append("  Segment not found right after the EBML header\n").toString()
        val declaredEnd = if (seg.size < 0) -1L else seg.dataStart + seg.size
        sb.append("  Segment starts at ${seg.dataStart}, size ${if (seg.size < 0) "UNKNOWN (live-style file)" else mb(seg.size)}")
        if (declaredEnd > size) sb.append("  -> FILE IS TRUNCATED (segment says ${mb(declaredEnd)}, file is ${mb(size)})")
        sb.append('\n')
        val end = if (declaredEnd in 1..size) declaredEnd else size
        var pos = seg.dataStart
        var clusters = 0
        var firstCluster = -1L
        var lastCluster = -1L
        var cuesAt = -1L
        var stopped = ""
        var guard = 0
        val lines = ArrayList<String>()
        while (pos < end && guard++ < 200000) {
            val e = el(ch, pos, end)
            if (e == null) { stopped = "unreadable element at ${mb(pos)}"; break }
            val name = names[e.id] ?: "id=0x%X".format(e.id)
            if (e.id == 0x1F43B675L) {
                clusters++
                if (firstCluster < 0) firstCluster = pos
                lastCluster = pos
            } else {
                if (e.id == 0x1C53BB6BL) cuesAt = pos
                if (lines.size < 28) lines.add("  $name at ${mb(pos)} size ${if (e.size < 0) "unknown" else mb(e.size)}")
                if (e.id == 0x114D9B74L && e.size > 0) {
                    children(ch, e.dataStart, e.dataStart + e.size, 40) { s ->
                        if (s.id == 0x4DBBL) {
                            var sid = -1L; var sp = -1L
                            children(ch, s.dataStart, s.dataStart + maxOf(s.size, 0L), 4) { x ->
                                if (x.id == 0x53ABL) { sid = 0L; for (b in readBytes(ch, x.dataStart, minOf(x.size, 4L).toInt())) sid = (sid shl 8) or (b.toLong() and 0xFF) }
                                if (x.id == 0x53ACL) sp = readUInt(ch, x)
                            }
                            lines.add("    SeekHead points to ${names[sid] ?: "id=0x%X".format(sid)} at ${mb(sp + seg.dataStart)}")
                        }
                    }
                }
                if (e.id == 0x1654AE6BL) { val tb = StringBuilder(); tracks(ch, e, size, tb); lines.add(tb.toString().trimEnd('\n')) }
            }
            if (e.size < 0) { stopped = "$name has unknown size, cannot skip it"; break }
            pos = e.dataStart + e.size
        }
        for (l in lines) sb.append(l).append('\n')
        sb.append("  Clusters: $clusters")
        if (clusters > 0) sb.append("  (first at ${mb(firstCluster)}, last at ${mb(lastCluster)})")
        sb.append('\n')
        sb.append(if (cuesAt >= 0) "  Cues (seek index): FOUND at ${mb(cuesAt)}\n" else "  Cues (seek index): MISSING -> players cannot seek properly in this file\n")
        if (stopped.isNotEmpty()) sb.append("  scan stopped: $stopped\n")
        return sb.toString()
    }
}
