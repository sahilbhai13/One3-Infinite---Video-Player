package com.one3infinite.player

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.TextUtils
import android.util.LruCache
import android.util.Size
import android.view.*
import android.widget.*
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.SubtitleView
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import java.util.concurrent.Executors

data class Media(val uri: Uri, val title: String, val dur: Long, val sub: String)

class MainActivity : Activity() {
    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(2)
    private val thumbs = LruCache<String, Bitmap>(80)
    private lateinit var prefs: SharedPreferences

    private lateinit var root: FrameLayout
    private lateinit var libLayer: LinearLayout
    private lateinit var listView: ListView
    private lateinit var emptyView: TextView
    private lateinit var tabVideo: TextView
    private lateinit var tabAudio: TextView
    private lateinit var playerLayer: FrameLayout
    private lateinit var tv: TextureView
    private lateinit var subs: SubtitleView
    private lateinit var controls: PlayerControlView
    private lateinit var topBar: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var osd: TextView
    private lateinit var unlockBtn: TextView
    private lateinit var gd: GestureDetector
    private lateinit var sgd: ScaleGestureDetector

    private var items: List<Media> = emptyList()
    private var showVideo = true
    private var currentUri: Uri? = null

    private var eq: Equalizer? = null
    private var reverb: PresetReverb? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var reverbIdx = 0
    private var bassStrength = 0
    private var virtStrength = 0

    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var videoW = 0
    private var videoH = 0
    private var aspectMode = 0
    private var zoom = 1f
    private var locked = false
    private var gMode = 0
    private var gStart = 0L
    private var gTarget = 0L
    private var volAcc = 0f
    private val hideOsd = Runnable { osd.visibility = View.GONE }
    private val sleepRun = Runnable { player?.pause(); toast("Sleep timer: paused") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("resume", Context.MODE_PRIVATE)
        root = FrameLayout(this)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF2A1B7A.toInt(), 0xFF0B4F5C.toInt(), 0xFF3A1546.toInt())
        )
        buildLibrary()
        buildPlayer()
        setContentView(root)
        initPlayer()
        val d = intent?.data
        if (intent?.action == Intent.ACTION_VIEW && d != null) play(d, null) else startLibrary()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        val d = intent?.data
        if (intent?.action == Intent.ACTION_VIEW && d != null) play(d, null)
    }

    // ---------- Library ----------
    private fun perms(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun hasPerm() = perms().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun startLibrary() {
        if (hasPerm()) loadLibrary() else requestPermissions(perms(), 10)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 10) loadLibrary()
    }

    private fun buildLibrary() {
        libLayer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(30), 0, 0) }
        libLayer.addView(TextView(this).apply {
            text = "One3 Infinite"; setTextColor(Color.WHITE); textSize = 26f
            setTypeface(typeface, Typeface.BOLD); setPadding(dp(20), dp(8), dp(20), 0)
        })
        libLayer.addView(TextView(this).apply {
            text = "Video Player  v${BuildConfig.VERSION_NAME}"; setTextColor(0xCCFFFFFF.toInt()); textSize = 12f
            setPadding(dp(20), 0, dp(20), dp(10))
        })
        val row = LinearLayout(this).apply { setPadding(dp(12), 0, dp(12), dp(10)) }
        tabVideo = pill("Videos") { showVideo = true; loadLibrary() }
        tabAudio = pill("Audio") { showVideo = false; loadLibrary() }
        row.addView(tabVideo, pillLp()); row.addView(tabAudio, pillLp())
        row.addView(pill("Open") { openPicker(1) }, pillLp())
        row.addView(pill("Stream") { askUrl() }, pillLp())
        libLayer.addView(row)
        emptyView = TextView(this).apply {
            text = "No media found.\nAllow storage access, or tap Open to pick a file."
            setTextColor(0xCCFFFFFF.toInt()); gravity = Gravity.CENTER; setPadding(dp(20), dp(40), dp(20), 0)
            visibility = View.GONE
        }
        libLayer.addView(emptyView)
        listView = ListView(this).apply {
            divider = ColorDrawable(0); dividerHeight = dp(8)
            setPadding(dp(12), 0, dp(12), dp(12)); clipToPadding = false
            selector = ColorDrawable(0); cacheColorHint = 0
            adapter = MediaAdapter()
            setOnItemClickListener { _, _, pos, _ -> items.getOrNull(pos)?.let { play(it.uri, it.title) } }
        }
        libLayer.addView(listView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(libLayer, FrameLayout.LayoutParams(-1, -1))
    }

    private fun updateTabs() { tabVideo.alpha = if (showVideo) 1f else 0.55f; tabAudio.alpha = if (showVideo) 0.55f else 1f }

    private fun loadLibrary() {
        updateTabs()
        val video = showVideo
        pool.execute {
            val list = ArrayList<Media>()
            try {
                val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val proj = arrayOf("_id", "_display_name", "duration", if (video) "bucket_display_name" else "artist")
                contentResolver.query(base, proj, null, null, "date_added DESC")?.use { c ->
                    while (c.moveToNext()) {
                        list.add(Media(ContentUris.withAppendedId(base, c.getLong(0)), c.getString(1) ?: "Media", c.getLong(2), c.getString(3) ?: ""))
                    }
                }
            } catch (_: Exception) { }
            runOnUiThread {
                items = list
                (listView.adapter as BaseAdapter).notifyDataSetChanged()
                emptyView.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private inner class MediaAdapter : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val m = items[position]
            val row = (convertView as? LinearLayout) ?: buildRow()
            val iv = row.getChildAt(0) as ImageView
            val col = row.getChildAt(1) as LinearLayout
            (col.getChildAt(0) as TextView).text = m.title
            val pos = prefs.getLong(m.uri.toString(), 0L)
            val pct = if (m.dur > 0 && pos > 0) "  |  ${pos * 100 / m.dur}%" else ""
            (col.getChildAt(1) as TextView).text = "${m.sub}  ${fmt(m.dur)}$pct"
            iv.tag = m.uri
            iv.setImageBitmap(null)
            loadThumb(m, iv)
            return row
        }
    }

    private fun buildRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(8), dp(12), dp(8)); background = glass(20)
        }
        val iv = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0x44000000) }
            clipToOutline = true
        }
        row.addView(iv, LinearLayout.LayoutParams(dp(104), dp(60)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        col.addView(TextView(this).apply { setTextColor(Color.WHITE); textSize = 14f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        col.addView(TextView(this).apply { setTextColor(0xCCFFFFFF.toInt()); textSize = 11f; setPadding(0, dp(3), 0, 0) })
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private fun loadThumb(m: Media, iv: ImageView) {
        val key = m.uri.toString()
        thumbs.get(key)?.let { iv.setImageBitmap(it); return }
        if (Build.VERSION.SDK_INT < 29) return
        pool.execute {
            try {
                val b = contentResolver.loadThumbnail(m.uri, Size(240, 140), null)
                thumbs.put(key, b)
                runOnUiThread { if (iv.tag == m.uri) iv.setImageBitmap(b) }
            } catch (_: Exception) { }
        }
    }

    private fun askUrl() {
        val et = EditText(this).apply { hint = "https://..."; setTextColor(Color.WHITE); setHintTextColor(0x99FFFFFF.toInt()); setSingleLine() }
        val box = column(); box.addView(et)
        glassDialog(AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Play network stream").setView(box)
            .setPositiveButton("Play") { _, _ -> val u = et.text.toString().trim(); if (u.isNotEmpty()) play(Uri.parse(u), u) }
            .setNegativeButton("Cancel", null))
    }

    // ---------- Player ----------
    private fun buildPlayer() {
        playerLayer = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }
        tv = TextureView(this)
        playerLayer.addView(tv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        subs = SubtitleView(this)
        playerLayer.addView(subs, FrameLayout.LayoutParams(-1, -1))

        controls = PlayerControlView(this)
        controls.background = glass(28)
        playerLayer.addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(10), 0, dp(10), dp(14)) })

        topBar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(22); setPadding(dp(4), dp(2), dp(4), dp(2)) }
        topBar.addView(label("<") { backToLibrary() })
        titleView = TextView(this).apply { setTextColor(Color.WHITE); textSize = 13f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        topBar.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        topBar.addView(label("Subs") { showTracks(C.TRACK_TYPE_TEXT, "Subtitles") })
        topBar.addView(label("Audio") { showTracks(C.TRACK_TYPE_AUDIO, "Audio track") })
        topBar.addView(label("Aspect") { cycleAspect() })
        topBar.addView(label("More") { showMore() })
        playerLayer.addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { setMargins(dp(10), dp(28), dp(10), 0) })

        osd = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 18f; gravity = Gravity.CENTER; background = glass(24)
            setPadding(dp(22), dp(12), dp(22), dp(12)); visibility = View.GONE
        }
        playerLayer.addView(osd, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        unlockBtn = TextView(this).apply {
            text = "Unlock"; setTextColor(Color.WHITE); background = glass(22)
            setPadding(dp(20), dp(10), dp(20), dp(10)); visibility = View.GONE
            setOnClickListener { locked = false; visibility = View.GONE; controls.show(); toast("Unlocked") }
        }
        playerLayer.addView(unlockBtn, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(40), dp(16), 0) })
        root.addView(playerLayer, FrameLayout.LayoutParams(-1, -1))

        controls.addVisibilityListener { v -> topBar.visibility = if (locked) View.GONE else v }

        sgd = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (locked) return true
                zoom = (zoom * detector.scaleFactor).coerceIn(1f, 4f)
                tv.scaleX = zoom; tv.scaleY = zoom
                osd("Zoom ${(zoom * 100).toInt()}%")
                return true
            }
        })
        gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean { gMode = 0; return true }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (locked) { unlockBtn.visibility = View.VISIBLE; return true }
                if (controls.visibility == View.VISIBLE) controls.hide() else controls.show()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (locked) return true
                val w = playerLayer.width
                when {
                    e.x < w / 3f -> seekBy(-10000L)
                    e.x > w * 2f / 3f -> seekBy(10000L)
                    else -> player?.let { if (it.isPlaying) it.pause() else it.play() }
                }
                return true
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                val p = player ?: return false
                if (e1 == null || locked) return false
                val w = playerLayer.width.toFloat()
                val h = playerLayer.height.toFloat()
                if (gMode == 0) {
                    gMode = if (Math.abs(e2.x - e1.x) > Math.abs(e2.y - e1.y)) 1 else if (e1.x < w / 2f) 2 else 3
                    gStart = p.currentPosition; gTarget = gStart
                    if (gMode == 3) volAcc = am().getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                    if (gMode == 2) {
                        val lp = window.attributes
                        if (lp.screenBrightness < 0f) { lp.screenBrightness = 0.5f; window.attributes = lp }
                    }
                }
                when (gMode) {
                    1 -> {
                        val dur = p.duration.coerceAtLeast(0L)
                        val delta = ((e2.x - e1.x) / w * 90000f).toLong()
                        gTarget = (gStart + delta).coerceIn(0L, dur)
                        osd("${fmt(gTarget)}   (${if (delta >= 0) "+" else "-"}${Math.abs(delta) / 1000}s)")
                    }
                    2 -> {
                        val lp = window.attributes
                        lp.screenBrightness = (lp.screenBrightness + distanceY / h * 1.2f).coerceIn(0.02f, 1f)
                        window.attributes = lp
                        osd("Brightness ${(lp.screenBrightness * 100).toInt()}%")
                    }
                    3 -> {
                        val mx = am().getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        volAcc = (volAcc + distanceY / h * mx * 1.3f).coerceIn(0f, mx.toFloat())
                        am().setStreamVolume(AudioManager.STREAM_MUSIC, volAcc.toInt(), 0)
                        osd("Volume ${(volAcc / mx * 100).toInt()}%")
                    }
                }
                return true
            }
        })
        playerLayer.setOnTouchListener { _, ev ->
            sgd.onTouchEvent(ev)
            if (!sgd.isInProgress) gd.onTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                if (gMode == 1) player?.seekTo(gTarget)
                gMode = 0
            }
            true
        }
        playerLayer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitVideo() }
    }

    private fun initPlayer() {
        val rf = NextRenderersFactory(applicationContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        val p = ExoPlayer.Builder(this, rf).build()
        p.setVideoTextureView(tv)
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt(); videoH = videoSize.height
                fitVideo()
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { setupEffects(audioSessionId) }
            override fun onCues(cueGroup: CueGroup) { subs.setCues(cueGroup.cues) }
            override fun onPlayerError(error: PlaybackException) { toast("Cannot play: ${error.errorCodeName}") }
        })
        controls.player = p
        player = p
    }

    private fun play(uri: Uri, title: String?) {
        val p = player ?: return
        savePos()
        currentUri = uri
        zoom = 1f; tv.scaleX = 1f; tv.scaleY = 1f; videoW = 0; videoH = 0
        titleView.text = title ?: displayName(uri) ?: "Media"
        p.setMediaItem(MediaItem.fromUri(uri), prefs.getLong(uri.toString(), 0L))
        p.prepare()
        p.playWhenReady = true
        showPlayer(true)
        if (p.audioSessionId != 0) setupEffects(p.audioSessionId)
    }

    private fun showPlayer(on: Boolean) {
        playerLayer.visibility = if (on) View.VISIBLE else View.GONE
        libLayer.visibility = if (on) View.GONE else View.VISIBLE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (on)
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        else 0
        if (on) { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); controls.show() }
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun backToLibrary() {
        savePos(); player?.pause(); showPlayer(false); locked = false
        if (hasPerm()) loadLibrary()
    }

    private fun savePos() {
        val u = currentUri ?: return
        val p = player ?: return
        val pos = p.currentPosition; val dur = p.duration
        if (pos > 5000 && (dur <= 0 || pos < dur * 95 / 100)) prefs.edit().putLong(u.toString(), pos).apply()
        else prefs.edit().remove(u.toString()).apply()
    }

    private fun openPicker(code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            if (code == 1) putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/*", "audio/*"))
        }
        startActivityForResult(i, code)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val u = data?.data
        if (resultCode != RESULT_OK || u == null) return
        if (requestCode == 1) play(u, null) else if (requestCode == 2) loadSubtitle(u)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (playerLayer.visibility == View.VISIBLE) backToLibrary() else super.onBackPressed()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && playerLayer.visibility == View.VISIBLE && player?.isPlaying == true) {
            enterPictureInPictureMode(PictureInPictureParams.Builder().build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) { controls.hide(); topBar.visibility = View.GONE }
    }

    private fun seekBy(ms: Long) {
        val p = player ?: return
        val dur = p.duration.coerceAtLeast(0L)
        p.seekTo((p.currentPosition + ms).coerceIn(0L, dur))
        osd(if (ms > 0) "+${ms / 1000}s" else "${ms / 1000}s")
    }

    private fun fitVideo() {
        val cw = playerLayer.width; val ch = playerLayer.height
        if (videoW == 0 || videoH == 0 || cw == 0 || ch == 0) return
        val sx = cw.toFloat() / videoW; val sy = ch.toFloat() / videoH
        val nw: Int; val nh: Int
        when (aspectMode) {
            0 -> { val s = minOf(sx, sy); nw = (videoW * s).toInt(); nh = (videoH * s).toInt() }
            1 -> { val s = maxOf(sx, sy); nw = (videoW * s).toInt(); nh = (videoH * s).toInt() }
            else -> { nw = cw; nh = ch }
        }
        val lp = tv.layoutParams
        if (lp.width == nw && lp.height == nh) return
        tv.layoutParams = FrameLayout.LayoutParams(nw, nh, Gravity.CENTER)
    }

    private fun cycleAspect() {
        aspectMode = (aspectMode + 1) % 3
        fitVideo()
        osd(arrayOf("Fit", "Fill (crop)", "Stretch")[aspectMode])
    }

    // ---------- Tracks & subtitles ----------
    private fun showTracks(type: Int, title: String) {
        val p = player ?: return
        val groups = p.currentTracks.groups.filter { it.type == type }
        val names = ArrayList<String>()
        if (type == C.TRACK_TYPE_TEXT) names.add("Off")
        groups.forEachIndexed { i, g ->
            val f = g.getTrackFormat(0)
            names.add(f.label ?: f.language ?: "Track ${i + 1}")
        }
        if (type == C.TRACK_TYPE_TEXT) names.add("Load subtitle file...")
        listDialog(title, names.toTypedArray()) { which ->
            val isText = type == C.TRACK_TYPE_TEXT
            if (isText && which == names.size - 1) { openPicker(2); return@listDialog }
            val b = p.trackSelectionParameters.buildUpon()
            if (isText && which == 0) b.setTrackTypeDisabled(type, true)
            else {
                val g = groups[if (isText) which - 1 else which]
                b.setTrackTypeDisabled(type, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0))
            }
            p.trackSelectionParameters = b.build()
        }
    }

    private fun loadSubtitle(sub: Uri) {
        val p = player ?: return
        val cur = p.currentMediaItem ?: return
        val name = (displayName(sub) ?: "").lowercase()
        val mime = when {
            name.endsWith(".ass") || name.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            name.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val cfg = MediaItem.SubtitleConfiguration.Builder(sub).setMimeType(mime).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        val pos = p.currentPosition
        p.setMediaItem(cur.buildUpon().setSubtitleConfigurations(listOf(cfg)).build(), pos)
        p.prepare()
        toast("Subtitle loaded")
    }

    private fun displayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment
    } catch (_: Exception) { uri.lastPathSegment }

    // ---------- More menu ----------
    private fun showMore() {
        val opts = arrayOf("Audio lab (EQ, reverb)", "Picture", "Playback speed", "Sleep timer", "Lock screen", "Picture-in-picture", "About")
        listDialog("More", opts) { which ->
            when (which) {
                0 -> showAudio()
                1 -> showPicture()
                2 -> showSpeed()
                3 -> showSleep()
                4 -> { locked = true; controls.hide(); topBar.visibility = View.GONE; toast("Locked. Tap screen, then Unlock") }
                5 -> if (Build.VERSION.SDK_INT >= 26) enterPictureInPictureMode(PictureInPictureParams.Builder().build())
                6 -> showAbout()
            }
        }
    }

    private fun showSpeed() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        listDialog("Playback speed", speeds.map { "${it}x" }.toTypedArray()) { player?.setPlaybackSpeed(speeds[it]) }
    }

    private fun showSleep() {
        val mins = intArrayOf(0, 15, 30, 60)
        listDialog("Sleep timer", arrayOf("Off", "15 min", "30 min", "60 min")) {
            handler.removeCallbacks(sleepRun)
            if (mins[it] > 0) { handler.postDelayed(sleepRun, mins[it] * 60000L); toast("Sleep timer: ${mins[it]} min") }
        }
    }

    private fun showAbout() {
        glassDialog(AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("One3 Infinite - Video Player")
            .setMessage("Version ${BuildConfig.VERSION_NAME}\nDeveloper: One3 Infinite Studio\nFFmpeg decoders via NextLib (GPL-3.0)")
            .setPositiveButton("OK", null))
    }

    // ---------- Audio effects ----------
    private fun setupEffects(session: Int) {
        if (session == 0) return
        releaseEffects()
        try {
            eq = Equalizer(0, session).apply { enabled = true }
            reverb = PresetReverb(0, session).apply { enabled = true; preset = reverbIdx.toShort() }
            bass = BassBoost(0, session).apply { enabled = true; if (strengthSupported) setStrength(bassStrength.toShort()) }
            virt = Virtualizer(0, session).apply { enabled = true; if (strengthSupported) setStrength(virtStrength.toShort()) }
        } catch (_: Exception) { }
    }

    private fun releaseEffects() {
        eq?.release(); reverb?.release(); bass?.release(); virt?.release()
        eq = null; reverb = null; bass = null; virt = null
    }

    private fun showAudio() {
        val box = column()
        val e = eq
        if (e == null) {
            box.addView(note("Play a file first to enable audio effects."))
        } else {
            box.addView(note("Equalizer"))
            val lo = e.bandLevelRange[0].toInt()
            val hi = e.bandLevelRange[1].toInt()
            for (b in 0 until e.numberOfBands) {
                val band = b.toShort()
                box.addView(note("${e.getCenterFreq(band) / 1000} Hz"))
                box.addView(slider(hi - lo, e.getBandLevel(band).toInt() - lo) { e.setBandLevel(band, (it + lo).toShort()) })
            }
            box.addView(note("Reverb"))
            val names = arrayOf("None", "Small room", "Medium room", "Large room", "Medium hall", "Large hall", "Plate")
            val sp = Spinner(this)
            sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, names)
            sp.setSelection(reverbIdx)
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    reverbIdx = pos
                    try { reverb?.preset = pos.toShort() } catch (_: Exception) { }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) { }
            }
            box.addView(sp)
            box.addView(note("Bass boost"))
            box.addView(slider(1000, bassStrength) { bassStrength = it; try { bass?.setStrength(it.toShort()) } catch (_: Exception) { } })
            box.addView(note("Surround widening"))
            box.addView(slider(1000, virtStrength) { virtStrength = it; try { virt?.setStrength(it.toShort()) } catch (_: Exception) { } })
        }
        panel("Audio lab", box)
    }

    // ---------- Picture ----------
    private fun applyPicture() {
        val c = contrast
        val t = brightness + 128f * (1f - c)
        val cm = ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f))
        cm.postConcat(ColorMatrix().apply { setSaturation(saturation) })
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        tv.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
    }

    private fun showPicture() {
        val box = column()
        var dlg: AlertDialog? = null
        box.addView(note("Brightness"))
        box.addView(slider(200, (brightness + 100f).toInt()) { brightness = it - 100f; applyPicture() })
        box.addView(note("Contrast"))
        box.addView(slider(100, ((contrast - 0.5f) * 100f).toInt()) { contrast = 0.5f + it / 100f; applyPicture() })
        box.addView(note("Saturation"))
        box.addView(slider(200, (saturation * 100f).toInt()) { saturation = it / 100f; applyPicture() })
        box.addView(label("Auto enhance") { brightness = 5f; contrast = 1.1f; saturation = 1.2f; applyPicture(); dlg?.dismiss() })
        box.addView(label("Reset") { brightness = 0f; contrast = 1f; saturation = 1f; applyPicture(); dlg?.dismiss() })
        dlg = panel("Picture", box)
    }

    // ---------- UI helpers ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun am() = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0L)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    private fun osd(t: String) {
        osd.text = t; osd.visibility = View.VISIBLE
        handler.removeCallbacks(hideOsd); handler.postDelayed(hideOsd, 800)
    }

    private fun glass(r: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(0x55FFFFFF, 0x14FFFFFF, 0x30FFFFFF)
    ).apply { cornerRadius = dp(r).toFloat(); setStroke(dp(1), 0x77FFFFFF) }

    private fun pillLp() = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }

    private fun pill(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER
        setPadding(0, dp(10), 0, dp(10)); background = glass(20); setOnClickListener { onClick() }
    }

    private fun label(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = 13f
        setPadding(dp(10), dp(10), dp(10), dp(10)); setOnClickListener { onClick() }
    }

    private fun note(t: String) = TextView(this).apply {
        text = t; setTextColor(0xCCFFFFFF.toInt()); textSize = 12f; setPadding(0, dp(10), 0, 0)
    }

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8))
    }

    private fun slider(maxV: Int, cur: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
        max = maxV; progress = cur
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
            override fun onStartTrackingTouch(s: SeekBar?) { }
            override fun onStopTrackingTouch(s: SeekBar?) { }
        })
    }

    private fun glassDialog(b: AlertDialog.Builder): AlertDialog {
        val d = b.create()
        d.window?.let { w ->
            w.setBackgroundDrawable(GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(0xCC2A2F55.toInt(), 0xB0141830.toInt())
            ).apply { cornerRadius = dp(28).toFloat(); setStroke(dp(1), 0x66FFFFFF) })
            if (Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                val a = w.attributes; a.blurBehindRadius = 40; w.attributes = a
                w.setBackgroundBlurRadius(60)
            }
        }
        d.show()
        return d
    }

    private fun listDialog(title: String, items: Array<String>, onPick: (Int) -> Unit) {
        glassDialog(AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title).setItems(items) { _, which -> onPick(which) })
    }

    private fun panel(title: String, content: View): AlertDialog =
        glassDialog(AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setView(ScrollView(this).apply { addView(content, ViewGroup.LayoutParams(-1, -2)) })
            .setPositiveButton("Done", null))

    override fun onStop() {
        super.onStop()
        savePos()
        if (!isInPictureInPictureMode) player?.pause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releaseEffects()
        player?.release(); player = null
        pool.shutdown()
        super.onDestroy()
    }
}
