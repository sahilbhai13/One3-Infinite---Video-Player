package com.one3infinite.player

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaCodecList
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
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Log
import android.util.LruCache
import android.util.Size
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.SubtitleView
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import java.util.concurrent.Executors

data class Media(val uri: Uri, val title: String, val dur: Long, val sub: String)
data class Folder(val key: String, val name: String, val count: Int, val thumb: Uri)
data class Entry(val title: String, val sub: String, val thumb: Uri, val folder: Folder?, val media: Media?)

/** Themes: AMOLED black background with different accent / glass tints. */
class Th(val name: String, val gold: Int, val text: Int, val muted: Int, val label: Int,
         val tint: Int, val g1: Int, val g2: Int, val g3: Int, val onGold: Int, val k: Float = 1f)

val THEMES = listOf(
    Th("Luxe gold", 0xFFE8C480.toInt(), 0xFFF4ECDE.toInt(), 0xFFB9A98A.toInt(), 0xFFC9A96A.toInt(), 0xFFFFF0D2.toInt(), 0xFFF3D79B.toInt(), 0xFFE8C480.toInt(), 0xFFC99B4E.toInt(), 0xFF1A1408.toInt()),
    Th("Obsidian glass", 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFB5B5BA.toInt(), 0xFFD0D0D5.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFE6E6EA.toInt(), 0xFFBDBDC4.toInt(), 0xFF000000.toInt(), 1.9f),
    Th("AMOLED kesariya", 0xFFFF9933.toInt(), 0xFFFFFFFF.toInt(), 0xFFBDBDBD.toInt(), 0xFFFF9933.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFB866.toInt(), 0xFFFF9933.toInt(), 0xFFD9480F.toInt(), 0xFF000000.toInt()),
    Th("Neon night", 0xFFFF4FA3.toInt(), 0xFFFFFFFF.toInt(), 0xFFB9A8C9.toInt(), 0xFFB06CFF.toInt(), 0xFFB06CFF.toInt(), 0xFFFF4FA3.toInt(), 0xFFB06CFF.toInt(), 0xFF29D7E6.toInt(), 0xFF000000.toInt()),
    Th("Ocean deep", 0xFF38BDF8.toInt(), 0xFFE6F6FF.toInt(), 0xFF8FB4C9.toInt(), 0xFF7DD3FC.toInt(), 0xFF38BDF8.toInt(), 0xFF22D3EE.toInt(), 0xFF38BDF8.toInt(), 0xFF3B82F6.toInt(), 0xFF001018.toInt()),
    Th("Rose gold", 0xFFE8B4A0.toInt(), 0xFFFFF0EA.toInt(), 0xFFC9A395.toInt(), 0xFFF5C6AA.toInt(), 0xFFF5C6AA.toInt(), 0xFFF5C6AA.toInt(), 0xFFE8B4A0.toInt(), 0xFFE59AA8.toInt(), 0xFF2A1518.toInt()),
    Th("Emerald", 0xFF34D399.toInt(), 0xFFE8FFF4.toInt(), 0xFF8FBFA9.toInt(), 0xFF6EE7B7.toInt(), 0xFF34D399.toInt(), 0xFF6EE7B7.toInt(), 0xFF34D399.toInt(), 0xFFA3E635.toInt(), 0xFF04180F.toInt())
)

