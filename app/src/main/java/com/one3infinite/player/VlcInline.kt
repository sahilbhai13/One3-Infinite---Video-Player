package com.one3infinite.player

import android.app.Activity
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.SurfaceView
import android.widget.FrameLayout
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.Media as VlcMedia

/** Runs the LibVLC engine inside the main player screen (same screen and same controls, no separate page). */
class VlcInline(private val act: Activity) {
    private var lib: LibVLC? = null
    private var mp: MediaPlayer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var sv: SurfaceView? = null
    private var box: FrameLayout? = null
    private var len = 0L
    private var startMs = 0L
    private var started = false
    var onEnded: (() -> Unit)? = null
    var onProblem: ((String) -> Unit)? = null

    val active: Boolean get() = mp != null

    private val libLock = Any()
    var volume = 100
    private var eqPre = 0f
    private var eqAmps: FloatArray? = null

    private fun ensureLib(): LibVLC = synchronized(libLock) {
        val cur = lib
        if (cur != null) cur
        else {
            val made = try {
                LibVLC(act.applicationContext, arrayListOf("--file-caching=300", "--no-stats", "--no-osd"))
            } catch (_: Throwable) {
                LibVLC(act.applicationContext, arrayListOf("--file-caching=300"))
            }
            lib = made
            made
        }
    }

    /** Creates the LibVLC instance in the background so the first VLC video starts quickly. */
    fun warmUp() {
        if (lib != null) return
        Thread { try { ensureLib() } catch (_: Throwable) { } }.start()
    }

    fun bandCount(): Int = try { MediaPlayer.Equalizer.getBandCount() } catch (_: Throwable) { 0 }
    fun bandFreq(i: Int): Float = try { MediaPlayer.Equalizer.getBandFrequency(i) } catch (_: Throwable) { 0f }
    fun presetCount(): Int = try { MediaPlayer.Equalizer.getPresetCount() } catch (_: Throwable) { 0 }
    fun presetName(i: Int): String = try { MediaPlayer.Equalizer.getPresetName(i) ?: "Preset $i" } catch (_: Throwable) { "Preset $i" }
    fun presetAmps(i: Int): Pair<Float, FloatArray>? = try {
        val e = MediaPlayer.Equalizer.createFromPreset(i)
        Pair(e.getPreAmp(), FloatArray(bandCount()) { e.getAmp(it) })
    } catch (_: Throwable) { null }

    fun setEq(pre: Float, amps: FloatArray?) { eqPre = pre; eqAmps = amps; pushEq() }

    private fun pushEq() {
        val p = mp ?: return
        try {
            val a = eqAmps
            if (a == null) p.setEqualizer(null)
            else {
                val e = MediaPlayer.Equalizer.create()
                e.setPreAmp(eqPre)
                for (i in a.indices) e.setAmp(i, a[i])
                p.setEqualizer(e)
            }
        } catch (_: Throwable) { }
    }

    fun setVolumePct(v: Int) {
        volume = v.coerceIn(0, 200)
        try { mp?.setVolume(volume) } catch (_: Throwable) { }
    }

    fun start(container: FrameLayout, uri: Uri, startAt: Long) {
        stop()
        box = container
        startMs = startAt
        started = false
        len = 0L
        val v = SurfaceView(act)
        sv = v
        container.addView(v, 1, FrameLayout.LayoutParams(-1, -1))
        // one LibVLC instance is kept for the whole session: creating it for every video is what made starts slow
        val l = ensureLib()
        val p = MediaPlayer(l)
        mp = p
        val vout = p.getVLCVout()
        vout.setVideoView(v)
        vout.attachViews()
        v.addOnLayoutChangeListener { _, a, b, c, d, _, _, _, _ ->
            if (mp === p && c > a && d > b) try { vout.setWindowSize(c - a, d - b) } catch (_: Throwable) { }
        }
        val m = if (uri.scheme == "content") {
            val f = act.contentResolver.openFileDescriptor(uri, "r")
            pfd = f
            VlcMedia(l, f!!.fileDescriptor)
        } else VlcMedia(l, uri)
        m.setHWDecoderEnabled(true, false)
        p.setMedia(m)
        m.release()
        p.setEventListener(MediaPlayer.EventListener { ev -> onEvent(p, ev) })
        p.play()
        pushEq()
        try { p.setVolume(volume) } catch (_: Throwable) { }
    }

