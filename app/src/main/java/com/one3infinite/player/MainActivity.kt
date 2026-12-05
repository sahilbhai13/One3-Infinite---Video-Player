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
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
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
import androidx.media3.ui.SubtitleView
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import java.util.concurrent.Executors

data class Media(val uri: Uri, val title: String, val dur: Long, val sub: String)
data class Folder(val key: String, val name: String, val count: Int, val thumb: Uri)

class MainActivity : Activity() {
    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(2)
    private val thumbs = LruCache<String, Bitmap>(80)
    private lateinit var prefs: SharedPreferences

    private lateinit var root: FrameLayout
    private lateinit var libLayer: LinearLayout
    private lateinit var listView: ListView
    private lateinit var gridView: GridView
    private lateinit var emptyView: TextView
    private lateinit var backBtn: TextView
    private lateinit var tabVideo: TextView
    private lateinit var tabFolder: TextView
    private lateinit var tabAudio: TextView
    private lateinit var playerLayer: FrameLayout
    private lateinit var tv: TextureView
    private lateinit var subs: SubtitleView
    private lateinit var ctl: LinearLayout
    private lateinit var seek: SeekBar
    private lateinit var posTv: TextView
    private lateinit var durTv: TextView
    private lateinit var playBtn: ImageButton
    private lateinit var topBar: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var osd: TextView
    private lateinit var unlockBtn: TextView
    private lateinit var gd: GestureDetector
    private lateinit var sgd: ScaleGestureDetector

