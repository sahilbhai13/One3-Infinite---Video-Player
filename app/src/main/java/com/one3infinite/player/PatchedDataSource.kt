package com.one3infinite.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Reads a local file for ExoPlayer. For the one file that has an [MkvFix.Plan] it serves the repaired
 * "virtual" header; every other uri (for example a subtitle file) is read as it is.
 */
class PatchedDataSource(
    private val ctx: Context,
    private val plan: MkvFix.Plan,
    private val planUri: Uri
) : BaseDataSource(false) {
    private var pfd: ParcelFileDescriptor? = null
    private var ch: FileChannel? = null
    private var uri: Uri? = null
    private var activePlan: MkvFix.Plan? = null
    private var pos = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val f = ctx.contentResolver.openFileDescriptor(dataSpec.uri, "r") ?: throw IOException("Cannot open " + dataSpec.uri)
        pfd = f
        val c = FileInputStream(f.fileDescriptor).channel
        ch = c
        activePlan = if (dataSpec.uri == planUri) plan else null
        val total = c.size()
        pos = dataSpec.position
        remaining = if (dataSpec.length == C.LENGTH_UNSET.toLong()) maxOf(total - pos, 0L) else dataSpec.length
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val c = ch ?: throw IOException("Not open")
        val want = minOf(length.toLong(), remaining).toInt()
        val p = activePlan
        val n = if (p != null) p.read(c, pos, buffer, offset, want) else c.read(ByteBuffer.wrap(buffer, offset, want), pos)
        if (n <= 0) return C.RESULT_END_OF_INPUT
        pos += n
        remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        try { ch?.close() } catch (_: Throwable) { }
        try { pfd?.close() } catch (_: Throwable) { }
        ch = null; pfd = null; uri = null
        if (opened) { opened = false; transferEnded() }
    }
}