    private fun onEvent(p: MediaPlayer, ev: MediaPlayer.Event) {
        if (mp !== p) return
        when (ev.type) {
            MediaPlayer.Event.Playing -> if (!started) {
                started = true
                pushEq()
                try { p.setVolume(volume) } catch (_: Throwable) { }
                if (startMs > 5000) p.setTime(startMs)
            }
            MediaPlayer.Event.LengthChanged -> len = ev.lengthChanged
            MediaPlayer.Event.EndReached -> onEnded?.invoke()
            MediaPlayer.Event.EncounteredError -> onProblem?.invoke("VLC engine could not play this file")
        }
    }

    fun time(): Long = try { mp?.getTime() ?: 0L } catch (_: Throwable) { 0L }
    fun length(): Long = if (len > 0) len else try { mp?.getLength() ?: 0L } catch (_: Throwable) { 0L }
    fun isPlaying(): Boolean = try { mp?.isPlaying() ?: false } catch (_: Throwable) { false }
    fun toggle() { val p = mp ?: return; if (p.isPlaying()) p.pause() else p.play() }
    fun pause() { try { mp?.pause() } catch (_: Throwable) { } }
    fun seekTo(ms: Long) { val d = length(); try { mp?.setTime(if (d > 0) ms.coerceIn(0L, d) else maxOf(ms, 0L)) } catch (_: Throwable) { } }
    fun setRate(r: Float) { try { mp?.setRate(r) } catch (_: Throwable) { } }

    fun audioTracks(): List<Pair<Int, String>> =
        try { mp?.getAudioTracks()?.map { it.id to (it.name ?: "Track ${it.id}") } ?: emptyList() } catch (_: Throwable) { emptyList() }
    fun spuTracks(): List<Pair<Int, String>> =
        try { mp?.getSpuTracks()?.map { it.id to (it.name ?: "Track ${it.id}") } ?: emptyList() } catch (_: Throwable) { emptyList() }
    fun setAudio(id: Int) { try { mp?.setAudioTrack(id) } catch (_: Throwable) { } }
    fun setSpu(id: Int) { try { mp?.setSpuTrack(id) } catch (_: Throwable) { } }

    /** 0 = fit, 3 = 16:9, 4 = 4:3, anything else = fill the screen. */
    fun aspect(mode: Int) {
        val p = mp ?: return
        val s = sv
        try {
            when (mode) {
                0 -> { p.setAspectRatio(null); p.setScale(0f) }
                3 -> p.setAspectRatio("16:9")
                4 -> p.setAspectRatio("4:3")
                else -> if (s != null && s.width > 0 && s.height > 0) p.setAspectRatio("${s.width}:${s.height}")
            }
        } catch (_: Throwable) { }
    }

    fun stop() = teardown(false)

    /** Call once when the screen is closed: also frees the shared LibVLC instance. */
    fun release() = teardown(true)

    private fun teardown(releaseLib: Boolean) {
        val p = mp
        val l = if (releaseLib) synchronized(libLock) { val x = lib; lib = null; x } else null
        val f = pfd
        val v = sv
        val c = box
        mp = null; pfd = null; sv = null; box = null
        if (p != null) {
            try { p.setEventListener(null) } catch (_: Throwable) { }
            try { p.getVLCVout().detachViews() } catch (_: Throwable) { }
        }
        if (v != null) try { c?.removeView(v) } catch (_: Throwable) { }
        // stop/release can block for a while; keep it off the UI thread so the app never freezes
        Thread {
            try { p?.stop() } catch (_: Throwable) { }
            try { p?.release() } catch (_: Throwable) { }
            try { l?.release() } catch (_: Throwable) { }
            try { f?.close() } catch (_: Throwable) { }
        }.start()
    }
}