    private var allItems: List<Media> = emptyList()
    private var items: List<Media> = emptyList()
    private var folders: List<Folder> = emptyList()
    private var queue: List<Media> = emptyList()
    private var queueIdx = -1
    private var tab = 0            // 0 videos, 1 folders, 2 audio
    private var folder: String? = null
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
    private var dragging = false
    private var gMode = 0
    private var gStart = 0L
    private var gTarget = 0L
    private var volAcc = 0f
    private val hideOsd = Runnable { osd.visibility = View.GONE }
    private val hideUi = Runnable { if (!dragging && player?.playWhenReady == true) setUiVisible(false) }
    private val sleepRun = Runnable { player?.pause(); toast("Sleep timer: paused") }
    private val ticker = object : Runnable {
        override fun run() { updateProgress(); handler.postDelayed(this, 500) }
    }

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
        if (intent?.action == Intent.ACTION_VIEW && d != null) { queue = emptyList(); play(d, null) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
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
        val row = LinearLayout(this).apply { setPadding(dp(10), 0, dp(10), dp(10)) }
        tabVideo = pill("Videos") { tab = 0; folder = null; loadLibrary() }
        tabFolder = pill("Folders") { tab = 1; folder = null; loadLibrary() }
        tabAudio = pill("Audio") { tab = 2; folder = null; loadLibrary() }
        row.addView(tabVideo, pillLp()); row.addView(tabFolder, pillLp()); row.addView(tabAudio, pillLp())
        row.addView(pill("Open") { openPicker(1) }, pillLp())
        row.addView(pill("Stream") { askUrl() }, pillLp())
        libLayer.addView(row)

        backBtn = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 14f; background = glass(20); visibility = View.GONE
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener { folder = null; refreshView() }
        }
        libLayer.addView(backBtn, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(12), 0, 0, dp(8)) })

        emptyView = TextView(this).apply {
            text = "No media found.\nAllow storage access, or tap Open to pick a file."
            setTextColor(0xCCFFFFFF.toInt()); gravity = Gravity.CENTER; setPadding(dp(20), dp(40), dp(20), 0)
            visibility = View.GONE
        }
        libLayer.addView(emptyView)

        gridView = GridView(this).apply {
            numColumns = 2; horizontalSpacing = dp(10); verticalSpacing = dp(10)
            setPadding(dp(12), 0, dp(12), dp(12)); clipToPadding = false
            selector = ColorDrawable(0); cacheColorHint = 0
            adapter = FolderAdapter()
            visibility = View.GONE
            setOnItemClickListener { _, _, pos, _ -> folders.getOrNull(pos)?.let { folder = it.key; refreshView() } }
        }
        libLayer.addView(gridView, LinearLayout.LayoutParams(-1, 0, 1f))

        listView = ListView(this).apply {
            divider = ColorDrawable(0); dividerHeight = dp(8)
            setPadding(dp(12), 0, dp(12), dp(12)); clipToPadding = false
            selector = ColorDrawable(0); cacheColorHint = 0
            adapter = MediaAdapter()
            setOnItemClickListener { _, _, pos, _ ->
                items.getOrNull(pos)?.let { queue = items; queueIdx = pos; play(it.uri, it.title) }
            }
        }
        libLayer.addView(listView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(libLayer, FrameLayout.LayoutParams(-1, -1))
    }

    private fun updateTabs() {
        tabVideo.alpha = if (tab == 0) 1f else 0.55f
        tabFolder.alpha = if (tab == 1) 1f else 0.55f
        tabAudio.alpha = if (tab == 2) 1f else 0.55f
    }

    private fun loadLibrary() {
        updateTabs()
        val video = tab != 2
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
            runOnUiThread { allItems = list; refreshView() }
        }
    }

    private fun refreshView() {
        val f = folder
        val foldersMode = tab == 1 && f == null
        if (foldersMode) {
            folders = allItems.groupBy { it.sub }
                .map { (k, v) -> Folder(k, if (k.isEmpty()) "Unknown" else k, v.size, v.first().uri) }
                .sortedBy { it.name.lowercase() }
            (gridView.adapter as BaseAdapter).notifyDataSetChanged()
        } else {
            items = if (tab == 1) allItems.filter { it.sub == f } else allItems
            (listView.adapter as BaseAdapter).notifyDataSetChanged()
        }
        gridView.visibility = if (foldersMode) View.VISIBLE else View.GONE
        listView.visibility = if (foldersMode) View.GONE else View.VISIBLE
        backBtn.visibility = if (tab == 1 && f != null) View.VISIBLE else View.GONE
        if (f != null) backBtn.text = "<   ${if (f.isEmpty()) "Unknown" else f}"
        val n = if (foldersMode) folders.size else items.size
        emptyView.visibility = if (n == 0) View.VISIBLE else View.GONE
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
            loadThumb(m.uri, iv)
            return row
        }
    }

    private inner class FolderAdapter : BaseAdapter() {
        override fun getCount() = folders.size
        override fun getItem(position: Int) = folders[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val f = folders[position]
            val tile = (convertView as? LinearLayout) ?: buildTile()
            val iv = tile.getChildAt(0) as ImageView
            (tile.getChildAt(1) as TextView).text = f.name
            (tile.getChildAt(2) as TextView).text = "${f.count} videos"
            iv.tag = f.thumb
            iv.setImageBitmap(null)
            loadThumb(f.thumb, iv)
            return tile
        }
    }

    private fun roundBg() = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0x44000000) }

    private fun buildTile(): LinearLayout {
        val tile = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(10)); background = glass(20) }
        tile.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = roundBg(); clipToOutline = true }, LinearLayout.LayoutParams(-1, dp(96)))
        tile.addView(TextView(this).apply { setTextColor(Color.WHITE); textSize = 14f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(4), dp(8), dp(4), 0) })
        tile.addView(TextView(this).apply { setTextColor(0xCCFFFFFF.toInt()); textSize = 11f; setPadding(dp(4), dp(2), dp(4), 0) })
        return tile
    }

    private fun buildRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(8), dp(12), dp(8)); background = glass(20)
        }
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = roundBg(); clipToOutline = true }
        row.addView(iv, LinearLayout.LayoutParams(dp(104), dp(60)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        col.addView(TextView(this).apply { setTextColor(Color.WHITE); textSize = 14f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        col.addView(TextView(this).apply { setTextColor(0xCCFFFFFF.toInt()); textSize = 11f; setPadding(0, dp(3), 0, 0) })
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private fun loadThumb(uri: Uri, iv: ImageView) {
        val key = uri.toString()
        thumbs.get(key)?.let { iv.setImageBitmap(it); return }
        pool.execute {
            var b: Bitmap? = null
            if (Build.VERSION.SDK_INT >= 29) {
                try { b = contentResolver.loadThumbnail(uri, Size(240, 140), null) } catch (_: Exception) { }
            }
            if (b == null) {
                try {
                    val r = MediaMetadataRetriever()
                    r.setDataSource(this, uri)
                    val f = r.getFrameAtTime(2_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    r.release()
                    if (f != null) b = ThumbnailUtils.extractThumbnail(f, 240, 140)
                } catch (_: Exception) { }
            }
            val bm = b
            if (bm != null) {
                thumbs.put(key, bm)
                runOnUiThread { if (iv.tag == uri) iv.setImageBitmap(bm) }
            }
        }
    }

    private fun askUrl() {
        val et = EditText(this).apply { hint = "https://..."; setTextColor(Color.WHITE); setHintTextColor(0x99FFFFFF.toInt()); setSingleLine() }
        val box = column(); box.addView(et)
        glassDialog(AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Play network stream").setView(box)
            .setPositiveButton("Play") { _, _ -> val u = et.text.toString().trim(); if (u.isNotEmpty()) { queue = emptyList(); play(Uri.parse(u), u) } }
            .setNegativeButton("Cancel", null))
    }

    // ---------- Player UI ----------
    private fun buildPlayer() {
        playerLayer = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }
        tv = TextureView(this)
        playerLayer.addView(tv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        subs = SubtitleView(this)
        playerLayer.addView(subs, FrameLayout.LayoutParams(-1, -1))

        // bottom glass controls: time, seek bar, prev / -10s / play / +10s / next
        ctl = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = glass(28); setPadding(dp(16), dp(12), dp(16), dp(10)) }
        posTv = TextView(this).apply { text = "0:00"; setTextColor(Color.WHITE); textSize = 12f }
        durTv = TextView(this).apply { text = "0:00"; setTextColor(Color.WHITE); textSize = 12f }
        seek = SeekBar(this).apply {
            max = 1000
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) { val d = player?.duration ?: 0L; if (d > 0) posTv.text = fmt(d * p / 1000) }
                }
                override fun onStartTrackingTouch(s: SeekBar?) { dragging = true; handler.removeCallbacks(hideUi) }
                override fun onStopTrackingTouch(s: SeekBar?) {
                    dragging = false
                    val d = player?.duration ?: 0L
                    if (d > 0) player?.seekTo(d * (s?.progress ?: 0) / 1000)
                    scheduleHide()
                }
            })
        }
        val timeRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        timeRow.addView(posTv)
        timeRow.addView(seek, LinearLayout.LayoutParams(0, -2, 1f))
        timeRow.addView(durTv)
        ctl.addView(timeRow)
        val btnRow = LinearLayout(this).apply { gravity = Gravity.CENTER }
        btnRow.addView(iconBtn(android.R.drawable.ic_media_previous) { playRelative(-1) })
        btnRow.addView(iconBtn(android.R.drawable.ic_media_rew) { seekBy(-10000L) })
        playBtn = iconBtn(android.R.drawable.ic_media_play) {
            player?.let {
                if (it.playWhenReady && it.playbackState != Player.STATE_ENDED) it.pause()
                else { if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() }
            }
        }
        playBtn.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x55FFFFFF) }
        btnRow.addView(playBtn, LinearLayout.LayoutParams(dp(64), dp(64)).apply { setMargins(dp(8), 0, dp(8), 0) })
        btnRow.addView(iconBtn(android.R.drawable.ic_media_ff) { seekBy(10000L) })
        btnRow.addView(iconBtn(android.R.drawable.ic_media_next) { playRelative(1) })
        ctl.addView(btnRow)
        playerLayer.addView(ctl, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(10), 0, dp(10), dp(20)) })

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
            setOnClickListener { locked = false; visibility = View.GONE; setUiVisible(true); toast("Unlocked") }
        }
        playerLayer.addView(unlockBtn, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(40), dp(16), 0) })
        root.addView(playerLayer, FrameLayout.LayoutParams(-1, -1))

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
                setUiVisible(ctl.visibility != View.VISIBLE)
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

    private fun iconBtn(res: Int, onClick: () -> Unit) = ImageButton(this).apply {
        setImageResource(res); setBackgroundColor(0)
        setPadding(dp(14), dp(14), dp(14), dp(14))
        setOnClickListener { onClick(); scheduleHide() }
    }

    private fun setUiVisible(on: Boolean) {
        val show = on && !locked
        ctl.visibility = if (show) View.VISIBLE else View.GONE
        topBar.visibility = if (show) View.VISIBLE else View.GONE
        handler.removeCallbacks(hideUi)
        if (show) scheduleHide()
    }

    private fun scheduleHide() { handler.removeCallbacks(hideUi); handler.postDelayed(hideUi, 4000) }

    private fun updateProgress() {
        val p = player ?: return
        val dur = p.duration
        if (!dragging) {
            if (dur > 0) seek.progress = (p.currentPosition * 1000 / dur).toInt()
            posTv.text = fmt(p.currentPosition)
        }
        durTv.text = if (dur > 0) fmt(dur) else "--:--"
        val playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED
        playBtn.setImageResource(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
    }

    @Suppress("DEPRECATION")
    private fun applyImmersive() {
        window.decorView.systemUiVisibility = if (playerLayer.visibility == View.VISIBLE)
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        else 0
    }

    private fun afterDialog() {
        if (playerLayer.visibility == View.VISIBLE) { setUiVisible(false); applyImmersive() }
    }

    // ---------- Player ----------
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
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    if (queueIdx + 1 in queue.indices) playRelative(1) else setUiVisible(true)
                }
            }
        })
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

    private fun playRelative(d: Int) {
        val i = queueIdx + d
        if (i in queue.indices) { queueIdx = i; play(queue[i].uri, queue[i].title) } else toast("No more items")
    }

    private fun showPlayer(on: Boolean) {
        playerLayer.visibility = if (on) View.VISIBLE else View.GONE
        libLayer.visibility = if (on) View.GONE else View.VISIBLE
        handler.removeCallbacks(ticker)
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            handler.post(ticker)
            setUiVisible(true)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            handler.removeCallbacks(hideUi)
        }
        applyImmersive()
    }

    private fun backToLibrary() {
        savePos(); player?.pause(); locked = false; showPlayer(false)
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
        if (requestCode == 1) { queue = emptyList(); play(u, null) } else if (requestCode == 2) loadSubtitle(u)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (playerLayer.visibility == View.VISIBLE) backToLibrary()
        else if (tab == 1 && folder != null) { folder = null; refreshView() }
        else super.onBackPressed()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && playerLayer.visibility == View.VISIBLE && player?.isPlaying == true) {
            enterPictureInPictureMode(PictureInPictureParams.Builder().build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) setUiVisible(false)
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
        setUiVisible(false)
    }

    // ---------- Tracks & subtitles ----------
    private fun showTracks(type: Int, title: String) {
        val p = player ?: return
        val groups = p.currentTracks.groups.filter { it.type == type }
        val names = ArrayList<String>()
        val isText = type == C.TRACK_TYPE_TEXT
        if (isText) names.add("Off")
        groups.forEachIndexed { i, g ->
            val f = g.getTrackFormat(0)
            names.add(f.label ?: f.language ?: "Track ${i + 1}")
        }
        if (isText) names.add("Load subtitle file...")
        listDialog(title, names.toTypedArray()) { which ->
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
                4 -> { locked = true; setUiVisible(false); toast("Locked. Tap screen, then Unlock") }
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
        text = t; setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER; maxLines = 1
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
        b.setOnDismissListener { afterDialog() }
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
            .setTitle(title).setItems(items) { dialog, which -> dialog.dismiss(); onPick(which) })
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
