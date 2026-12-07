package com.one3infinite.player

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.view.MotionEvent
import android.view.GestureDetector
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.Media as VlcMedia

/** Fallback player that uses the LibVLC engine (plays almost every format, 4K, 10-bit, HEVC). */
class VlcActivity : Activity() {
    private var lib: LibVLC? = null
    private var mp: MediaPlayer? = null
    private var pfd: ParcelFileDescriptor? = null
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var sv: SurfaceView
    private lateinit var topBar: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var seek: SeekBar
    private lateinit var posTv: TextView
    private lateinit var durTv: TextView
    private lateinit var playBtn: ImageButton
    private lateinit var cur: Cur
    private var length = 0L
    private var dragging = false
    private var started = false
    private var startMs = 0L
    private var aspect = 0
    private var uriKey = ""
    private val hideRun = Runnable { if (!dragging) { topBar.visibility = View.GONE; bottomBar.visibility = View.GONE } }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0L)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    private fun glassBg(r: Int) = GradientDrawable().apply {
        cornerRadius = dp(r).toFloat(); setColor(0x55000000); setStroke(dp(1), A(cur.gold, 0.45f))
    }

    private fun textBtn(label: String, onClick: (View) -> Unit) = TextView(this).apply {
        text = label; setTextColor(cur.text); textSize = 13f; gravity = Gravity.CENTER
        setPadding(dp(14), dp(10), dp(14), dp(10)); background = glassBg(20)
        setOnClickListener { try { onClick(it) } catch (e: Throwable) { toast("Error: ${e.javaClass.simpleName}") } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sp = getSharedPreferences("settings", Context.MODE_PRIVATE)
        cur = Cur(THEMES[sp.getInt("theme", 0).coerceIn(0, THEMES.size - 1)], sp.getInt("acc", 0), 1f)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        sv = SurfaceView(this)
        root.addView(sv, FrameLayout.LayoutParams(-1, -1))

        topBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xB3000000.toInt(), 0x00000000))
            setPadding(dp(12), dp(24), dp(12), dp(24))
        }
        topBar.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_back); setColorFilter(cur.text); background = glassBg(22)
            setPadding(dp(10), dp(10), dp(10), dp(10)); setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        topBar.addView(TextView(this).apply {
            text = intent.getStringExtra("title") ?: "VLC engine"; setTextColor(cur.text); textSize = 15f; maxLines = 2
            setPadding(dp(12), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        topBar.addView(TextView(this).apply { text = "VLC"; setTextColor(cur.gold); textSize = 12f })
        root.addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, 0x80000000.toInt()))
            setPadding(dp(14), dp(18), dp(14), dp(16))
        }
        posTv = TextView(this).apply { text = "0:00"; setTextColor(cur.text); textSize = 12f }
        durTv = TextView(this).apply { text = "--:--"; setTextColor(cur.text); textSize = 12f }
        seek = SeekBar(this).apply {
            max = 1000
            progressTintList = android.content.res.ColorStateList.valueOf(cur.gold)
            thumbTintList = android.content.res.ColorStateList.valueOf(cur.gold)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser && length > 0) posTv.text = fmt(length * p / 1000)
                }
                override fun onStartTrackingTouch(s: SeekBar?) { dragging = true; handler.removeCallbacks(hideRun) }
                override fun onStopTrackingTouch(s: SeekBar?) {
                    dragging = false
                    if (length > 0) mp?.setTime(length * (s?.progress ?: 0) / 1000)
                    schedule()
                }
            })
        }
        val timeRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        timeRow.addView(posTv); timeRow.addView(seek, LinearLayout.LayoutParams(0, -2, 1f)); timeRow.addView(durTv)
        bottomBar.addView(timeRow)

        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        row.addView(textBtn("Audio") { v -> trackMenu(v, true) })
        row.addView(textBtn("-10") { mp?.let { p -> p.setTime((p.getTime() - 10000).coerceAtLeast(0)) } }, margin())
        playBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_media_pause); setColorFilter(cur.text)
            background = glassBg(30); setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnClickListener { mp?.let { p -> if (p.isPlaying()) p.pause() else p.play() }; schedule() }
        }
        row.addView(playBtn, LinearLayout.LayoutParams(dp(60), dp(60)).apply { setMargins(dp(8), 0, dp(8), 0) })
        row.addView(textBtn("+10") { mp?.let { p -> p.setTime((p.getTime() + 10000).coerceAtMost(if (length > 0) length else Long.MAX_VALUE)) } }, margin())
        row.addView(textBtn("Subs") { v -> trackMenu(v, false) }, margin())
        row.addView(textBtn("Aspect") { cycleAspect() }, margin())
        row.addView(textBtn("Speed") { v -> speedMenu(v) }, margin())
        bottomBar.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        root.addView(bottomBar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)

        val gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val show = bottomBar.visibility != View.VISIBLE
                topBar.visibility = if (show) View.VISIBLE else View.GONE
                bottomBar.visibility = if (show) View.VISIBLE else View.GONE
                if (show) schedule()
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val p = mp ?: return true
                val w = sv.width
                if (e.x < w / 3f) p.setTime((p.getTime() - 10000).coerceAtLeast(0))
                else if (e.x > w * 2f / 3f) p.setTime(p.getTime() + 10000)
                else if (p.isPlaying()) p.pause() else p.play()
                return true
            }
        })
        root.setOnTouchListener { _, ev -> gd.onTouchEvent(ev); true }
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE

        val uri = intent.data
        if (uri == null) { finish(); return }
        uriKey = uri.toString()
        startMs = intent.getLongExtra("pos", 0L)
        try { startPlayback(uri) } catch (e: Throwable) { toast("VLC engine failed: ${e.javaClass.simpleName}"); finish() }
        schedule()
    }

    private fun margin() = LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(4), 0, dp(4), 0) }

    private fun schedule() { handler.removeCallbacks(hideRun); handler.postDelayed(hideRun, 4000) }

    private fun startPlayback(uri: Uri) {
        val args = arrayListOf("--file-caching=3000")
        val l = LibVLC(this, args)
        lib = l
        val p = MediaPlayer(l)
        mp = p
        val vout = p.getVLCVout()
        vout.setVideoView(sv)
        vout.attachViews()
        sv.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            if (mp != null && right > left && bottom > top) try { vout.setWindowSize(right - left, bottom - top) } catch (_: Throwable) { }
        }
        val m = if (uri.scheme == "content") {
            val f = contentResolver.openFileDescriptor(uri, "r")
            pfd = f
            VlcMedia(l, f!!.fileDescriptor)
        } else VlcMedia(l, uri)
        m.setHWDecoderEnabled(true, false)
        p.setMedia(m)
        m.release()
        p.setEventListener(MediaPlayer.EventListener { ev -> onVlc(ev) })
        p.play()
    }

    private fun onVlc(ev: MediaPlayer.Event) {
        when (ev.type) {
            MediaPlayer.Event.Playing -> {
                playBtn.setImageResource(android.R.drawable.ic_media_pause)
                if (!started) { started = true; if (startMs > 5000) mp?.setTime(startMs) }
            }
            MediaPlayer.Event.Paused -> playBtn.setImageResource(android.R.drawable.ic_media_play)
            MediaPlayer.Event.LengthChanged -> { length = ev.lengthChanged; durTv.text = fmt(length) }
            MediaPlayer.Event.TimeChanged -> if (!dragging) {
                posTv.text = fmt(ev.timeChanged)
                if (length > 0) seek.progress = (ev.timeChanged * 1000 / length).toInt()
            }
            MediaPlayer.Event.EndReached -> finish()
            MediaPlayer.Event.EncounteredError -> toast("VLC engine could not play this file")
        }
    }

    private fun trackMenu(anchor: View, audio: Boolean) {
        val p = mp ?: return
        val tracks = (if (audio) p.getAudioTracks() else p.getSpuTracks()) ?: return
        val pm = PopupMenu(this, anchor)
        for ((i, t) in tracks.withIndex()) pm.menu.add(0, i, i, t.name ?: "Track ${t.id}")
        pm.setOnMenuItemClickListener { item ->
            val t = tracks[item.itemId]
            if (audio) p.setAudioTrack(t.id) else p.setSpuTrack(t.id)
            true
        }
        pm.show()
    }

    private fun speedMenu(anchor: View) {
        val p = mp ?: return
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        val pm = PopupMenu(this, anchor)
        for ((i, s) in speeds.withIndex()) pm.menu.add(0, i, i, "${s}x")
        pm.setOnMenuItemClickListener { item -> p.setRate(speeds[item.itemId]); true }
        pm.show()
    }

    private fun cycleAspect() {
        val p = mp ?: return
        aspect = (aspect + 1) % 4
        when (aspect) {
            0 -> { p.setAspectRatio(null); p.setScale(0f) }
            1 -> p.setAspectRatio("16:9")
            2 -> p.setAspectRatio("4:3")
            else -> p.setAspectRatio("${sv.width}:${sv.height}")
        }
        toast(arrayOf("Fit", "16:9", "4:3", "Fill screen")[aspect])
    }

    override fun onStop() {
        super.onStop()
        val p = mp
        if (p != null) {
            val t = p.getTime()
            val e = getSharedPreferences("resume", Context.MODE_PRIVATE).edit()
            if (t > 5000 && (length <= 0 || t < length * 95 / 100)) e.putLong(uriKey, t) else e.remove(uriKey)
            e.apply()
            p.pause()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        val p = mp
        val l = lib
        val f = pfd
        mp = null; lib = null; pfd = null
        if (p != null) {
            try { p.setEventListener(null) } catch (_: Throwable) { }
            try { p.getVLCVout().detachViews() } catch (_: Throwable) { }
        }
        // stop/release can block for a while; do it off the UI thread so the app does not freeze
        Thread {
            try { p?.stop() } catch (_: Throwable) { }
            try { p?.release() } catch (_: Throwable) { }
            try { l?.release() } catch (_: Throwable) { }
            try { f?.close() } catch (_: Throwable) { }
        }.start()
        super.onDestroy()
    }
}