fun A(c: Int, a: Float): Int = (c and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

/** Transparent liquid glass: faint tinted body, top sheen, bright diagonal rim, soft bottom glow. */
class LiquidGlass(private val radius: Float, private val tint: Int, private val k: Float = 1f) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f }
    private val r = RectF()
    private val r2 = RectF()
    private var w = 0f
    private var h = 0f

    override fun onBoundsChange(b: Rect) {
        super.onBoundsChange(b)
        w = b.width().toFloat(); h = b.height().toFloat()
        r.set(b.left + 1.5f, b.top + 1.5f, b.right - 1.5f, b.bottom - 1.5f)
        r2.set(b.left + 4f, b.top + 4f, b.right - 4f, b.bottom - 4f)
        val white = 0xFFFFFFFF.toInt()
        fill.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(A(tint, 0.15f * k), A(tint, 0.04f * k), A(tint, 0.08f * k)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        sheen.shader = LinearGradient(0f, 0f, 0f, h * 0.42f, A(white, 0.34f * k), A(white, 0f), Shader.TileMode.CLAMP)
        glow.shader = LinearGradient(0f, h, 0f, h * 0.72f, A(tint, 0.20f * k), A(tint, 0f), Shader.TileMode.CLAMP)
        rim.shader = LinearGradient(0f, 0f, w, h, intArrayOf(A(white, 0.90f), A(white, 0.08f), A(white, 0.50f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        inner.shader = LinearGradient(0f, 0f, w, h, intArrayOf(A(white, 0.22f), A(white, 0f), A(white, 0.14f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        if (w <= 0f) return
        c.drawRoundRect(r, radius, radius, fill)
        c.save(); c.clipRect(0f, 0f, w, h * 0.42f); c.drawRoundRect(r, radius, radius, sheen); c.restore()
        c.save(); c.clipRect(0f, h * 0.72f, w, h); c.drawRoundRect(r, radius, radius, glow); c.restore()
        c.drawRoundRect(r2, radius - 3f, radius - 3f, inner)
        c.drawRoundRect(r, radius, radius, rim)
    }

    override fun setAlpha(alpha: Int) { }
    override fun setColorFilter(cf: ColorFilter?) { }
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Detects pinch in / out without blocking the list underneath. */
class PinchFrame(ctx: Context, private val onPinch: (Boolean) -> Unit) : FrameLayout(ctx) {
    private var acc = 1f
    private val sgd = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean { acc = 1f; return true }
        override fun onScale(detector: ScaleGestureDetector): Boolean { acc *= detector.scaleFactor; return true }
        override fun onScaleEnd(detector: ScaleGestureDetector) {
            if (acc > 1.18f) onPinch(true) else if (acc < 0.85f) onPinch(false)
        }
    })
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean { sgd.onTouchEvent(ev); return super.dispatchTouchEvent(ev) }
}

class MainActivity : Activity() {
    private class Act(val id: String, val label: String, val icon: Int, val def: Int, val go: () -> Unit, val on: () -> Boolean = { false })

    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(2)
    private val thumbs = LruCache<String, Bitmap>(80)
    private lateinit var prefs: SharedPreferences   // resume positions
    private lateinit var sp: SharedPreferences      // settings, favourites, streams, crash
    private lateinit var th: Th
    private lateinit var acts: List<Act>

    private lateinit var root: FrameLayout
    private lateinit var libLayer: LinearLayout
    private lateinit var libraryPage: LinearLayout
    private lateinit var settingsPage: ScrollView
    private lateinit var streamPage: ScrollView
    private lateinit var searchBox: EditText
    private lateinit var pinchFrame: PinchFrame
    private lateinit var midRow: LinearLayout
    private lateinit var listView: ListView
    private lateinit var gridView: GridView
    private lateinit var emptyView: TextView
    private lateinit var backBtn: TextView
    private lateinit var sortBtn: TextView
    private val tabViews = ArrayList<TextView>()
    private lateinit var playerLayer: FrameLayout
    private lateinit var sv: SurfaceView
    private lateinit var tv: TextureView
    private lateinit var subs: SubtitleView
    private lateinit var ctl: LinearLayout
    private lateinit var seek: SeekBar
    private lateinit var posTv: TextView
    private lateinit var durTv: TextView
    private lateinit var playBtn: ImageButton
    private lateinit var slotL: ImageView
    private lateinit var slotR: ImageView
    private lateinit var topIcons: LinearLayout
    private lateinit var moreBtn: ImageView
    private lateinit var subLine: TextView
    private lateinit var topBar: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var osd: TextView
    private lateinit var unlockBtn: TextView
    private lateinit var gd: GestureDetector
    private lateinit var sgd: ScaleGestureDetector
    private var sheet: FrameLayout? = null

    private var allItems: List<Media> = emptyList()
    private var items: List<Media> = emptyList()
    private var folders: List<Folder> = emptyList()
    private var entries: List<Entry> = emptyList()
    private var queue: List<Media> = emptyList()
    private var queueIdx = -1
    private var tab = 0            // 0 folders, 1 videos, 2 favorites, 3 stream
    private var page = 0           // 0 library, 3 settings
    private var folder: String? = null
    private var query = ""
    private var sortMode = 0
    private var gridFolders = true
    private var gridVideos = false
    private var currentUri: Uri? = null

    private var eq: Equalizer? = null
    private var reverb: PresetReverb? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var effectSession = 0
    private var reverbIdx = 0
    private var bassStrength = 0
    private var virtStrength = 0

    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var useTexture = false
    private var videoW = 0
    private var videoH = 0
    private var aspectMode = 0
    private var speed = 1f
    private var zoom = 1f
    private var locked = false
    private var dragging = false
    private var sleepOn = false
    private var bufTicks = 0
    private var rotMode = 0
    private var abA = -1L
    private var abB = -1L
    private var gMode = 0
    private var gStart = 0L
    private var gTarget = 0L
    private var volAcc = 0f
    private val hideOsd = Runnable { osd.visibility = View.GONE }
    private val hideUi = Runnable { if (!dragging && player?.playWhenReady == true) setUiVisible(false) }
    private val sleepRun = Runnable { sleepOn = false; player?.pause(); toast("Sleep timer: paused") }
    private val ticker = object : Runnable {
        override fun run() { updateProgress(); handler.postDelayed(this, 500) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("resume", Context.MODE_PRIVATE)
        sp = getSharedPreferences("settings", Context.MODE_PRIVATE)
        installCrashHandler()
        th = THEMES[sp.getInt("theme", 0).coerceIn(0, THEMES.size - 1)]
        gridFolders = sp.getBoolean("gridFolders", true)
        gridVideos = sp.getBoolean("gridVideos", false)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        initActs()
        buildLibrary()
        buildPlayer()
        setContentView(root)
        initPlayer()
        val d = intent?.data
        if (intent?.action == Intent.ACTION_VIEW && d != null) play(d, null) else startLibrary()
        sp.getString("crash", null)?.let { showCrash(it) }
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

    private fun installCrashHandler() {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { sp.edit().putString("crash", Log.getStackTraceString(e).take(3500)).commit() } catch (_: Throwable) { }
            old?.uncaughtException(t, e)
        }
    }

    private fun showCrash(text: String) {
        val box = column()
        box.addView(note("The app closed unexpectedly last time. Send this text (or a screenshot) to the developer."))
        box.addView(TextView(this).apply { this.text = text; setTextIsSelectable(true); setTextColor(th.text); textSize = 10f; setPadding(0, dp(10), 0, dp(10)) })
        val row = LinearLayout(this)
        row.addView(chip("Copy") {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", text)); toast("Copied")
        })
        row.addView(chip("Clear") { sp.edit().remove("crash").apply(); closeSheet(true) }, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(10), 0, 0, 0) })
        box.addView(row)
        openSheet("Crash report", box, true)
    }

    // ---------- Actions (player buttons that can be arranged in Settings) ----------
    private fun initActs() {
        acts = listOf(
            Act("audio", "Audio track", R.drawable.ic_audio, 2, { showTracks(C.TRACK_TYPE_AUDIO, "Audio track") }),
            Act("aspect", "Aspect", R.drawable.ic_aspect, 2, { cycleAspect() }),
            Act("subs", "Subtitles", R.drawable.ic_subs, 1, { showTracks(C.TRACK_TYPE_TEXT, "Subtitles") }),
            Act("pic", "Picture", R.drawable.ic_picture, 1, { showPicture() }),
            Act("speed", "Speed", R.drawable.ic_speed, 2, { showSpeed() }, { speed != 1f }),
            Act("ab", "A-B repeat", R.drawable.ic_ab, 2, { toggleAb() }, { abA >= 0 }),
            Act("lock", "Lock", R.drawable.ic_lock, 2, { lockScreen() }),
            Act("eq", "Audio lab", R.drawable.ic_eq, 2, { showAudio() }),
            Act("dec", "Decoder (HW / HW+ / SW)", R.drawable.ic_chip, 2, { showDecoder() }),
            Act("rotate", "Rotate screen", R.drawable.ic_rotate, 2, { rotateScreen() }),
            Act("sleep", "Sleep timer", R.drawable.ic_sleep, 2, { showSleep() }, { sleepOn }),
            Act("pip", "Picture-in-picture", R.drawable.ic_pip, 2, { enterPip() }),
            Act("info", "Media info", R.drawable.ic_info, 2, { showInfo() })
        )
    }

    private fun slotId(side: String) = sp.getString("slot$side", if (side == "L") "audio" else "aspect") ?: "audio"
    private fun slotAct(side: String): Act = acts.firstOrNull { it.id == slotId(side) } ?: acts[0]
    private fun placeOf(a: Act) = if (a.id == slotId("L") || a.id == slotId("R")) 0 else sp.getInt("place_${a.id}", a.def)

    private fun roundBtn(a: Act): View = ImageView(this).apply {
        setImageResource(a.icon); setColorFilter(if (a.on()) th.gold else th.text)
        background = lg(22); setPadding(dp(10), dp(10), dp(10), dp(10))
        setOnClickListener { safe { a.go() }; scheduleHide() }
    }

    private fun slotBtn(side: String, v: ImageView) {
        val a = slotAct(side)
        v.setImageResource(a.icon); v.setColorFilter(if (a.on()) th.gold else th.text)
        v.setOnClickListener { safe { a.go() }; scheduleHide() }
    }

    private fun buildBars() {
        topIcons.removeAllViews()
        for (a in acts) if (placeOf(a) == 1) topIcons.addView(roundBtn(a), lp(dp(44), dp(44)).apply { setMargins(dp(8), 0, 0, 0) })
        moreBtn.visibility = if (acts.any { placeOf(it) == 2 }) View.VISIBLE else View.GONE
        slotBtn("L", slotL); slotBtn("R", slotR)
    }

    private fun showMore() {
        val list = acts.filter { placeOf(it) == 2 }
        listSheet("More", list.map { it.label }) { list[it].go() }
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

    private fun lp(w: Int, h: Int, wt: Float = 0f) = LinearLayout.LayoutParams(w, h, wt)

    private fun iconChip(res: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(res); setColorFilter(th.text); background = glass(22)
        setPadding(dp(11), dp(11), dp(11), dp(11)); setOnClickListener { safe { onClick() } }
    }

    private fun buildLibrary() {
        libLayer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }

        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(10), dp(14), dp(6)) }
        val tcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tcol.addView(TextView(this).apply {
            text = "One3 Infinite"; textSize = 28f; setTextColor(th.text); typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        })
        tcol.addView(TextView(this).apply {
            text = "VIDEO PLAYER  \u00B7  v${BuildConfig.VERSION_NAME}"; textSize = 10f; letterSpacing = 0.18f; setTextColor(th.label)
        })
        head.addView(tcol, lp(0, -2, 1f))
        head.addView(iconChip(R.drawable.ic_search) { toggleSearch() }, lp(dp(46), dp(46)))
        head.addView(iconChip(R.drawable.ic_settings) { nav(3) }, lp(dp(46), dp(46)).apply { setMargins(dp(8), 0, 0, 0) })
        libLayer.addView(head)

        val content = FrameLayout(this)
        libraryPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        searchBox = EditText(this).apply {
            hint = "Search"; setHintTextColor(A(th.text, 0.4f)); setTextColor(th.text); textSize = 14f; setSingleLine()
            background = glass(22); setPadding(dp(18), dp(10), dp(18), dp(10)); visibility = View.GONE
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) { }
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { }
                override fun afterTextChanged(s: Editable?) { query = s?.toString()?.trim() ?: ""; refreshView() }
            })
        }
        libraryPage.addView(searchBox, lp(-1, -2).apply { setMargins(dp(14), dp(2), dp(14), dp(8)) })

        val row = LinearLayout(this).apply { setPadding(dp(11), 0, dp(11), dp(6)) }
        arrayOf("Folders", "Videos", "Favorites", "Stream").forEachIndexed { i, n ->
            val c = chip(n) { tab = i; folder = null; loadLibrary() }
            tabViews.add(c)
            row.addView(c, lp(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        libraryPage.addView(row)

        midRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, dp(18), dp(6)) }
        backBtn = TextView(this).apply {
            setTextColor(th.gold); textSize = 14f; visibility = View.GONE
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setOnClickListener { folder = null; refreshView() }
        }
        midRow.addView(backBtn, lp(0, -2, 1f))
        sortBtn = TextView(this).apply {
            text = "SORT"; textSize = 10f; letterSpacing = 0.12f; setTextColor(th.label); gravity = Gravity.END
            setPadding(dp(8), dp(6), 0, dp(6))
            setOnClickListener { sortMode = (sortMode + 1) % 3; refreshView() }
        }
        midRow.addView(sortBtn, lp(-2, -2))
        libraryPage.addView(midRow)

        emptyView = TextView(this).apply {
            text = "Nothing here yet."
            setTextColor(th.muted); gravity = Gravity.CENTER; setPadding(dp(20), dp(40), dp(20), 0); visibility = View.GONE
        }
        libraryPage.addView(emptyView)

        pinchFrame = PinchFrame(this) { grid ->
            if (tab == 0 && folder == null) { gridFolders = grid; sp.edit().putBoolean("gridFolders", grid).apply() }
            else { gridVideos = grid; sp.edit().putBoolean("gridVideos", grid).apply() }
            refreshView(); toast(if (grid) "Grid view" else "List view")
        }
        gridView = GridView(this).apply {
            numColumns = 2; horizontalSpacing = dp(10); verticalSpacing = dp(10)
            setPadding(dp(14), 0, dp(14), dp(12)); clipToPadding = false
            selector = ColorDrawable(0); cacheColorHint = 0; adapter = EntryAdapter(true); visibility = View.GONE
            setOnItemClickListener { _, _, pos, _ -> onEntry(pos) }
            setOnItemLongClickListener { _, _, pos, _ -> onEntryLong(pos); true }
        }
        listView = ListView(this).apply {
            divider = ColorDrawable(0); dividerHeight = dp(8)
            setPadding(dp(14), 0, dp(14), dp(12)); clipToPadding = false
            selector = ColorDrawable(0); cacheColorHint = 0; adapter = EntryAdapter(false)
            setOnItemClickListener { _, _, pos, _ -> onEntry(pos) }
            setOnItemLongClickListener { _, _, pos, _ -> onEntryLong(pos); true }
        }
        pinchFrame.addView(gridView, FrameLayout.LayoutParams(-1, -1))
        pinchFrame.addView(listView, FrameLayout.LayoutParams(-1, -1))
        libraryPage.addView(pinchFrame, lp(-1, 0, 1f))

        streamPage = ScrollView(this).apply { visibility = View.GONE }
        libraryPage.addView(streamPage, lp(-1, 0, 1f))
        content.addView(libraryPage, FrameLayout.LayoutParams(-1, -1))

        settingsPage = ScrollView(this).apply { visibility = View.GONE }
        content.addView(settingsPage, FrameLayout.LayoutParams(-1, -1))
        libLayer.addView(content, lp(-1, 0, 1f))

        root.addView(libLayer, FrameLayout.LayoutParams(-1, -1))
        nav(0)
        updateTabs()
    }

    private fun toggleSearch() {
        if (page != 0) nav(0)
        val show = searchBox.visibility != View.VISIBLE
        searchBox.visibility = if (show) View.VISIBLE else View.GONE
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (show) { searchBox.requestFocus(); imm.showSoftInput(searchBox, 0) }
        else { searchBox.setText(""); imm.hideSoftInputFromWindow(searchBox.windowToken, 0) }
    }

    private fun nav(i: Int) {
        page = i
        libraryPage.visibility = if (i == 0) View.VISIBLE else View.GONE
        settingsPage.visibility = if (i == 3) View.VISIBLE else View.GONE
        if (i == 3) { settingsPage.removeAllViews(); settingsPage.addView(buildSettings(), ViewGroup.LayoutParams(-1, -2)) }
    }

    private fun sectionLabel(t: String) = TextView(this).apply {
        text = t; textSize = 10f; letterSpacing = 0.18f; setTextColor(th.label); setPadding(dp(4), dp(20), 0, dp(6))
    }

    private fun buildSettings(): LinearLayout {
        val col = column()
        col.addView(TextView(this).apply {
            text = "\u2039  Settings"; textSize = 22f; setTextColor(th.text); typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(4)); setOnClickListener { nav(0) }
        })

        col.addView(sectionLabel("THEME"))
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val sr = LinearLayout(this).apply { setPadding(dp(4), dp(4), dp(4), dp(4)) }
        THEMES.forEachIndexed { i, t ->
            val dot = View(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(t.g1, t.g2, t.g3)).apply {
                    shape = GradientDrawable.OVAL; if (t === th) setStroke(dp(3), Color.WHITE)
                }
                setOnClickListener { safe { sp.edit().putInt("theme", i).apply(); recreate() } }
            }
            sr.addView(dot, lp(dp(46), dp(46)).apply { setMargins(0, 0, dp(12), 0) })
        }
        hs.addView(sr)
        col.addView(hs)
        col.addView(note(th.name))

        fun toggle(title: String, sub: String, key: String, def: Boolean) {
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(12), dp(16), dp(12)) }
            val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            c.addView(TextView(this).apply { text = title; textSize = 15f; setTextColor(th.text) })
            c.addView(TextView(this).apply { text = sub; textSize = 11f; setTextColor(th.muted) })
            r.addView(c, lp(0, -2, 1f))
            r.addView(Switch(this).apply {
                isChecked = sp.getBoolean(key, def)
                thumbTintList = ColorStateList.valueOf(th.gold); trackTintList = ColorStateList.valueOf(A(th.gold, 0.4f))
                setOnCheckedChangeListener { _, on -> sp.edit().putBoolean(key, on).apply() }
            })
            col.addView(r, lp(-1, -2).apply { setMargins(0, dp(8), 0, 0) })
        }
        col.addView(sectionLabel("PLAYBACK"))
        toggle("Gestures", "Swipe seek, brightness, volume, pinch zoom", "gestures", true)
        toggle("Resume playback", "Continue from where you stopped", "resume", true)
        toggle("Play next automatically", "Go to the next item in the list", "autonext", true)
        toggle("Auto picture-in-picture", "Shrink video when you leave the app", "autopip", true)

        col.addView(sectionLabel("VIDEO DECODER (4K / 10-BIT / HEVC)"))
        val dr = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        dr.addView(TextView(this).apply { text = decNames[decMode()]; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
        dr.addView(TextView(this).apply { text = "CHANGE"; textSize = 10f; letterSpacing = 0.15f; setTextColor(th.gold) })
        dr.setOnClickListener { showDecoder(); }
        col.addView(dr, lp(-1, -2).apply { setMargins(0, dp(4), 0, 0) })
        col.addView(note("HW = hardware only.  HW+ = hardware with software fallback.  SW = software (FFmpeg) first. If a video is black or stuck, switch to SW. You can also change it inside the player (More > Decoder)."))

        col.addView(sectionLabel("PLAYER CONTROL BAR"))
        col.addView(note("The two buttons on the left and right of the play controls."))
        for (side in arrayOf("L", "R")) {
            val title = if (side == "L") "Left button" else "Right button"
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
            r.addView(TextView(this).apply { text = title; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
            r.addView(TextView(this).apply { text = slotAct(side).label; textSize = 12f; setTextColor(th.gold) })
            r.setOnClickListener {
                listSheet(title, acts.map { it.label }) { sp.edit().putString("slot$side", acts[it].id).apply(); buildBars(); nav(3) }
            }
            col.addView(r, lp(-1, -2).apply { setMargins(0, dp(8), 0, 0) })
        }

        col.addView(sectionLabel("OTHER BUTTONS"))
        col.addView(note("Choose where each button appears: Top bar or More menu."))
        val names = arrayOf("", "Top bar", "More menu")
        for (a in acts) {
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(12), dp(16), dp(12)) }
            r.addView(ImageView(this).apply { setImageResource(a.icon); setColorFilter(th.text) }, lp(dp(22), dp(22)))
            r.addView(TextView(this).apply { text = a.label; textSize = 15f; setTextColor(th.text); setPadding(dp(14), 0, 0, 0) }, lp(0, -2, 1f))
            val inSlot = placeOf(a) == 0
            val pl = TextView(this).apply { text = if (inSlot) "Control bar" else names[placeOf(a)]; textSize = 12f; setTextColor(if (inSlot) th.muted else th.gold) }
            r.addView(pl)
            if (!inSlot) r.setOnClickListener {
                val n = if (placeOf(a) == 1) 2 else 1
                sp.edit().putInt("place_${a.id}", n).apply(); pl.text = names[n]; buildBars()
            }
            col.addView(r, lp(-1, -2).apply { setMargins(0, dp(8), 0, 0) })
        }

        col.addView(sectionLabel("AUDIO"))
        val ar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        ar.addView(TextView(this).apply { text = "Audio lab  (equalizer, reverb, bass)"; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
        ar.addView(TextView(this).apply { text = "OPEN"; textSize = 10f; letterSpacing = 0.15f; setTextColor(th.gold) })
        ar.setOnClickListener { showAudio() }
        col.addView(ar, lp(-1, -2).apply { setMargins(0, dp(4), 0, 0) })

        col.addView(sectionLabel("ABOUT"))
        col.addView(TextView(this).apply {
            text = "One3 Infinite - Video Player\nVersion ${BuildConfig.VERSION_NAME}\nDeveloper: One3 Infinite Studio\nFFmpeg decoders via NextLib (GPL-3.0)"
            textSize = 13f; setTextColor(th.muted); background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14))
        })
        return col
    }

    private fun buildStream() {
        val col = column()
        col.addView(note("PLAY FROM URL"))
        val et = EditText(this).apply {
            hint = "https://..."; setTextColor(th.text); setHintTextColor(A(th.text, 0.4f)); setSingleLine()
            background = glass(18); setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        col.addView(et, lp(-1, -2).apply { setMargins(0, dp(6), 0, dp(10)) })
        val row = LinearLayout(this)
        row.addView(chip("Play") {
            val u = et.text.toString().trim()
            if (u.isNotEmpty()) playStream(u)
        })
        row.addView(chip("Paste") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            et.setText(cm.primaryClip?.getItemAt(0)?.text ?: "")
        }, lp(-2, -2).apply { setMargins(dp(8), 0, 0, 0) })
        row.addView(chip("Open file") { openPicker(1) }, lp(-2, -2).apply { setMargins(dp(8), 0, 0, 0) })
        col.addView(row)
        val recent = streamsList()
        if (recent.isNotEmpty()) {
            col.addView(note("RECENT"))
            for (u in recent) col.addView(TextView(this).apply {
                text = u; setTextColor(th.text); textSize = 13f; maxLines = 1; ellipsize = TextUtils.TruncateAt.MIDDLE
                background = glass(18); setPadding(dp(16), dp(12), dp(16), dp(12)); setOnClickListener { playStream(u) }
            }, lp(-1, -2).apply { setMargins(0, dp(8), 0, 0) })
        }
        streamPage.removeAllViews()
        streamPage.addView(col, ViewGroup.LayoutParams(-1, -2))
    }

    private fun streamsList(): List<String> = (sp.getString("streams", "") ?: "").split("\u0002").filter { it.isNotBlank() }

    private fun playStream(u: String) {
        sp.edit().putString("streams", (listOf(u) + streamsList().filter { it != u }).take(10).joinToString("\u0002")).apply()
        queue = emptyList(); play(Uri.parse(u), u)
    }

    private fun updateTabs() {
        tabViews.forEachIndexed { i, t -> styleChip(t, i == tab) }
        sortBtn.text = "SORT \u00B7 " + arrayOf("NEWEST", "NAME", "LONGEST")[sortMode]
    }

    private fun loadLibrary() {
        updateTabs()
        if (tab == 2) { allItems = favList(); refreshView(); return }
        if (tab == 3) { refreshView(); return }
        pool.execute {
            val list = ArrayList<Media>()
            try {
                val base = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                val proj = arrayOf("_id", "_display_name", "duration", "bucket_display_name")
                contentResolver.query(base, proj, null, null, "date_added DESC")?.use { c ->
                    while (c.moveToNext()) {
                        list.add(Media(ContentUris.withAppendedId(base, c.getLong(0)), c.getString(1) ?: "Media", c.getLong(2), c.getString(3) ?: ""))
                    }
                }
            } catch (_: Exception) { }
            runOnUiThread { allItems = list; refreshView() }
        }
    }

    private fun subtitleOf(m: Media): String {
        val pos = prefs.getLong(m.uri.toString(), 0L)
        val pct = if (m.dur > 0 && pos > 0) "  \u00B7  ${pos * 100 / m.dur}%" else ""
        val d = if (m.dur > 0) fmt(m.dur) else ""
        val star = if (isFav(m.uri)) "\u2605  " else ""
        return "$star${m.sub}  $d$pct".trim()
    }

    private fun refreshView() {
        updateTabs()
        val stream = tab == 3
        streamPage.visibility = if (stream) View.VISIBLE else View.GONE
        pinchFrame.visibility = if (stream) View.GONE else View.VISIBLE
        midRow.visibility = if (stream) View.GONE else View.VISIBLE
        if (stream) { emptyView.visibility = View.GONE; buildStream(); return }
        val f = folder
        val q = query.lowercase()
        val foldersMode = tab == 0 && f == null
        if (foldersMode) {
            folders = allItems.groupBy { it.sub }
                .map { (k, v) -> Folder(k, if (k.isEmpty()) "Unknown" else k, v.size, v.first().uri) }
                .filter { q.isEmpty() || it.name.lowercase().contains(q) }
                .sortedBy { it.name.lowercase() }
            entries = folders.map { Entry(it.name, "${it.count} videos", it.thumb, it, null) }
        } else {
            var l = if (tab == 0) allItems.filter { it.sub == f } else allItems
            if (q.isNotEmpty()) l = l.filter { it.title.lowercase().contains(q) }
            items = when (sortMode) {
                1 -> l.sortedBy { it.title.lowercase() }
                2 -> l.sortedByDescending { it.dur }
                else -> l
            }
            entries = items.map { Entry(it.title, subtitleOf(it), it.uri, null, it) }
        }
        val grid = if (foldersMode) gridFolders else gridVideos
        gridView.visibility = if (grid) View.VISIBLE else View.GONE
        listView.visibility = if (grid) View.GONE else View.VISIBLE
        (gridView.adapter as BaseAdapter).notifyDataSetChanged()
        (listView.adapter as BaseAdapter).notifyDataSetChanged()
        backBtn.visibility = if (tab == 0 && f != null) View.VISIBLE else View.GONE
        if (f != null) backBtn.text = "\u2039  ${if (f.isEmpty()) "Unknown" else f}"
        emptyView.text = if (tab == 2) "No favorites yet.\nLong-press a video to add it." else "No videos found.\nAllow storage access, or use Stream > Open file."
        emptyView.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun onEntry(pos: Int) {
        val e = entries.getOrNull(pos) ?: return
        val fo = e.folder
        val m = e.media
        if (fo != null) { folder = fo.key; refreshView() }
        else if (m != null) { queue = items; queueIdx = items.indexOfFirst { it.uri == m.uri }; play(m.uri, m.title) }
    }

    private fun onEntryLong(pos: Int) {
        val m = entries.getOrNull(pos)?.media ?: return
        val cur = favList()
        val n = if (cur.any { it.uri == m.uri }) cur.filter { it.uri != m.uri } else listOf(Media(m.uri, m.title, m.dur, "Favorite")) + cur
        sp.edit().putString("favs", n.joinToString("\u0002") { "${it.uri}\u0001${it.title}\u0001${it.dur}" }).apply()
        toast(if (n.size > cur.size) "Added to favorites" else "Removed from favorites")
        if (tab == 2) allItems = favList()
        refreshView()
    }

    private fun favList(): List<Media> = (sp.getString("favs", "") ?: "").split("\u0002").filter { it.isNotBlank() }.mapNotNull { e ->
        val p = e.split("\u0001")
        if (p.size >= 2) Media(Uri.parse(p[0]), p[1], p.getOrNull(2)?.toLongOrNull() ?: 0L, "Favorite") else null
    }

    private fun isFav(uri: Uri) = favList().any { it.uri == uri }

    private inner class EntryAdapter(private val grid: Boolean) : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val e = entries[position]
            val v = (convertView as? LinearLayout) ?: if (grid) buildTile() else buildRow()
            val iv = v.getChildAt(0) as ImageView
            if (grid) {
                (v.getChildAt(1) as TextView).text = e.title
                (v.getChildAt(2) as TextView).text = e.sub
            } else {
                val col = v.getChildAt(1) as LinearLayout
                (col.getChildAt(0) as TextView).text = e.title
                (col.getChildAt(1) as TextView).text = e.sub
            }
            iv.tag = e.thumb
            iv.setImageBitmap(null)
            loadThumb(e.thumb, iv)
            return v
        }
    }

    private fun roundBg() = GradientDrawable().apply {
        cornerRadius = dp(12).toFloat()
        setColor(0xFF140E0C.toInt()); setStroke(dp(1), A(th.gold, 0.2f))
    }

    private fun buildTile(): LinearLayout {
        val tile = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(10)); background = glass(20) }
        tile.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = roundBg(); clipToOutline = true }, lp(-1, dp(96)))
        tile.addView(TextView(this).apply { setTextColor(th.text); textSize = 14f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; typeface = Typeface.SERIF; setPadding(dp(4), dp(8), dp(4), 0) })
        tile.addView(TextView(this).apply { setTextColor(th.label); textSize = 11f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(4), dp(2), dp(4), 0) })
        return tile
    }

    private fun buildRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(8), dp(12), dp(8)); background = glass(20)
        }
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = roundBg(); clipToOutline = true }
        row.addView(iv, lp(dp(104), dp(60)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        col.addView(TextView(this).apply { setTextColor(th.text); textSize = 14f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        col.addView(TextView(this).apply { setTextColor(th.label); textSize = 11f; setPadding(0, dp(3), 0, 0); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        row.addView(col, lp(0, -2, 1f))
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

    // ---------- Player UI ----------
    private fun buildPlayer() {
        playerLayer = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }
        sv = SurfaceView(this)
        tv = TextureView(this).apply { visibility = View.GONE }
        playerLayer.addView(sv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        playerLayer.addView(tv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        subs = SubtitleView(this)
        playerLayer.addView(subs, FrameLayout.LayoutParams(-1, -1))

        // bottom: fully transparent compact control bar touching the bottom edge
        ctl = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, 0x4D000000))
            setPadding(dp(14), dp(14), dp(14), dp(8))
        }
        posTv = TextView(this).apply { text = "0:00"; setTextColor(th.text); textSize = 12f; readable(this) }
        durTv = TextView(this).apply { text = "0:00"; setTextColor(th.text); textSize = 12f; readable(this) }
        seek = SeekBar(this).apply {
            max = 1000; tintBar(this)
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
        timeRow.addView(seek, lp(0, -2, 1f))
        timeRow.addView(durTv)
        ctl.addView(timeRow)

        // [left slot] [prev] [-10] [PLAY] [+10] [next] [right slot]
        val btnRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        slotL = ImageView(this).apply { setPadding(dp(9), dp(9), dp(9), dp(9)) }
        slotR = ImageView(this).apply { setPadding(dp(9), dp(9), dp(9), dp(9)) }
        btnRow.addView(slotL, lp(0, dp(42), 1f))
        btnRow.addView(iconBtn(android.R.drawable.ic_media_previous, th.text) { playRelative(-1) }, lp(0, dp(42), 1f))
        btnRow.addView(seek10(false), lp(0, dp(42), 1f))
        playBtn = iconBtn(android.R.drawable.ic_media_play, th.onGold) {
            player?.let {
                if (it.playWhenReady && it.playbackState != Player.STATE_ENDED) it.pause()
                else { if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() }
            }
        }
        playBtn.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(th.g1, th.g2, th.g3)).apply { shape = GradientDrawable.OVAL }
        val glow = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(40).toFloat(); colors = intArrayOf(A(th.gold, 0.30f), A(th.gold, 0f))
            }
        }
        glow.addView(playBtn, FrameLayout.LayoutParams(dp(50), dp(50), Gravity.CENTER))
        btnRow.addView(glow, lp(dp(80), dp(80)))
        btnRow.addView(seek10(true), lp(0, dp(42), 1f))
        btnRow.addView(iconBtn(android.R.drawable.ic_media_next, th.text) { playRelative(1) }, lp(0, dp(42), 1f))
        btnRow.addView(slotR, lp(0, dp(42), 1f))
        ctl.addView(btnRow, lp(-1, -2).apply { setMargins(0, -dp(6), 0, 0) })
        playerLayer.addView(ctl, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        // top: gradient scrim with round glass buttons, title and info line
        topBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xB3000000.toInt(), 0x00000000))
            setPadding(dp(12), dp(26), dp(12), dp(30))
        }
        topBar.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_back); setColorFilter(th.text); background = lg(22); setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { safe { backToLibrary() } }
        }, lp(dp(44), dp(44)))
        val tcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(4), 0) }
        titleView = TextView(this).apply {
            setTextColor(th.text); textSize = 16f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); readable(this)
        }
        subLine = TextView(this).apply { setTextColor(th.label); textSize = 11f; letterSpacing = 0.08f; maxLines = 1; readable(this) }
        tcol.addView(titleView); tcol.addView(subLine)
        topBar.addView(tcol, lp(0, -2, 1f))
        topIcons = LinearLayout(this)
        topBar.addView(topIcons)
        moreBtn = ImageView(this).apply {
            setImageResource(R.drawable.ic_more); setColorFilter(th.text); background = lg(22); setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { safe { showMore() } }
        }
        topBar.addView(moreBtn, lp(dp(44), dp(44)).apply { setMargins(dp(8), 0, 0, 0) })
        playerLayer.addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        buildBars()

        osd = TextView(this).apply {
            setTextColor(th.text); textSize = 18f; gravity = Gravity.CENTER; background = lg(24); typeface = Typeface.SERIF
            setPadding(dp(22), dp(12), dp(22), dp(12)); visibility = View.GONE; readable(this)
        }
        playerLayer.addView(osd, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        unlockBtn = TextView(this).apply {
            text = "Unlock"; setTextColor(th.gold); background = lg(22)
            setPadding(dp(20), dp(10), dp(20), dp(10)); visibility = View.GONE; readable(this)
            setOnClickListener { locked = false; visibility = View.GONE; setUiVisible(true); toast("Unlocked") }
        }
        playerLayer.addView(unlockBtn, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(40), dp(16), 0) })
        root.addView(playerLayer, FrameLayout.LayoutParams(-1, -1))

        sgd = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (locked || !sp.getBoolean("gestures", true)) return true
                zoom = (zoom * detector.scaleFactor).coerceIn(1f, 4f)
                fitVideo()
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
                if (locked || !sp.getBoolean("gestures", true)) return true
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
                if (e1 == null || locked || !sp.getBoolean("gestures", true)) return false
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

    private fun tintBar(s: SeekBar) {
        s.progressTintList = ColorStateList.valueOf(th.gold)
        s.progressBackgroundTintList = ColorStateList.valueOf(A(th.text, 0.30f))
        s.thumbTintList = ColorStateList.valueOf(th.gold)
    }

    private fun iconBtn(res: Int, tint: Int, onClick: () -> Unit) = ImageButton(this).apply {
        setImageResource(res); setBackgroundColor(0); setColorFilter(tint, PorterDuff.Mode.SRC_IN)
        scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(dp(9), dp(9), dp(9), dp(9))
        setOnClickListener { safe { onClick() }; scheduleHide() }
    }

    private fun seek10(fwd: Boolean): View {
        val f = FrameLayout(this)
        f.addView(ImageView(this).apply {
            setImageResource(if (fwd) R.drawable.ic_fwd10 else R.drawable.ic_back10); setColorFilter(th.text)
        }, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
        f.addView(TextView(this).apply {
            text = "10"; textSize = 8f; setTextColor(th.text); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; readable(this)
        }, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(4) })
        f.setOnClickListener { safe { seekBy(if (fwd) 10000L else -10000L) }; scheduleHide() }
        return f
    }

    private fun setUiVisible(on: Boolean) {
        val show = on && !locked
        ctl.visibility = if (show) View.VISIBLE else View.GONE
        topBar.visibility = if (show) View.VISIBLE else View.GONE
        handler.removeCallbacks(hideUi)
        if (show) { buildBars(); scheduleHide() }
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
        if (abA >= 0 && abB > abA && p.currentPosition >= abB) p.seekTo(abA)
        if (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING) {
            bufTicks++
            if (bufTicks == 16) toast("Taking long to start. Try More > Decoder > SW")
        } else bufTicks = 0
    }

    @Suppress("DEPRECATION")
    private fun applyImmersive() {
        val on = playerLayer.visibility == View.VISIBLE
        if (Build.VERSION.SDK_INT >= 28) {
            val a = window.attributes
            val mode = when {
                !on -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                Build.VERSION.SDK_INT >= 30 -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (a.layoutInDisplayCutoutMode != mode) { a.layoutInDisplayCutoutMode = mode; window.attributes = a }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(!on)
            val c = window.insetsController
            if (c != null) {
                if (on) { c.hide(WindowInsets.Type.systemBars()); c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
                else c.show(WindowInsets.Type.systemBars())
            }
        } else {
            window.decorView.systemUiVisibility = if (on)
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            else 0
        }
    }

    private fun afterDialog() {
        if (playerLayer.visibility == View.VISIBLE) { setUiVisible(false); applyImmersive() }
    }

    // ---------- Player ----------
    private fun initPlayer() {
        val m = decMode()
        val mode = when (m) {
            0 -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
            2 -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }
        val rf = NextRenderersFactory(applicationContext).setEnableDecoderFallback(m != 0).setExtensionRendererMode(mode)
        val p = ExoPlayer.Builder(this, rf).build()
        val sid = am().generateAudioSessionId()
        if (sid > 0) { p.audioSessionId = sid; setupEffects(sid) }
        if (useTexture) p.setVideoTextureView(tv) else p.setVideoSurfaceView(sv)
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt(); videoH = videoSize.height
                fitVideo(); updateSubLine()
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { setupEffects(audioSessionId) }
            override fun onCues(cueGroup: CueGroup) { subs.setCues(cueGroup.cues) }
            override fun onTracksChanged(tracks: Tracks) {
                val hasVideo = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
                if (hasVideo && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO)) {
                    toast("This device cannot decode this video. Try More > Decoder > SW")
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val box = column()
                box.addView(note("THIS FILE COULD NOT BE PLAYED"))
                box.addView(TextView(this@MainActivity).apply {
                    text = "${error.errorCodeName}\n${error.cause?.message ?: error.message ?: ""}\n\nTip: More > Decoder > SW"
                    setTextIsSelectable(true); setTextColor(th.text); textSize = 12f; setPadding(0, dp(8), 0, dp(8))
                })
                openSheet("Playback error", box)
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    if (sp.getBoolean("autonext", true) && queueIdx + 1 in queue.indices) playRelative(1) else setUiVisible(true)
                }
            }
        })
        player = p
    }

    private fun play(uri: Uri, title: String?) {
        val p = player ?: return
        savePos()
        currentUri = uri
        zoom = 1f; videoW = 0; videoH = 0; abA = -1L; abB = -1L
        titleView.text = title ?: displayName(uri) ?: "Media"
        updateSubLine()
        val resume = if (sp.getBoolean("resume", true)) prefs.getLong(uri.toString(), 0L) else 0L
        p.setMediaItem(MediaItem.fromUri(uri), resume)
        p.prepare()
        p.playWhenReady = true
        showPlayer(true)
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
        when {
            sheet != null -> closeSheet(true)
            playerLayer.visibility == View.VISIBLE -> backToLibrary()
            page != 0 -> nav(0)
            tab == 0 && folder != null -> { folder = null; refreshView() }
            else -> super.onBackPressed()
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= 26) enterPictureInPictureMode(PictureInPictureParams.Builder().build())
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (sp.getBoolean("autopip", true) && playerLayer.visibility == View.VISIBLE && player?.isPlaying == true) enterPip()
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

    private fun toggleAb() {
        val p = player ?: return
        when {
            abA < 0 -> { abA = p.currentPosition; osd("A set  ${fmt(abA)}") }
            abB < 0 -> { abB = p.currentPosition; osd("Repeat A-B") }
            else -> { abA = -1L; abB = -1L; osd("A-B off") }
        }
    }

    private fun lockScreen() { locked = true; setUiVisible(false); toast("Locked. Tap screen, then Unlock") }

    private fun sizeView(v: View, nw: Int, nh: Int) {
        val lp = v.layoutParams
        if (lp.width == nw && lp.height == nh) return
        v.layoutParams = FrameLayout.LayoutParams(nw, nh, Gravity.CENTER)
    }

    private fun fitVideo() {
        val cw = playerLayer.width; val ch = playerLayer.height
        if (videoW == 0 || videoH == 0 || cw == 0 || ch == 0) return
        var nw: Int; var nh: Int
        when (aspectMode) {
            1 -> { val s = maxOf(cw.toFloat() / videoW, ch.toFloat() / videoH); nw = (videoW * s).toInt(); nh = (videoH * s).toInt() }
            2 -> { nw = cw; nh = ch }
            3, 4 -> {
                val ratio = if (aspectMode == 3) 16f / 9f else 4f / 3f
                val w = minOf(cw.toFloat(), ch * ratio)
                nw = w.toInt(); nh = (w / ratio).toInt()
            }
            else -> { val s = minOf(cw.toFloat() / videoW, ch.toFloat() / videoH); nw = (videoW * s).toInt(); nh = (videoH * s).toInt() }
        }
        nw = (nw * zoom).toInt(); nh = (nh * zoom).toInt()
        sizeView(sv, nw, nh); sizeView(tv, nw, nh)
    }

    private fun cycleAspect() {
        aspectMode = (aspectMode + 1) % 5
        fitVideo()
        osd(arrayOf("Fit", "Fill (crop)", "Stretch", "16:9", "4:3")[aspectMode])
        setUiVisible(false)
    }

    private fun rotateScreen() {
        rotMode = (rotMode + 1) % 3
        requestedOrientation = when (rotMode) {
            1 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            2 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        osd(arrayOf("Auto rotate", "Landscape", "Portrait")[rotMode])
    }

    // ---------- Decoder (HW / HW+ / SW) ----------
    private val decNames = arrayOf("HW", "HW+", "SW")
    private fun decMode() = sp.getInt("dec2", 1).coerceIn(0, 2)

    private fun updateSubLine() {
        subLine.text = (if (videoW > 0) "${videoW} x ${videoH}   \u00B7   " else "") + decNames[decMode()]
    }

    private fun showDecoder() {
        listSheet("Video decoder", listOf("HW   -   hardware only", "HW+   -   hardware, software fallback", "SW   -   software (FFmpeg) first")) { switchDecoder(it) }
    }

    private fun switchDecoder(m: Int) {
        if (m == decMode()) return
        sp.edit().putInt("dec2", m).apply()
        val uri = currentUri
        val pos = player?.currentPosition ?: 0L
        val inPlayer = playerLayer.visibility == View.VISIBLE
        player?.release(); player = null
        initPlayer()
        updateSubLine()
        toast("Decoder: ${decNames[m]}")
        val p = player
        if (inPlayer && uri != null && p != null) {
            p.setMediaItem(MediaItem.fromUri(uri), pos); p.prepare(); p.playWhenReady = true
        }
    }

    // ---------- Tracks, subtitles, info ----------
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
        listSheet(title, names) { which ->
            if (isText && which == names.size - 1) { openPicker(2); return@listSheet }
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

    private fun codecReport(mime: String): String {
        val sb = StringBuilder()
        try {
            for (ci in MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos) {
                if (ci.isEncoder || !ci.supportedTypes.any { it.equals(mime, true) }) continue
                val caps = ci.getCapabilitiesForType(mime)
                val vc = caps.videoCapabilities
                val prof = caps.profileLevels.map { it.profile }.distinct().joinToString(",")
                val hw = if (Build.VERSION.SDK_INT >= 29) (if (ci.isHardwareAccelerated) "HW" else "SW") else ""
                sb.append("${ci.name}  $hw  max ${vc.supportedWidths.upper}x${vc.supportedHeights.upper}  profiles $prof\n")
            }
        } catch (_: Exception) { }
        return if (sb.isEmpty()) "no decoder found for $mime\n" else sb.toString()
    }

    private fun showInfo() {
        val p = player ?: return
        val v = p.videoFormat
        val a = p.audioFormat
        val sb = StringBuilder("DECODER MODE: ${decNames[decMode()]}\n\nVIDEO\n")
        if (v != null) sb.append("${v.sampleMimeType}   ${v.width} x ${v.height}   ${v.frameRate} fps\ncodec: ${v.codecs}\ncolor: ${v.colorInfo?.toString() ?: "SDR / unknown"}\n")
        else sb.append("none (audio only or not decoded)\n")
        sb.append("\nAUDIO\n")
        if (a != null) sb.append("${a.sampleMimeType}   ${a.channelCount} ch   ${a.sampleRate} Hz\n") else sb.append("none\n")
        val vm = v?.sampleMimeType ?: "video/hevc"
        sb.append("\nDEVICE DECODERS ($vm)\n${codecReport(vm)}")
        if (vm != "video/hevc") sb.append("\nDEVICE DECODERS (video/hevc)\n${codecReport("video/hevc")}")
        sb.append("\nprofile 1 = Main, 2 = Main10 (10-bit), 4096 = Main10 HDR10")
        val box = column()
        box.addView(TextView(this).apply { text = sb.toString(); setTextColor(th.text); textSize = 12f; setTextIsSelectable(true) })
        openSheet("Media info", box, true)
    }

    private fun displayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment
    } catch (_: Exception) { uri.lastPathSegment }

    private fun showSpeed() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        listSheet("Playback speed", speeds.map { "${it}x" }) { speed = speeds[it]; player?.setPlaybackSpeed(speed) }
    }

    private fun showSleep() {
        val mins = intArrayOf(0, 15, 30, 60)
        listSheet("Sleep timer", listOf("Off", "15 min", "30 min", "60 min")) {
            handler.removeCallbacks(sleepRun); sleepOn = false
            if (mins[it] > 0) { sleepOn = true; handler.postDelayed(sleepRun, mins[it] * 60000L); toast("Sleep timer: ${mins[it]} min") }
        }
    }

    // ---------- Audio effects ----------
    private fun setupEffects(session: Int) {
        if (session == 0 || session == effectSession) return
        releaseEffects()
        effectSession = session
        try { eq = Equalizer(0, session).apply { enabled = true } } catch (_: Exception) { }
        try { reverb = PresetReverb(0, session).apply { enabled = true; preset = reverbIdx.toShort() } } catch (_: Exception) { }
        try { bass = BassBoost(0, session).apply { enabled = true; if (strengthSupported) setStrength(bassStrength.toShort()) } } catch (_: Exception) { }
        try { virt = Virtualizer(0, session).apply { enabled = true; if (strengthSupported) setStrength(virtStrength.toShort()) } } catch (_: Exception) { }
    }

    private fun releaseEffects() {
        try { eq?.release(); reverb?.release(); bass?.release(); virt?.release() } catch (_: Exception) { }
        eq = null; reverb = null; bass = null; virt = null
    }

    private fun showAudio() {
        val box = column()
        val e = eq
        if (e == null) {
            box.addView(note("Audio effects are not available on this device."))
        } else {
            box.addView(note("EQUALIZER"))
            val lo = e.bandLevelRange[0].toInt()
            val hi = e.bandLevelRange[1].toInt()
            for (b in 0 until e.numberOfBands) {
                val band = b.toShort()
                box.addView(note("${e.getCenterFreq(band) / 1000} Hz"))
                box.addView(slider(hi - lo, e.getBandLevel(band).toInt() - lo) { e.setBandLevel(band, (it + lo).toShort()) })
            }
            box.addView(note("REVERB"))
            val names = arrayOf("None", "Small room", "Medium room", "Large room", "Medium hall", "Large hall", "Plate")
            val sp2 = Spinner(this)
            sp2.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
            sp2.setSelection(reverbIdx)
            sp2.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    (v as? TextView)?.setTextColor(th.text)
                    reverbIdx = pos
                    try { reverb?.preset = pos.toShort() } catch (_: Exception) { }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) { }
            }
            box.addView(sp2)
            box.addView(note("BASS BOOST"))
            box.addView(slider(1000, bassStrength) { bassStrength = it; try { bass?.setStrength(it.toShort()) } catch (_: Exception) { } })
            box.addView(note("SURROUND WIDENING"))
            box.addView(slider(1000, virtStrength) { virtStrength = it; try { virt?.setStrength(it.toShort()) } catch (_: Exception) { } })
        }
        openSheet("Audio lab", box, true)
    }

    // ---------- Picture ----------
    private fun setSurfaceMode(texture: Boolean) {
        if (useTexture == texture) return
        useTexture = texture
        val p = player ?: return
        if (texture) { sv.visibility = View.GONE; tv.visibility = View.VISIBLE; p.setVideoTextureView(tv) }
        else { tv.visibility = View.GONE; sv.visibility = View.VISIBLE; p.setVideoSurfaceView(sv) }
        fitVideo()
    }

    private fun applyPicture() {
        val neutral = brightness == 0f && contrast == 1f && saturation == 1f
        setSurfaceMode(!neutral)
        if (neutral) return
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
        box.addView(note("Picture adjustments switch the video output mode. For best 4K / HDR quality keep them at default."))
        box.addView(note("BRIGHTNESS"))
        box.addView(slider(200, (brightness + 100f).toInt()) { brightness = it - 100f; applyPicture() })
        box.addView(note("CONTRAST"))
        box.addView(slider(100, ((contrast - 0.5f) * 100f).toInt()) { contrast = 0.5f + it / 100f; applyPicture() })
        box.addView(note("SATURATION"))
        box.addView(slider(200, (saturation * 100f).toInt()) { saturation = it / 100f; applyPicture() })
        val row = LinearLayout(this)
        row.addView(chip("Auto enhance") { brightness = 5f; contrast = 1.1f; saturation = 1.2f; applyPicture(); closeSheet(true) })
        row.addView(chip("Reset") { brightness = 0f; contrast = 1f; saturation = 1f; applyPicture(); closeSheet(true) }, lp(-2, -2).apply { setMargins(dp(10), 0, 0, 0) })
        box.addView(row, lp(-2, -2).apply { setMargins(0, dp(16), 0, 0) })
        openSheet("Picture", box, true)
    }

    // ---------- Sheets (in-app glass panels, no system dialogs) ----------
    private fun openSheet(title: String, content: View, tall: Boolean = false) {
        closeSheet(false)
        val scrim = FrameLayout(this).apply { setBackgroundColor(0xBF000000.toInt()); setOnClickListener { closeSheet(true) } }
        val r = dp(28).toFloat()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF15120E.toInt(), 0xFF050403.toInt())).apply {
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f); setStroke(dp(1), A(th.gold, 0.35f))
            }
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        card.addView(TextView(this).apply { text = title; textSize = 20f; setTextColor(th.gold); typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) })
        card.addView(View(this).apply { setBackgroundColor(A(th.gold, 0.2f)) }, lp(-1, dp(1)).apply { setMargins(0, dp(10), 0, dp(4)) })
        val scroll = ScrollView(this).apply { addView(content, ViewGroup.LayoutParams(-1, -2)) }
        card.addView(scroll, if (tall) lp(-1, 0, 1f) else lp(-1, -2))
        val h = if (tall) (resources.displayMetrics.heightPixels * 0.75f).toInt() else -2
        scrim.addView(card, FrameLayout.LayoutParams(-1, h, Gravity.BOTTOM))
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        sheet = scrim
    }

    private fun closeSheet(after: Boolean) {
        sheet?.let { root.removeView(it) }
        sheet = null
        if (after) afterDialog()
    }

    private fun listSheet(title: String, entries: List<String>, onPick: (Int) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        entries.forEachIndexed { i, s ->
            box.addView(TextView(this).apply {
                text = s; setTextColor(th.text); textSize = 16f
                setPadding(dp(6), dp(14), dp(6), dp(14))
                setOnClickListener { closeSheet(true); safe { onPick(i) } }
            })
        }
        openSheet(title, box, entries.size > 7)
    }

    // ---------- UI helpers ----------
    private fun safe(block: () -> Unit) {
        try { block() } catch (e: Throwable) { toast("Error: ${e.javaClass.simpleName} ${e.message ?: ""}") }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun am() = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun readable(t: TextView) = t.setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), 0xCC000000.toInt())

    private fun lg(r: Int): Drawable = LiquidGlass(dp(r).toFloat(), th.tint, th.k)

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0L)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    private fun osd(t: String) {
        osd.text = t; osd.visibility = View.VISIBLE
        handler.removeCallbacks(hideOsd); handler.postDelayed(hideOsd, 800)
    }

    /** Library glass: faint tinted fill + hairline accent rim on AMOLED black. */
    private fun glass(r: Int, strong: Boolean = false): GradientDrawable {
        val k = (if (strong) 1.35f else 1f) * th.k
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(A(th.tint, 0.085f * k), A(th.tint, 0.042f * k))
        ).apply { cornerRadius = dp(r).toFloat(); setStroke(dp(1), A(th.gold, if (th.k > 1f) 0.45f else 0.30f)) }
    }

    private fun styleChip(t: TextView, selected: Boolean) {
        if (selected) {
            t.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(th.g1, th.g2, th.g3)).apply { cornerRadius = dp(20).toFloat() }
            t.setTextColor(th.onGold)
        } else {
            t.background = glass(20)
            t.setTextColor(th.text)
        }
    }

    private fun chip(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 12f; gravity = Gravity.CENTER; maxLines = 1
        setPadding(dp(14), dp(9), dp(14), dp(9)); setOnClickListener { safe { onClick() } }
        styleChip(this, false)
    }

    private fun note(t: String) = TextView(this).apply {
        text = t; setTextColor(th.label); textSize = 11f; letterSpacing = 0.1f; setPadding(0, dp(10), 0, 0)
    }

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(8), dp(14), dp(8))
    }

    private fun slider(maxV: Int, cur: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
        max = maxV; progress = cur; tintBar(this)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
            override fun onStartTrackingTouch(s: SeekBar?) { }
            override fun onStopTrackingTouch(s: SeekBar?) { }
        })
    }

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
