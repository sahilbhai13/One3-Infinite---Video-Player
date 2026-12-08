package com.one3infinite.player

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.SystemClock
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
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
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.ui.SubtitleView
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

data class Media(val uri: Uri, val title: String, val dur: Long, val sub: String, val size: Long = 0L, val w: Int = 0, val h: Int = 0, val hdr: Int = 0)
data class Folder(val key: String, val name: String, val count: Int, val thumb: Uri)
data class Entry(val title: String, val sub: String, val thumb: Uri, val folder: Folder?, val media: Media?)

/** The 18 Sahil Studio themes (same colours, glass tints and rims). */
private fun cc(v: Long): Int = v.toInt()
private fun ia(vararg v: Long): IntArray = IntArray(v.size) { v[it].toInt() }

class Th(val name: String, val bg: IntArray, val tint: IntArray, val rim: Int, val text: Int, val accent: Int,
         val flat: Boolean = false, val neon: Boolean = false, val grad: IntArray = intArrayOf(accent, accent),
         val studio: Boolean = false, val obsidian: Boolean = false, val luxe: Boolean = false)

val THEMES = listOf(
    Th("Luxe gold", ia(0xFF0A0908), ia(0x14FFF0D2, 0x0BFFF0D2, 0x07FFF0D2), cc(0xFFE8C480), cc(0xFFF4ECDE), cc(0xFFE8C480),
        grad = ia(0xFFF3D79B, 0xFFE8C480, 0xFFC99B4E), luxe = true),
    Th("Obsidian liquid glass", ia(0xFF000000), ia(0x28FFFFFF, 0x10FFFFFF, 0x06FFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF), obsidian = true),
    Th("Liquid glass amber", ia(0xFF000000), ia(0x8CFF7A1A, 0x4D8A2B10), cc(0xFFFFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF)),
    Th("Transparent glass", ia(0xFF000000), ia(0x2EFFFFFF, 0x0FFFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF)),
    Th("Custom wallpaper", ia(0xFF000000), ia(0x33FFFFFF, 0x14FFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF)),
    Th("Dark smoke glass", ia(0xFF0B0B0D, 0xFF22232A), ia(0x3D9AA0A6, 0x1F9AA0A6), cc(0xFFD7DAE0), cc(0xFFF1F2F4), cc(0xFFCFD3D8)),
    Th("Minimal flat pastel", ia(0xFFF7F1EA), ia(0xE6FFFFFF, 0xE6FFFFFF), cc(0x22000000), cc(0xFF2B2B33), cc(0xFFE29A8E), flat = true),
    Th("Aurora gradient", ia(0xFF031A2B, 0xFF0B6E5B, 0xFF5B2A86), ia(0x2EFFFFFF, 0x0FFFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF), cc(0xFF7CFFCB)),
    Th("Traditional kesariya", ia(0xFFFF9933, 0xFFD9480F), ia(0x40FFF3E0, 0x1FFFF3E0), cc(0xFFFFE0B2), cc(0xFFFFF8E1), cc(0xFF7B1E00)),
    Th("AMOLED + kesariya", ia(0xFF000000), ia(0x14FFFFFF, 0x08FFFFFF), cc(0xFFFF9933), cc(0xFFFFFFFF), cc(0xFFFF9933)),
    Th("Sunrise gradient", ia(0xFF1E1B4B, 0xFFD9467A, 0xFFFFB347), ia(0x33FFFFFF, 0x14FFFFFF), cc(0xFFFFFFFF), cc(0xFFFFFFFF), cc(0xFFFFE08A)),
    Th("Midnight blue & gold", ia(0xFF050A24, 0xFF0E1A4F), ia(0x1FFFD700, 0x0AFFD700), cc(0xFFD4AF37), cc(0xFFF5E6B3), cc(0xFFD4AF37)),
    Th("Neon night", ia(0xFF0B0B10), ia(0x22FFFFFF, 0x0AFFFFFF), cc(0xFFB06CFF), cc(0xFFFFFFFF), cc(0xFFFF4FA3),
        neon = true, grad = ia(0xFFFF4FA3, 0xFFB06CFF, 0xFF29D7E6)),
    Th("Ocean deep", ia(0xFF021B2B, 0xFF053B5C), ia(0x2638BDF8, 0x0F38BDF8), cc(0xFF7DD3FC), cc(0xFFE6F6FF), cc(0xFF38BDF8),
        grad = ia(0xFF22D3EE, 0xFF3B82F6)),
    Th("Rose gold", ia(0xFF2A1518, 0xFF4A2530), ia(0x2BF5C6AA, 0x10F5C6AA), cc(0xFFF5C6AA), cc(0xFFFFF0EA), cc(0xFFE8B4A0),
        grad = ia(0xFFF5C6AA, 0xFFE59AA8)),
    Th("Emerald forest", ia(0xFF04180F, 0xFF0B3D2A), ia(0x2634D399, 0x0F34D399), cc(0xFF6EE7B7), cc(0xFFE8FFF4), cc(0xFF34D399),
        grad = ia(0xFF34D399, 0xFFA3E635)),
    Th("Synthwave sunset", ia(0xFF140A2B, 0xFF4B1D6E, 0xFFB5367A), ia(0x2EFFFFFF, 0x10FFFFFF), cc(0xFFFF9AD5), cc(0xFFFFFFFF), cc(0xFFFF6EC7),
        grad = ia(0xFFFF6EC7, 0xFFFFB86B)),
    Th("Studio dark", ia(0xFF000000), ia(0xFF1C1C1E, 0xFF1C1C1E), cc(0xFF48484A), cc(0xFFFFFFFF), cc(0xFFF2F2F7), flat = true, studio = true)
)

/** Current look: theme + user accent override + glass strength. */
class Cur(val t: Th, accOv: Int, val mul: Float) {
    private fun lum(c: Int) = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
    val gold: Int = if (accOv != 0) accOv else t.accent
    val text: Int = t.text
    val muted: Int = if (t.luxe) cc(0xFFB9A98A) else A(t.text, 0.62f)
    val label: Int = if (t.luxe) cc(0xFFC9A96A) else A(gold, 0.85f)
    val tint: Int = (t.tint[0] and 0x00FFFFFF) or cc(0xFF000000)
    private val gs: IntArray = if (accOv != 0) intArrayOf(accOv, accOv, accOv)
        else if (t.grad.size == 1) intArrayOf(t.grad[0], t.grad[0], t.grad[0])
        else intArrayOf(t.grad[0], t.grad[t.grad.size / 2], t.grad[t.grad.size - 1])
    val g1: Int = gs[0]
    val g2: Int = gs[1]
    val g3: Int = gs[2]
    val onGold: Int = if (t.luxe && accOv == 0) cc(0xFF1A1408) else if (lum(gold) > 0.58f) cc(0xFF000000) else cc(0xFFFFFFFF)
    val k: Float = mul

    fun fill(strong: Boolean): IntArray {
        val kk = (if (strong) 1.35f else 1f) * mul * 0.78f
        val white = cc(0xFFFFFFFF)
        return when {
            t.luxe -> intArrayOf(A(cc(0xFFFFF0D2), (0.085f * kk).coerceIn(0.02f, 0.22f)), A(cc(0xFFFFF0D2), (0.042f * kk).coerceIn(0.01f, 0.14f)))
            t.obsidian -> intArrayOf(A(white, (0.16f * kk).coerceIn(0.03f, 0.28f)), A(white, (0.06f * kk).coerceIn(0.01f, 0.14f)), A(white, (0.03f * kk).coerceIn(0.005f, 0.08f)))
            else -> IntArray(t.tint.size) { i -> A(t.tint[i], ((t.tint[i] ushr 24) / 255f * kk).coerceIn(0f, 1f)) }
        }
    }

    fun rimColors(strong: Boolean): IntArray {
        val kk = (if (strong) 1.35f else 1f) * mul
        val white = cc(0xFFFFFFFF)
        val rc = if (t.studio && strong) cc(0xFF8E8E93) else t.rim
        return when {
            t.flat -> intArrayOf(rc, rc)
            t.luxe -> intArrayOf(A(gold, (0.32f * kk).coerceIn(0.12f, 0.55f)), A(gold, (0.18f * kk).coerceIn(0.06f, 0.35f)))
            t.obsidian -> intArrayOf(A(white, (0.38f * kk).coerceIn(0.12f, 0.56f)), A(white, (0.12f * kk).coerceIn(0.04f, 0.22f)), A(white, (0.08f * kk).coerceIn(0.03f, 0.16f)))
            else -> intArrayOf(A(t.rim, 0.68f), A(t.rim, 0.12f), A(t.rim, 0.32f))
        }
    }
}

/** Library glass: gradient tint fill with a gradient rim (same look as the Sahil Studio player). */
class ThGlass(private val r: Float, private val fillC: IntArray, private val rimC: IntArray, private val sw: Float, private val shine: Float = 1f) : Drawable() {
    private val fp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw }
    private val sheenP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val streakP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
    private val rect = RectF()
    private val rect2 = RectF()
    private val rect3 = RectF()
    override fun onBoundsChange(b: Rect) {
        super.onBoundsChange(b)
        val h = b.height().toFloat()
        val w = b.width().toFloat()
        rect.set(b)
        rect2.set(b.left + sw / 2, b.top + sw / 2, b.right - sw / 2, b.bottom - sw / 2)
        rect3.set(b.left + sw + 1.5f, b.top + sw + 1.5f, b.right - sw - 1.5f, b.bottom - sw - 1.5f)
        fp.shader = LinearGradient(0f, 0f, 0f, h, fillC, null, Shader.TileMode.CLAMP)
        rp.shader = LinearGradient(0f, 0f, 0f, h, rimC, null, Shader.TileMode.CLAMP)
        val white = 0xFFFFFFFF.toInt()
        sheenP.shader = LinearGradient(0f, 0f, 0f, h * 0.5f, A(white, 0.17f * shine), A(white, 0f), Shader.TileMode.CLAMP)
        streakP.shader = LinearGradient(0f, 0f, w, h, intArrayOf(A(white, 0.10f * shine), A(white, 0f), A(white, 0.05f * shine)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        edgeP.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(A(white, 0.14f * shine), A(white, 0.02f * shine), A(white, 0.07f * shine)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }
    override fun draw(c: Canvas) {
        if (rect.isEmpty) return
        c.drawRoundRect(rect, r, r, fp)
        if (shine > 0f) {
            c.drawRoundRect(rect, r, r, sheenP)
            c.drawRoundRect(rect, r, r, streakP)
            c.drawRoundRect(rect3, maxOf(r - sw - 1.5f, 1f), maxOf(r - sw - 1.5f, 1f), edgeP)
        }
        c.drawRoundRect(rect2, r, r, rp)
    }
    override fun setAlpha(alpha: Int) { }
    override fun setColorFilter(cf: ColorFilter?) { }
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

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
        fill.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(A(tint, 0.10f * k), A(tint, 0.025f * k), A(tint, 0.05f * k)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        sheen.shader = LinearGradient(0f, 0f, 0f, h * 0.46f, A(white, 0.30f * k), A(white, 0f), Shader.TileMode.CLAMP)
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
    private val thumbPool = Executors.newFixedThreadPool(2)
    private val fastPool = Executors.newSingleThreadExecutor()
    private val vlc = VlcInline(this)
    private val fixPlans = HashMap<String, MkvFix.Plan>()
    private val fixChecked = HashSet<String>()
    private var playToken = 0
    private val thumbs = LruCache<String, Bitmap>(80)
    private lateinit var prefs: SharedPreferences   // resume positions
    private lateinit var sp: SharedPreferences      // settings, favourites, streams, crash
    private lateinit var th: Cur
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
    private lateinit var decChip: TextView
    private lateinit var quickRow: LinearLayout
    private lateinit var morePanelHost: FrameLayout
    private lateinit var morePanel: LinearLayout
    private lateinit var moreScroll: ScrollView
    private lateinit var stepL: TextView
    private lateinit var stepR: TextView
    private var effectsOn = false
    private var themeBg: Drawable? = null
    private var lastRendered = -1
    private var frozenTicks = 0
    private var firstFrameSeen = false
    private var noPicTicks = 0
    private var repeatMode = 0     // 0 off, 1 one, 2 all
    private var shuffleOn = false
    private var muted = false
    private var audioOnly = false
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
    private var tab = 0            // 0 folders, 1 videos, 2 favorites, 3 recent, 4 stream
    private var page = 0           // 0 library, 3 settings
    private var folder: String? = null
    private var query = ""
    private var sortMode = 0
    private var vmFolders = 0   // 0 = compact list, 1 = large cards, 2 = grid
    private var vmVideos = 0
    private var currentUri: Uri? = null

    private var eq: Equalizer? = null
    private var boostFx: LoudnessEnhancer? = null
    private lateinit var dimView: View
    private var reverb: PresetReverb? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var effectSession = 0
    private var reverbIdx = 0
    private var bassStrength = 0
    private var virtStrength = 0

    private var brightness = 0f
    private var playBright = -1f   // brightness chosen inside the player only; -1 = phone setting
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
    private val hideUi = Runnable { if (!dragging && player?.playWhenReady == true && morePanelHost.visibility != View.VISIBLE) setUiVisible(false) }
    private val sleepRun = Runnable { sleepOn = false; player?.pause(); toast("Sleep timer: paused") }
    private val ticker = object : Runnable {
        override fun run() { updateProgress(); handler.postDelayed(this, 500) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("resume", Context.MODE_PRIVATE)
        sp = getSharedPreferences("settings", Context.MODE_PRIVATE)
        installCrashHandler()
        th = Cur(THEMES[sp.getInt("theme", 0).coerceIn(0, THEMES.size - 1)], sp.getInt("acc", 0), sp.getFloat("glass", 1f))
        vmFolders = sp.getInt("vmFolders", 0).coerceIn(0, 2)
        vmVideos = sp.getInt("vmVideos", 0).coerceIn(0, 2)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        themeBg = themeBgDrawable()
        window.setBackgroundDrawable(themeBg)
        root = FrameLayout(this)
        initActs()
        buildLibrary()
        buildPlayer()
        setContentView(root)
        initPlayer()
        if (decMode() == 3) vlc.warmUp()
        vlc.volume = sp.getInt("vlc_vol", 100)
        pushVlcEq()
        playBright = sp.getFloat("playBright", -1f)
        applyImmersive()
        val d = intent?.data
        if (intent?.action == Intent.ACTION_VIEW && d != null) play(d, null) else startLibrary()
        if (sp.getBoolean("reopen", false)) { sp.edit().putBoolean("reopen", false).apply(); nav(3) }
        sp.getString("crash", null)?.let { showCrash(it) }
    }

    // ---------- Theme background / wallpaper ----------
    private fun lumOf(c: Int) = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
    private fun isLight() = lumOf(th.t.bg[0]) > 0.6f
    private fun wallFile() = File(filesDir, "wall.jpg")
    private fun sheetColors(): IntArray = if (isLight()) intArrayOf(0xFFFFFFFF.toInt(), 0xFFF3ECE3.toInt()) else intArrayOf(0xFF15120E.toInt(), 0xFF050403.toInt())
    private fun refreshBg() {
        themeBg = themeBgDrawable()
        if (!::playerLayer.isInitialized || playerLayer.visibility != View.VISIBLE) window.setBackgroundDrawable(themeBg)
    }
    private fun reopenSettings() { sp.edit().putBoolean("reopen", true).apply(); recreate() }

    private fun themeBgDrawable(): Drawable {
        val t = th.t
        val base: Drawable = if (t.bg.size == 1) ColorDrawable(t.bg[0]) else GradientDrawable(GradientDrawable.Orientation.TL_BR, t.bg)
        val photo = sp.getInt("bgm", 0) == 3 || t.name == "Custom wallpaper"
        if (!photo || !wallFile().exists()) return base
        return try {
            val dm = resources.displayMetrics
            val bo = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(wallFile().path, bo)
            var ss = 1
            while (bo.outWidth / ss > 1800 || bo.outHeight / ss > 1800) ss *= 2
            val src = BitmapFactory.decodeFile(wallFile().path, BitmapFactory.Options().apply { inSampleSize = ss }) ?: return base
            val tr = dm.widthPixels.toFloat() / dm.heightPixels
            val sr = src.width.toFloat() / src.height
            val cw: Int
            val ch: Int
            if (sr > tr) { ch = src.height; cw = (ch * tr).toInt() } else { cw = src.width; ch = (cw / tr).toInt() }
            var bmp = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, cw, ch)
            val blur = sp.getFloat("blur", 0f)
            if (blur > 0.5f) {
                val f = 2 + (blur / 3f).toInt()
                val small = Bitmap.createScaledBitmap(bmp, (bmp.width / f).coerceAtLeast(8), (bmp.height / f).coerceAtLeast(8), true)
                bmp = Bitmap.createScaledBitmap(small, bmp.width, bmp.height, true)
            }
            LayerDrawable(arrayOf(BitmapDrawable(resources, bmp), ColorDrawable(A(Color.BLACK, sp.getFloat("dim", 0f)))))
        } catch (_: Throwable) { base }
    }

    private fun pickPhoto() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }
        startActivityForResult(i, 3)
    }

    private fun savePhoto(u: Uri) {
        pool.execute {
            try {
                val bo = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bo) }
                var ss = 1
                while (bo.outWidth / ss > 2400 || bo.outHeight / ss > 2400) ss *= 2
                val bmp = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = ss }) }
                if (bmp != null) FileOutputStream(wallFile()).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                runOnUiThread {
                    if (sp.getInt("bgm", 0) != 3 && th.t.name != "Custom wallpaper") sp.edit().putInt("bgm", 3).apply()
                    refreshBg(); nav(3); toast("Photo set")
                }
            } catch (_: Throwable) { runOnUiThread { toast("Could not load photo") } }
        }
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
    // placement: 0 = control-bar slot, 1 = top bar, 2 = More panel, 3 = quick row
    private fun initActs() {
        acts = listOf(
            Act("audio", "Audio track", R.drawable.ic_audio, 2, { showTracks(C.TRACK_TYPE_AUDIO, "Audio track") }),
            Act("aspect", "Aspect", R.drawable.ic_aspect, 2, { cycleAspect() }),
            Act("subs", "Subtitles", R.drawable.ic_subs, 1, { showTracks(C.TRACK_TYPE_TEXT, "Subtitles") }),
            Act("pic", "Picture", R.drawable.ic_picture, 1, { showPicture() }),
            Act("speed", "Speed", R.drawable.ic_speed, 3, { showSpeed() }, { speed != 1f }),
            Act("shot", "Screenshot", R.drawable.ic_shot, 3, { takeShot() }),
            Act("aonly", "Audio only", R.drawable.ic_headphones, 3, { toggleAudioOnly() }, { audioOnly }),
            Act("rotate", "Rotate screen", R.drawable.ic_rotate, 3, { rotateScreen() }),
            Act("ab", "A-B repeat", R.drawable.ic_ab, 2, { toggleAb() }, { abA >= 0 }),
            Act("lock", "Lock", R.drawable.ic_lock, 2, { lockScreen() }),
            Act("eq", "Audio lab", R.drawable.ic_eq, 2, { showAudio() }),
            Act("repeat", "Repeat", R.drawable.ic_repeat, 2, { cycleRepeat() }, { repeatMode != 0 }),
            Act("shuffle", "Shuffle", R.drawable.ic_shuffle, 2, { toggleShuffle() }, { shuffleOn }),
            Act("mute", "Mute", R.drawable.ic_mute, 2, { toggleMute() }, { muted }),
            Act("subsize", "Subtitle size", R.drawable.ic_text, 2, { showSubSize() }),
            Act("skip", "Skip 85s", R.drawable.ic_fwd10, 2, { seekBy(85000L) }),
            Act("dim", "Screen dim", R.drawable.ic_sleep, 2, { showDim() }, { dimView.alpha > 0.01f }),
            Act("dec", "Decoder", R.drawable.ic_chip, 2, { showDecoder() }),
            Act("vlc", "VLC engine", R.drawable.ic_chip, 2, { openVlc() }),
            Act("sleep", "Sleep timer", R.drawable.ic_sleep, 2, { showSleep() }, { sleepOn }),
            Act("pip", "Picture-in-picture", R.drawable.ic_pip, 2, { enterPip() }),
            Act("info", "Media info", R.drawable.ic_info, 2, { showInfo() }),
            Act("diag", "Diagnose (why it fails)", R.drawable.ic_info, 2, { showDiagnose() })
        )
    }

    private fun slotId(side: String) = sp.getString("slot$side", if (side == "L") "audio" else "aspect") ?: "audio"
    private fun slotAct(side: String): Act = acts.firstOrNull { it.id == slotId(side) } ?: acts[0]
    private fun placeOf(a: Act) = if (a.id == slotId("L") || a.id == slotId("R")) 0 else sp.getInt("place_${a.id}", a.def)

    private fun speedLabel() = if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

    private fun plainIcon(a: Act): View = ImageView(this).apply {
        setImageResource(a.icon); setColorFilter(if (a.on()) th.gold else th.text); setPadding(dp(10), dp(10), dp(10), dp(10))
        setOnClickListener { safe { a.go() }; scheduleHide() }
    }

    private fun quickLabel(a: Act): String = when (a.id) {
        "speed" -> speedLabel()
        "shot" -> "Shot"
        "aonly" -> "Audio only"
        "rotate" -> "Rotate"
        "aspect" -> "Fit"
        else -> a.label
    }

    private fun quickBtn(a: Act): View {
        val click = View.OnClickListener { safe { a.go() }; scheduleHide() }
        val tint = if (a.on()) th.gold else th.text
        val pill = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = lg(19); setPadding(dp(11), 0, dp(13), 0); setOnClickListener(click) }
        pill.addView(ImageView(this).apply { setImageResource(a.icon); setColorFilter(tint) }, lp(dp(18), dp(18)))
        pill.addView(TextView(this).apply {
            text = quickLabel(a); textSize = 11.5f; setTextColor(tint); typeface = Typeface.DEFAULT_BOLD; maxLines = 1
            setPadding(dp(6), 0, 0, 0); readable(this)
        })
        return pill
    }

    private fun slotBtn(side: String, v: ImageView) {
        val a = slotAct(side)
        v.setImageResource(a.icon); v.setColorFilter(if (a.on()) th.gold else th.text)
        v.setOnClickListener { safe { a.go() }; scheduleHide() }
    }

    private fun buildBars() {
        topIcons.removeAllViews(); quickRow.removeAllViews()
        for (a in acts) if (placeOf(a) == 1) topIcons.addView(plainIcon(a), lp(dp(42), dp(44)))
        for (a in acts) if (placeOf(a) == 3) quickRow.addView(quickBtn(a), lp(-2, dp(38)).apply { setMargins(0, 0, dp(8), 0) })
        if (acts.any { placeOf(it) == 2 }) quickRow.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_expand); setColorFilter(th.text); background = lg(19); setPadding(dp(9), dp(9), dp(9), dp(9))
            setOnClickListener { safe { toggleMorePanel() } }
        }, lp(dp(40), dp(38)))
        decChip.text = decNames[decMode()]
        slotBtn("L", slotL); slotBtn("R", slotR)
        stepL.text = "$step"; stepR.text = "$step"
    }

    private fun morePanelClose() { morePanelHost.visibility = View.GONE }

    private fun secLabel(t: String): TextView = TextView(this).apply {
        text = t; textSize = 9.5f; letterSpacing = 0.16f; setTextColor(th.label); setPadding(dp(4), dp(9), 0, dp(3))
    }

    private fun tileBg(on: Boolean) = GradientDrawable().apply {
        cornerRadius = dp(14).toFloat()
        setColor(if (on) th.gold else A(th.text, 0.09f))
        setStroke(dp(1), if (on) th.gold else A(th.text, 0.16f))
    }

    private fun addTiles(list: List<Act>) {
        for (rowL in list.chunked(5)) {
            val r = LinearLayout(this)
            for (a in rowL) {
                val on = a.on()
                val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(1), dp(3), dp(1), dp(2)) }
                cell.addView(ImageView(this).apply {
                    setImageResource(a.icon); setColorFilter(if (on) th.onGold else th.text); background = tileBg(on)
                    setPadding(dp(11), dp(11), dp(11), dp(11))
                }, lp(dp(42), dp(42)))
                cell.addView(TextView(this).apply {
                    text = a.label; textSize = 9.5f; setTextColor(th.text); gravity = Gravity.CENTER; maxLines = 2
                    setPadding(0, dp(3), 0, 0); readable(this)
                })
                cell.setOnClickListener { morePanelClose(); safe { a.go() } }
                r.addView(cell, lp(0, -2, 1f))
            }
            repeat(5 - rowL.size) { r.addView(View(this), lp(0, 1, 1f)) }
            morePanel.addView(r)
        }
    }

    private fun decoderSegment(): LinearLayout {
        val seg = LinearLayout(this).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(A(Color.BLACK, 0.35f)); setStroke(dp(1), A(th.text, 0.14f)) }
        }
        decNames.forEachIndexed { i, n ->
            val sel = i == decMode()
            seg.addView(TextView(this).apply {
                text = n; textSize = 12.5f; gravity = Gravity.CENTER
                typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (sel) th.onGold else th.text)
                if (sel) background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(th.gold) }
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { morePanelClose(); safe { switchDecoder(i) } }
            }, lp(0, -2, 1f))
        }
        return seg
    }

    private fun toggleMorePanel() {
        if (morePanelHost.visibility == View.VISIBLE) { morePanelClose(); return }
        morePanel.removeAllViews()
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply { text = "More"; textSize = 15f; setTextColor(th.text); typeface = tfTitle(); readable(this) }, lp(0, -2, 1f))
        head.addView(TextView(this).apply { text = "tap outside to close"; textSize = 10.5f; setTextColor(th.label) })
        morePanel.addView(head)
        val groups = listOf(
            "PLAYBACK" to listOf("ab", "repeat", "shuffle", "sleep", "speed", "skip"),
            "PICTURE & SOUND" to listOf("audio", "subs", "aspect", "pic", "dim", "eq", "mute", "subsize"),
            "TOOLS" to listOf("lock", "pip", "shot", "aonly", "rotate", "info", "diag")
        )
        val shown = HashSet<String>()
        for ((title, ids) in groups) {
            val list = acts.filter { it.id in ids && placeOf(it) == 2 }
            if (list.isNotEmpty()) {
                morePanel.addView(secLabel(title))
                addTiles(list)
                list.forEach { shown.add(it.id) }
            }
        }
        val rest = acts.filter { placeOf(it) == 2 && it.id !in shown && it.id != "dec" && it.id != "vlc" }
        if (rest.isNotEmpty()) { morePanel.addView(secLabel("OTHER")); addTiles(rest) }
        morePanel.addView(secLabel("DECODER ENGINE"))
        morePanel.addView(decoderSegment())
        (moreScroll.layoutParams as FrameLayout.LayoutParams).topMargin = topBar.height + dp(2)
        moreScroll.scrollTo(0, 0)
        morePanelHost.visibility = View.VISIBLE
        handler.removeCallbacks(hideUi)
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
        libLayer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(10), dp(14), dp(6)) }
        val tcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tcol.addView(TextView(this).apply { text = "One3 Infinite"; textSize = 28f; setTextColor(th.text); typeface = tfTitle() })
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

        val chipScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(dp(14), 0, dp(14), dp(8)) }
        val row = LinearLayout(this)
        arrayOf("Folders", "Videos", "Favorites", "Recent", "Stream").forEachIndexed { i, n ->
            val c = chip(n) { tab = i; folder = null; loadLibrary() }
            tabViews.add(c)
            row.addView(c, lp(-2, -2).apply { setMargins(0, 0, dp(8), 0) })
        }
        chipScroll.addView(row)
        libraryPage.addView(chipScroll)

        midRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, dp(18), dp(6)) }
        backBtn = TextView(this).apply {
            setTextColor(th.gold); textSize = 14f; visibility = View.GONE; typeface = tfTitle()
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

        pinchFrame = PinchFrame(this) { spread ->
            val inFolders = tab == 0 && folder == null
            val cur = if (inFolders) vmFolders else vmVideos
            val nxt = (cur + (if (spread) 1 else -1)).coerceIn(0, 2)
            if (nxt != cur) {
                if (inFolders) { vmFolders = nxt; sp.edit().putInt("vmFolders", nxt).apply() }
                else { vmVideos = nxt; sp.edit().putInt("vmVideos", nxt).apply() }
                refreshView()
            }
            toast(arrayOf("Compact list", "Large cards", "Grid")[nxt])
        }
        gridView = GridView(this).apply {
            numColumns = 2; horizontalSpacing = dp(10); verticalSpacing = dp(10)
            setPadding(dp(14), 0, dp(14), dp(12)); clipToPadding = false
            selector = ColorDrawable(0); cacheColorHint = 0; adapter = EntryAdapter(2); visibility = View.GONE
            setOnItemClickListener { _, _, pos, _ -> onEntry(pos) }
            setOnItemLongClickListener { _, _, pos, _ -> onEntryLong(pos); true }
        }
        listView = ListView(this).apply {
            divider = ColorDrawable(0); dividerHeight = dp(10)
            setPadding(dp(14), 0, dp(14), dp(12)); clipToPadding = false
            selector = ColorDrawable(0); cacheColorHint = 0; adapter = listAdapter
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
            text = "\u2039  Settings"; textSize = 22f; setTextColor(th.text); typeface = tfTitle()
            setPadding(0, dp(8), 0, dp(4)); setOnClickListener { nav(0) }
        })

        val stab = sp.getInt("stab", 0).coerceIn(0, 4)
        val stabNames = arrayOf("Look", "Playback", "Video & Audio", "Buttons", "Help")
        val stabHs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val stabRow = LinearLayout(this).apply { setPadding(0, dp(6), 0, dp(4)) }
        stabNames.forEachIndexed { i, n ->
            stabRow.addView(chip(n) { sp.edit().putInt("stab", i).apply(); nav(3) }.also { styleChip(it, stab == i) },
                lp(-2, -2).apply { setMargins(0, 0, dp(8), 0) })
        }
        stabHs.addView(stabRow)
        col.addView(stabHs)

        if (stab == 0) {
        col.addView(sectionLabel("THEME"))
        val showAll = sp.getBoolean("showAllThemes", false)
        for (rowL in (if (showAll) THEMES else THEMES.take(4)).chunked(2)) {
            val r = LinearLayout(this)
            for (t in rowL) r.addView(themeCard(t, THEMES.indexOf(t)), lp(0, dp(78), 1f).apply { setMargins(dp(4), dp(5), dp(4), dp(5)) })
            if (rowL.size == 1) r.addView(View(this), lp(0, dp(78), 1f))
            col.addView(r)
        }
        col.addView(TextView(this).apply {
            text = if (showAll) "Show fewer themes" else "Show all ${THEMES.size} themes"
            setTextColor(A(th.text, 0.7f)); textSize = 13f; setPadding(dp(4), dp(8), dp(4), dp(8))
            setOnClickListener { sp.edit().putBoolean("showAllThemes", !showAll).apply(); nav(3) }
        })

        col.addView(sectionLabel("BACKGROUND"))
        val bgm = sp.getInt("bgm", 0)
        val br = LinearLayout(this)
        br.addView(chip("Theme") { sp.edit().putInt("bgm", 0).apply(); refreshBg(); nav(3) }.also { styleChip(it, bgm != 3) },
            lp(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        br.addView(chip("Photo") { sp.edit().putInt("bgm", 3).apply(); refreshBg(); nav(3) }.also { styleChip(it, bgm == 3) },
            lp(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        col.addView(br)
        if (bgm == 3 || th.t.name == "Custom wallpaper") {
            val pr = LinearLayout(this)
            pr.addView(chip("Choose photo") { pickPhoto() }, lp(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            pr.addView(chip("Remove") {
                wallFile().delete(); sp.edit().putInt("bgm", 0).apply(); refreshBg(); nav(3)
            }, lp(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            col.addView(pr, lp(-1, -2).apply { topMargin = dp(10) })
            col.addView(note("BLUR  (0 = clear)"))
            col.addView(sliderEnd(30, sp.getFloat("blur", 0f).toInt()) { sp.edit().putFloat("blur", it.toFloat()).apply(); refreshBg() })
            col.addView(note("DIM  (0 = fully transparent look)"))
            col.addView(sliderEnd(100, (sp.getFloat("dim", 0f) * 100).toInt()) { sp.edit().putFloat("dim", it / 100f).apply(); refreshBg() })
        }

        col.addView(sectionLabel("ACCENT COLOUR"))
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val ar2 = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(4)) }
        ar2.addView(chip("Theme") { sp.edit().putInt("acc", 0).apply(); reopenSettings() }.also { styleChip(it, sp.getInt("acc", 0) == 0) },
            lp(-2, dp(40)).apply { setMargins(0, 0, dp(10), 0) })
        for (c in intArrayOf(cc(0xFFE8C480), cc(0xFFF3B27A), cc(0xFFFF9933), cc(0xFFFF6EC7), cc(0xFFFF5A5F), cc(0xFF2DD4BF), cc(0xFF38BDF8), cc(0xFFB06CFF), cc(0xFFFFFFFF), cc(0xFF34D399))) {
            val dot = View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c); if (sp.getInt("acc", 0) == c) setStroke(dp(3), Color.WHITE) }
                setOnClickListener { sp.edit().putInt("acc", c).apply(); reopenSettings() }
            }
            ar2.addView(dot, lp(dp(40), dp(40)).apply { setMargins(0, 0, dp(10), 0) })
        }
        hs.addView(ar2)
        col.addView(hs)

        col.addView(sectionLabel("GLASS STRENGTH"))
        val gr = LinearLayout(this)
        val gl = sp.getFloat("glass", 1f)
        for ((nm, v) in listOf("Low" to 0.6f, "Normal" to 1f, "High" to 1.6f)) {
            gr.addView(chip(nm) { sp.edit().putFloat("glass", v).apply(); reopenSettings() }.also { styleChip(it, Math.abs(gl - v) < 0.05f) },
                lp(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        col.addView(gr)

        }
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
        if (stab == 1) {
        col.addView(sectionLabel("PLAYBACK"))
        toggle("Gestures", "Swipe seek, brightness, volume, pinch zoom", "gestures", true)
        toggle("Resume playback", "Continue from where you stopped", "resume", true)
        toggle("Play next automatically", "Go to the next item in the list", "autonext", true)
        toggle("Auto picture-in-picture", "Shrink video when you leave the app", "autopip", true)
        toggle("Keep playing in background", "Audio continues when you leave the app (may stop on some phones)", "bgplay", false)
        toggle("Auto-switch to VLC engine", "If a video does not start or freezes, continue with the VLC engine", "autovlc", true)
        val sr2 = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        sr2.addView(TextView(this).apply { text = "Seek step  (buttons, double-tap)"; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
        val stepTv = TextView(this).apply { text = "${step}s"; textSize = 13f; setTextColor(th.gold) }
        sr2.addView(stepTv)
        sr2.setOnClickListener {
            val opts = intArrayOf(5, 10, 15, 30)
            val n = opts[(opts.indexOf(step) + 1) % opts.size]
            sp.edit().putInt("step", n).apply(); stepTv.text = "${n}s"; buildBars()
        }
        col.addView(sr2, lp(-1, -2).apply { setMargins(0, dp(8), 0, 0) })

        }
        if (stab == 2) {
        col.addView(sectionLabel("VIDEO DECODER (4K / 10-BIT / HEVC)"))
        val dr = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        dr.addView(TextView(this).apply { text = decNames[decMode()]; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
        dr.addView(TextView(this).apply { text = "CHANGE"; textSize = 10f; letterSpacing = 0.15f; setTextColor(th.gold) })
        dr.setOnClickListener { showDecoder(); }
        col.addView(dr, lp(-1, -2).apply { setMargins(0, dp(4), 0, 0) })
        col.addView(note("HW = hardware only.  HW+ = hardware video + software audio (best for 4K, 10-bit, Dolby / DTS).  SW = everything in software.  VLC = VLC engine. You can also change it inside the player (More > Decoder)."))

        col.addView(sectionLabel("AUDIO"))
        val ar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        ar.addView(TextView(this).apply { text = "Audio lab  (equalizer, reverb, bass)"; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
        ar.addView(TextView(this).apply { text = "OPEN"; textSize = 10f; letterSpacing = 0.15f; setTextColor(th.gold) })
        ar.setOnClickListener { showAudio() }
        col.addView(ar, lp(-1, -2).apply { setMargins(0, dp(4), 0, 0) })

        }
        if (stab == 3) {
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
        col.addView(note("Tap to move a button: Top bar, Quick row (round buttons under the title) or More panel."))
        val names = arrayOf("", "Top bar", "More panel", "Quick row")
        for (a in acts) {
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(12), dp(16), dp(12)) }
            r.addView(ImageView(this).apply { setImageResource(a.icon); setColorFilter(th.text) }, lp(dp(22), dp(22)))
            r.addView(TextView(this).apply { text = a.label; textSize = 15f; setTextColor(th.text); setPadding(dp(14), 0, 0, 0) }, lp(0, -2, 1f))
            val inSlot = placeOf(a) == 0
            val pl = TextView(this).apply { text = if (inSlot) "Control bar" else names[placeOf(a)]; textSize = 12f; setTextColor(if (inSlot) th.muted else th.gold) }
            r.addView(pl)
            if (!inSlot) r.setOnClickListener {
                val n = when (placeOf(a)) { 1 -> 3; 3 -> 2; else -> 1 }
                sp.edit().putInt("place_${a.id}", n).apply(); pl.text = names[n]; buildBars()
            }
            col.addView(r, lp(-1, -2).apply { setMargins(0, dp(8), 0, 0) })
        }

        }
        if (stab == 4) {
        col.addView(sectionLabel("TROUBLESHOOTING"))
        val dg = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        dg.addView(TextView(this).apply { text = "Diagnose last played file"; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
        dg.addView(TextView(this).apply { text = "RUN"; textSize = 10f; letterSpacing = 0.15f; setTextColor(th.gold) })
        dg.setOnClickListener { showDiagnose() }
        col.addView(dg, lp(-1, -2).apply { setMargins(0, dp(4), 0, 0) })
        col.addView(sectionLabel("ABOUT"))
        col.addView(TextView(this).apply {
            text = "One3 Infinite - Video Player\nVersion ${BuildConfig.VERSION_NAME}\nDeveloper: One3 Infinite Studio\nFFmpeg decoders via NextLib (GPL-3.0)"
            textSize = 13f; setTextColor(th.muted); background = glass(20); setPadding(dp(16), dp(14), dp(16), dp(14))
        })
        }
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
        if (tab == 3) { allItems = recentList(); refreshView(); return }
        if (tab == 4) { refreshView(); return }
        pool.execute {
            val list = ArrayList<Media>()
            val base = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val basic = arrayOf("_id", "_display_name", "duration", "bucket_display_name", "_size", "width", "height")
            var withHdr = Build.VERSION.SDK_INT >= 30
            for (attempt in 0..1) {
                try {
                    val proj = if (withHdr) basic + "color_transfer" else basic
                    contentResolver.query(base, proj, null, null, "date_added DESC")?.use { c ->
                        while (c.moveToNext()) {
                            val tr = if (withHdr) c.getInt(7) else 0
                            val hdr = when (tr) { 0 -> 0; 6 -> 2; 7 -> 3; else -> 1 }
                            list.add(Media(ContentUris.withAppendedId(base, c.getLong(0)), c.getString(1) ?: "Media", c.getLong(2), c.getString(3) ?: "", c.getLong(4), c.getInt(5), c.getInt(6), hdr))
                        }
                    }
                    break
                } catch (_: Exception) {
                    list.clear()
                    if (!withHdr) break
                    withHdr = false
                }
            }
            runOnUiThread { allItems = list; refreshView() }
        }
    }

    private fun hdrLabel(m: Media): String? = when (m.hdr) { 1 -> "SDR"; 2 -> "HDR10"; 3 -> "HLG"; else -> null }

    private fun subtitleOf(m: Media): String {
        val star = if (isFav(m.uri)) "\u2605 " else ""
        val parts = ArrayList<String>()
        resLabel(m)?.let { parts.add(it) }
        hdrLabel(m)?.let { parts.add(it) }
        if (m.size > 0L) parts.add(fmtSize(m.size))
        if (parts.isEmpty() && m.dur > 0) parts.add(fmt(m.dur))
        if (tab == 1 && m.sub.isNotEmpty()) parts.add(m.sub)
        return "$star${parts.joinToString(" \u00B7 ")}".trim()
    }

    private fun refreshView() {
        updateTabs()
        val stream = tab == 4
        streamPage.visibility = if (stream) View.VISIBLE else View.GONE
        pinchFrame.visibility = if (stream) View.GONE else View.VISIBLE
        midRow.visibility = if (stream) View.GONE else View.VISIBLE
        if (stream) { emptyView.visibility = View.GONE; buildStream(); return }
        val f = folder
        val q = query.lowercase()
        val foldersMode = tab == 0 && f == null
        if (foldersMode) {
            val groups = allItems.groupBy { it.sub }
            folders = groups
                .map { (k, v) -> Folder(k, if (k.isEmpty()) "Unknown" else k, v.size, v.first().uri) }
                .filter { q.isEmpty() || it.name.lowercase().contains(q) }
                .sortedBy { it.name.lowercase() }
            entries = folders.map { fo ->
                val sz = groups[fo.key]?.sumOf { it.size } ?: 0L
                Entry(fo.name, "${fo.count} videos" + (if (sz > 0L) " \u00B7 ${fmtSize(sz)}" else ""), fo.thumb, fo, null)
            }
        } else {
            var l = if (tab == 0) allItems.filter { it.sub == f } else allItems
            if (q.isNotEmpty()) l = l.filter { it.title.lowercase().contains(q) }
            items = when (sortMode) {
                1 -> l.sortedBy { it.title.lowercase() }
                2 -> l.sortedByDescending { it.dur }
                else -> l
            }
            if (tab == 3) items = l
            entries = items.map { Entry(it.title, subtitleOf(it), it.uri, null, it) }
        }
        val mode = if (foldersMode) vmFolders else vmVideos
        curListMode = mode
        gridView.visibility = if (mode == 2) View.VISIBLE else View.GONE
        listView.visibility = if (mode == 2) View.GONE else View.VISIBLE
        listView.dividerHeight = if (mode == 1) dp(10) else dp(6)
        if (lastListMode != mode) { lastListMode = mode; listView.adapter = listAdapter }
        (gridView.adapter as BaseAdapter).notifyDataSetChanged()
        listAdapter.notifyDataSetChanged()
        backBtn.visibility = if (tab == 0 && f != null) View.VISIBLE else View.GONE
        if (f != null) backBtn.text = "\u2039  ${if (f.isEmpty()) "Unknown" else f}"
        emptyView.text = if (tab == 3) "Nothing watched yet.\nVideos you play show up here." else if (tab == 2) "No favorites yet.\nLong-press a video to add it." else "No videos found.\nAllow storage access, or use Stream > Open file."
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
        val fav = isFav(m.uri)
        listSheet(m.title, listOf(if (fav) "Remove from favorites" else "Add to favorites", "Play from start", "Share")) { which ->
            when (which) {
                0 -> toggleFav(m)
                1 -> { prefs.edit().remove(m.uri.toString()).apply(); queue = items; queueIdx = items.indexOfFirst { it.uri == m.uri }; play(m.uri, m.title) }
                2 -> shareMedia(m)
            }
        }
    }

    private fun toggleFav(m: Media) {
        val cur = favList()
        val n = if (cur.any { it.uri == m.uri }) cur.filter { it.uri != m.uri } else listOf(Media(m.uri, m.title, m.dur, "Favorite")) + cur
        sp.edit().putString("favs", n.joinToString("\u0002") { "${it.uri}\u0001${it.title}\u0001${it.dur}" }).apply()
        toast(if (n.size > cur.size) "Added to favorites" else "Removed from favorites")
        if (tab == 2) allItems = favList()
        refreshView()
    }

    private fun shareMedia(m: Media) {
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "video/*"; putExtra(Intent.EXTRA_STREAM, m.uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(i, "Share video"))
        } catch (_: Exception) { toast("Cannot share this file") }
    }

    private fun recentList(): List<Media> = (sp.getString("recent", "") ?: "").split("\u0002").filter { it.isNotBlank() }.mapNotNull { e ->
        val p = e.split("\u0001")
        if (p.size >= 2) Media(Uri.parse(p[0]), p[1], p.getOrNull(2)?.toLongOrNull() ?: 0L, "Recent") else null
    }

    private fun addRecent(u: Uri, title: String, dur: Long) {
        val n = (listOf(Media(u, title.ifEmpty { "Video" }, dur, "Recent")) + recentList().filter { it.uri != u }).take(40)
        sp.edit().putString("recent", n.joinToString("\u0002") { "${it.uri}\u0001${it.title}\u0001${it.dur}" }).apply()
    }

    private fun favList(): List<Media> = (sp.getString("favs", "") ?: "").split("\u0002").filter { it.isNotBlank() }.mapNotNull { e ->
        val p = e.split("\u0001")
        if (p.size >= 2) Media(Uri.parse(p[0]), p[1], p.getOrNull(2)?.toLongOrNull() ?: 0L, "Favorite") else null
    }

    private fun isFav(uri: Uri) = favList().any { it.uri == uri }

    private var curListMode = 0
    private var lastListMode = -1
    private val listAdapter = EntryAdapter(-1)

    private class VH(
        val iv: ImageView, val title: TextView, val sub: TextView,
        val dur: TextView?, val bars: ImageView?, val chips: LinearLayout?, val prog: ProgressBar?
    )

    private inner class EntryAdapter(private val fixedKind: Int) : BaseAdapter() {
        private fun kind() = if (fixedKind >= 0) fixedKind else curListMode
        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 3
        override fun getItemViewType(position: Int) = kind()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val e = entries[position]
            val k = kind()
            val v = convertView ?: when (k) { 0 -> buildCompact(); 1 -> buildCard(); else -> buildTile() }
            val h = v.tag as VH
            val m = e.media
            val playing = m != null && m.uri == currentUri
            h.title.text = e.title
            h.title.setTextColor(if (playing) th.gold else th.text)
            h.sub.text = e.sub
            if (k == 2) {
                v.background = if (playing) glassHi(20) else glass(20)
            } else {
                val d = if (m != null && m.dur > 0) fmt(m.dur) else ""
                h.dur?.text = d
                h.dur?.visibility = if (d.isEmpty()) View.GONE else View.VISIBLE
                h.bars?.visibility = if (playing) View.VISIBLE else View.GONE
                val r = if (k == 1) 24 else 18
                v.background = if (playing) glassHi(r) else glass(r)
            }
            if (k == 1) fillCard(h, e)
            val pb = h.prog
            if (pb != null) {
                if (m != null) {
                    val pos = prefs.getLong(m.uri.toString(), 0L)
                    pb.progress = if (m.dur > 0 && pos > 0) (pos * 100 / m.dur).toInt().coerceIn(0, 100) else 0
                    pb.visibility = View.VISIBLE
                } else pb.visibility = View.GONE
            }
            h.iv.tag = e.thumb
            h.iv.setImageBitmap(null)
            loadThumb(e.thumb, h.iv)
            return v
        }
    }

    private fun resLabel(m: Media): String? {
        if (m.h <= 0 || m.w <= 0) return null
        val big = maxOf(m.w, m.h)
        val small = minOf(m.w, m.h)
        return when {
            big >= 3800 -> "4K"
            big >= 2500 -> "1440p"
            small >= 1000 -> "1080p"
            small >= 700 -> "720p"
            small >= 450 -> "480p"
            else -> "${small}p"
        }
    }

    private fun fmtSize(b: Long): String = if (b >= 1073741824L) "%.1f GB".format(b / 1073741824.0) else "${b / 1048576L} MB"

    private fun chipView(t: String, gold: Boolean): TextView = TextView(this).apply {
        text = t; textSize = 10f; setTextColor(if (gold) th.gold else th.muted); maxLines = 1
        setPadding(dp(8), dp(3), dp(8), dp(3))
        background = GradientDrawable().apply {
            cornerRadius = dp(9).toFloat()
            setColor(if (gold) A(th.gold, 0.10f) else A(th.text, 0.07f))
            setStroke(dp(1), if (gold) A(th.gold, 0.40f) else A(th.text, 0.14f))
        }
    }

    private fun fillCard(h: VH, e: Entry) {
        val box = h.chips ?: return
        box.removeAllViews()
        val m = e.media
        val labels = ArrayList<String>()
        val hasRes = m != null && resLabel(m) != null
        if (m != null) {
            resLabel(m)?.let { labels.add(it) }
            hdrLabel(m)?.let { labels.add(it) }
            if (m.size > 0L) labels.add(fmtSize(m.size))
        } else labels.addAll(e.sub.split(" \u00B7 "))
        labels.forEachIndexed { i, t -> box.addView(chipView(t, hasRes && i == 0), lp(-2, -2).apply { setMargins(0, 0, dp(6), 0) }) }
    }

    private fun roundBg(r: Int = 14) = GradientDrawable().apply {
        cornerRadius = dp(r).toFloat()
        setColor(0xFF161616.toInt()); setStroke(dp(1), A(th.gold, 0.25f))
    }

    private fun durBadge(): TextView = TextView(this).apply {
        textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        setPadding(dp(5), dp(1), dp(5), dp(1))
        background = GradientDrawable().apply { cornerRadius = dp(6).toFloat(); setColor(0xB8000000.toInt()) }
    }

    private fun buildTile(): LinearLayout {
        val tile = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(10), dp(10), dp(12)) }
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = roundBg(); clipToOutline = true }
        tile.addView(iv, lp(-1, dp(96)))
        val t = TextView(this).apply { setTextColor(th.text); textSize = 14f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; typeface = tfBody(); setPadding(dp(4), dp(8), dp(4), 0) }
        val s2 = TextView(this).apply { setTextColor(th.muted); textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(4), dp(2), dp(4), 0) }
        tile.addView(t)
        tile.addView(s2)
        tile.tag = VH(iv, t, s2, null, null, null, null)
        return tile
    }

    /** Small, compact row: thumbnail with duration badge, two-line title, one info line. */
    private fun buildCompact(): LinearLayout {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(6), dp(12), dp(6)) }
        val box = FrameLayout(this)
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = roundBg(10); clipToOutline = true }
        box.addView(iv, FrameLayout.LayoutParams(-1, -1))
        val dur = durBadge()
        box.addView(dur, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM).apply { setMargins(0, 0, dp(3), dp(3)) })
        row.addView(box, lp(dp(76), dp(46)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(11), 0, dp(6), 0) }
        val title = TextView(this).apply { setTextColor(th.text); textSize = 13f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; typeface = tfBody() }
        val sub = TextView(this).apply { setTextColor(th.muted); textSize = 11f; setPadding(0, dp(2), 0, 0); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        val prog = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(th.gold)
            progressBackgroundTintList = ColorStateList.valueOf(A(th.text, 0.15f))
        }
        col.addView(title)
        col.addView(sub)
        col.addView(prog, lp(-1, dp(3)).apply { topMargin = dp(6) })
        row.addView(col, lp(0, -2, 1f))
        val bars = ImageView(this).apply { setImageResource(R.drawable.ic_bars); setColorFilter(th.gold); visibility = View.GONE }
        row.addView(bars, lp(dp(22), dp(22)))
        row.tag = VH(iv, title, sub, dur, bars, null, prog)
        return row
    }

    /** Large card: big thumbnail, bold title, quality chips and a resume progress bar. */
    private fun buildCard(): LinearLayout {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(12), dp(14), dp(12)) }
        val box = FrameLayout(this)
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = roundBg(16); clipToOutline = true }
        box.addView(iv, FrameLayout.LayoutParams(-1, -1))
        val dur = durBadge()
        box.addView(dur, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM).apply { setMargins(0, 0, dp(6), dp(6)) })
        row.addView(box, lp(dp(128), dp(82)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(4), 0) }
        val title = TextView(this).apply { setTextColor(th.text); textSize = 14.5f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; typeface = tfTitle() }
        val chips = LinearLayout(this)
        val prog = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(th.gold)
            progressBackgroundTintList = ColorStateList.valueOf(A(th.text, 0.15f))
        }
        val unused = TextView(this)
        col.addView(title)
        col.addView(chips, lp(-2, -2).apply { topMargin = dp(7) })
        col.addView(prog, lp(-1, dp(3)).apply { topMargin = dp(9) })
        row.addView(col, lp(0, -2, 1f))
        val bars = ImageView(this).apply { setImageResource(R.drawable.ic_bars); setColorFilter(th.gold); visibility = View.GONE }
        row.addView(bars, lp(dp(22), dp(22)))
        row.tag = VH(iv, title, unused, dur, bars, chips, prog)
        return row
    }

    private fun themeCard(t: Th, i: Int): View {
        val sel = THEMES[sp.getInt("theme", 0).coerceIn(0, THEMES.size - 1)] === t
        val f = FrameLayout(this)
        val bgD = if (t.bg.size == 1) GradientDrawable().apply { setColor(t.bg[0]) } else GradientDrawable(GradientDrawable.Orientation.TL_BR, t.bg)
        bgD.cornerRadius = dp(18).toFloat()
        bgD.setStroke(if (sel) dp(2) else dp(1), if (sel) t.accent else A(t.rim, 0.32f))
        f.background = bgD
        f.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, t.tint).apply { cornerRadius = dp(13).toFloat(); setStroke(dp(1), A(t.rim, 0.55f)) }
        }, FrameLayout.LayoutParams(-1, dp(26), Gravity.CENTER).apply { setMargins(dp(18), 0, dp(18), 0) })
        f.addView(TextView(this).apply {
            text = t.name; textSize = 11f; setTextColor(t.text); maxLines = 1; gravity = Gravity.BOTTOM or Gravity.START
            setPadding(dp(8), dp(8), dp(8), dp(8)); if (sel) typeface = Typeface.DEFAULT_BOLD
        }, FrameLayout.LayoutParams(-1, -1))
        f.addView(View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(t.accent) }
        }, FrameLayout.LayoutParams(dp(10), dp(10), Gravity.TOP or Gravity.END).apply { setMargins(0, dp(8), dp(8), 0) })
        f.setOnClickListener { safe { sp.edit().putInt("theme", i).apply(); reopenSettings() } }
        return f
    }

    private fun loadThumb(uri: Uri, iv: ImageView) {
        val key = uri.toString()
        thumbs.get(key)?.let { iv.setImageBitmap(it); return }
        thumbPool.execute {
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
        playerLayer.addView(sv, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        playerLayer.addView(tv, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        subs = SubtitleView(this)
        applySubSize()
        playerLayer.addView(subs, FrameLayout.LayoutParams(-1, -1))
        dimView = View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f }
        playerLayer.addView(dimView, FrameLayout.LayoutParams(-1, -1))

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
                    if (fromUser) { val d = curDur(); if (d > 0) posTv.text = fmt(d * p / 1000) }
                }
                override fun onStartTrackingTouch(s: SeekBar?) { dragging = true; handler.removeCallbacks(hideUi) }
                override fun onStopTrackingTouch(s: SeekBar?) {
                    dragging = false
                    val d = curDur()
                    if (d > 0 && seekOk()) seekToMs(d * (s?.progress ?: 0) / 1000)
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
            if (vlc.active) vlc.toggle() else player?.let {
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

        // top: gradient scrim. Row 1 = back, title + info, glass cluster. Row 2 = quick round buttons.
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xB3000000.toInt(), 0x00000000))
            setPadding(dp(12), dp(22), dp(12), dp(28))
        }
        val r1 = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        r1.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_back); setColorFilter(th.text); background = lg(22); setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { safe { backToLibrary() } }
        }, lp(dp(44), dp(44)))
        val tcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
        titleView = TextView(this).apply {
            setTextColor(th.text); textSize = 15f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; typeface = tfTitle(); readable(this)
        }
        subLine = TextView(this).apply {
            setTextColor(th.text); textSize = 10.5f; maxLines = 1; setPadding(dp(9), dp(3), dp(9), dp(3))
            background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(A(th.text, 0.12f)); setStroke(dp(1), A(th.text, 0.20f)) }
            visibility = View.GONE
        }
        decChip = TextView(this).apply {
            textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(th.onGold); gravity = Gravity.CENTER
            setPadding(dp(10), dp(3), dp(10), dp(3))
            background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(th.gold) }
            setOnClickListener { safe { showDecoder() } }
        }
        val badges = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        badges.addView(decChip, lp(-2, -2).apply { setMargins(0, 0, dp(6), 0) })
        badges.addView(subLine, lp(-2, -2))
        tcol.addView(titleView)
        tcol.addView(badges, lp(-2, -2).apply { topMargin = dp(6) })
        r1.addView(tcol, lp(0, -2, 1f))
        val cluster = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = lg(22); setPadding(dp(6), 0, dp(6), 0) }
        topIcons = LinearLayout(this)
        cluster.addView(topIcons)
        moreBtn = ImageView(this).apply {
            setImageResource(R.drawable.ic_more); setColorFilter(th.text); setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { safe { toggleMorePanel() } }
        }
        cluster.addView(moreBtn, lp(dp(42), dp(44)))
        r1.addView(cluster, lp(-2, dp(44)))
        topBar.addView(r1)
        quickRow = LinearLayout(this)
        val quickScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }
        quickScroll.addView(quickRow)
        topBar.addView(quickScroll, lp(-1, -2).apply { topMargin = dp(10) })
        playerLayer.addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        // More panel: opens at the TOP, right under the bar
        morePanelHost = FrameLayout(this).apply { visibility = View.GONE; setOnClickListener { visibility = View.GONE } }
        morePanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(8)) }
        moreScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false; isClickable = true
            background = LayerDrawable(arrayOf(GradientDrawable().apply { cornerRadius = dp(28).toFloat(); setColor(0xA6101012.toInt()) }, lg(28)))
        }
        moreScroll.addView(morePanel, ViewGroup.LayoutParams(-1, -2))
        morePanelHost.addView(moreScroll, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { setMargins(dp(10), 0, dp(10), 0) })
        playerLayer.addView(morePanelHost, FrameLayout.LayoutParams(-1, -1))
        buildBars()

        osd = TextView(this).apply {
            setTextColor(th.text); textSize = 18f; gravity = Gravity.CENTER; background = lg(24); typeface = tfBody()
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
                    e.x < w / 3f -> seekBy(-step * 1000L)
                    e.x > w * 2f / 3f -> seekBy(step * 1000L)
                    else -> if (vlc.active) vlc.toggle() else player?.let { if (it.isPlaying) it.pause() else it.play() }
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
                    gStart = curPos(); gTarget = gStart
                    if (gMode == 3) volAcc = am().getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                    if (gMode == 2) {
                        val lp = window.attributes
                        if (lp.screenBrightness < 0f) { lp.screenBrightness = systemBrightness(); window.attributes = lp }
                    }
                }
                when (gMode) {
                    1 -> {
                        val dur = curDur()
                        val delta = ((e2.x - e1.x) / w * 90000f).toLong()
                        gTarget = (gStart + delta).coerceIn(0L, dur)
                        osd("${fmt(gTarget)}   (${if (delta >= 0) "+" else "-"}${Math.abs(delta) / 1000}s)")
                    }
                    2 -> {
                        val lp = window.attributes
                        lp.screenBrightness = (lp.screenBrightness + distanceY / h * 1.2f).coerceIn(0.02f, 1f)
                        window.attributes = lp
                        playBright = lp.screenBrightness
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
                if (gMode == 1 && seekOk()) seekToMs(gTarget)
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

    private val step: Int get() = sp.getInt("step", 10)

    private fun seek10(fwd: Boolean): View {
        val f = FrameLayout(this)
        f.addView(ImageView(this).apply {
            setImageResource(if (fwd) R.drawable.ic_fwd10 else R.drawable.ic_back10); setColorFilter(th.text)
        }, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
        val t = TextView(this).apply {
            text = "$step"; textSize = 8f; setTextColor(th.text); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; readable(this)
        }
        f.addView(t, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(4) })
        if (fwd) stepR = t else stepL = t
        f.setOnClickListener { safe { seekBy(if (fwd) step * 1000L else -step * 1000L) }; scheduleHide() }
        return f
    }

    private fun setUiVisible(on: Boolean) {
        val show = on && !locked
        ctl.visibility = if (show) View.VISIBLE else View.GONE
        topBar.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) morePanelHost.visibility = View.GONE
        handler.removeCallbacks(hideUi)
        if (show) { buildBars(); scheduleHide() }
    }

    private fun scheduleHide() { handler.removeCallbacks(hideUi); handler.postDelayed(hideUi, 4000) }

    private fun updateVlcProgress() {
        val t = vlc.time()
        val dur = vlc.length()
        if (!dragging) {
            if (dur > 0) seek.progress = (t * 1000 / dur).toInt()
            posTv.text = fmt(t)
        }
        durTv.text = if (dur > 0) fmt(dur) else "--:--"
        playBtn.setImageResource(if (vlc.isPlaying()) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
    }

    private fun curPos(): Long = if (vlc.active) vlc.time() else (player?.currentPosition ?: 0L)
    private fun curDur(): Long = if (vlc.active) vlc.length() else (player?.duration ?: 0L).coerceAtLeast(0L)
    private fun seekToMs(ms: Long) { if (vlc.active) vlc.seekTo(ms) else player?.seekTo(ms) }

    private fun startVlcInline(uri: Uri, pos: Long) {
        player?.stop()
        player?.clearMediaItems()
        sv.visibility = View.GONE
        tv.visibility = View.GONE
        currentUri = uri
        vlc.onEnded = { runOnUiThread { onEnded() } }
        vlc.onProblem = { m -> runOnUiThread { toast(m) } }
        vlc.start(playerLayer, uri, pos)
        vlc.aspect(aspectMode)
        showPlayer(true)
        setUiVisible(true)
    }

    private fun stopVlcInline() {
        if (!vlc.active) return
        vlc.stop()
        if (useTexture) tv.visibility = View.VISIBLE else sv.visibility = View.VISIBLE
    }

    private fun showVlcTracks(type: Int, title: String) {
        val isText = type == C.TRACK_TYPE_TEXT
        val list = if (isText) vlc.spuTracks() else vlc.audioTracks()
        if (list.isEmpty()) { toast("No tracks"); return }
        listSheet(title, list.map { it.second }) { which -> if (isText) vlc.setSpu(list[which].first) else vlc.setAudio(list[which].first) }
    }

    private fun updateProgress() {
        val p = player ?: return
        if (vlc.active) { updateVlcProgress(); return }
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
            if (bufTicks == 20) onStuck("Video is not starting")
        } else bufTicks = 0
        if (p.playWhenReady && p.playbackState == Player.STATE_READY && !audioOnly && !firstFrameSeen &&
            p.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) {
            noPicTicks++
            if (noPicTicks == 10) onStuck("No picture (video not showing)")
        } else noPicTicks = 0
        val vf = p.videoFormat
        if (p.isPlaying && vf != null && !audioOnly && vf.width >= 640 && (vf.frameRate <= 0f || vf.frameRate >= 10f)) {
            val c = p.videoDecoderCounters
            if (c != null) {
                c.ensureUpdated()
                val rendered = c.renderedOutputBufferCount
                if (rendered < lastRendered) frozenTicks = 0
                else if (rendered - lastRendered < 2) frozenTicks++
                else frozenTicks = 0
                lastRendered = rendered
                if (frozenTicks == 14) onStuck("Video is frozen")
            }
        } else { frozenTicks = 0; lastRendered = -1 }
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
        val light = !on && isLight()
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(!on)
            val c = window.insetsController
            if (c != null) {
                if (on) { c.hide(WindowInsets.Type.systemBars()); c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
                else c.show(WindowInsets.Type.systemBars())
                c.setSystemBarsAppearance(if (light) WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS else 0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
            }
        } else {
            var f = if (on)
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            else 0
            if (light && Build.VERSION.SDK_INT >= 23) f = f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            window.decorView.systemUiVisibility = f
        }
    }

    private fun afterDialog() {
        if (playerLayer.visibility == View.VISIBLE) { setUiVisible(false); applyImmersive() }
    }

    // ---------- Player ----------
    private fun initPlayer() {
        val m = decMode()
        val rf: RenderersFactory = when (m) {
            0 -> NextRenderersFactory(applicationContext).setEnableDecoderFallback(false)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            2 -> NextRenderersFactory(applicationContext).setEnableDecoderFallback(true)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            else -> hybridFactory()
        }
        val lc = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15000, 30000, 250, 1000)
            .setTargetBufferBytes(128 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val p = ExoPlayer.Builder(this, rf).setLoadControl(lc).build()
        if (useTexture) p.setVideoTextureView(tv) else p.setVideoSurfaceView(sv)
        p.volume = if (muted) 0f else 1f
        p.repeatMode = if (repeatMode == 1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt(); videoH = videoSize.height
                logEv("video size ${videoW}x${videoH}")
                fitVideo(); updateSubLine()
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { if (sp.getBoolean("fx_on", false)) setupEffects(audioSessionId) }
            override fun onCues(cueGroup: CueGroup) { subs.setCues(cueGroup.cues) }
            override fun onTracksChanged(tracks: Tracks) {
                val hasVideo = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
                logEv("tracks: " + tracks.groups.joinToString { g -> "t${g.type}:${g.getTrackFormat(0).sampleMimeType}" + (if (g.isSupported) "" else "(UNSUPPORTED)") })
                if (hasVideo && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO)) {
                    offerVlc()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                logEv("ERROR ${error.errorCodeName} ${error.message}")
                val decoderIssue = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                if (decoderIssue && currentUri != null && decMode() != 3) { toast("Switching to VLC engine for this video"); openVlc() }
                else showPlayError(error)
            }
            override fun onPlaybackStateChanged(state: Int) {
                logEv("state=${stateName(state)} pos=${fmt(player?.currentPosition ?: 0L)}")
                if (state == Player.STATE_READY) logEv("seekable=${player?.isCurrentMediaItemSeekable} duration=${player?.duration}ms")
                if (state == Player.STATE_ENDED) onEnded()
            }
            override fun onIsLoadingChanged(isLoading: Boolean) { logEv("loading=$isLoading") }
            override fun onRenderedFirstFrame() { firstFrameSeen = true; noPicTicks = 0; logEv("FIRST VIDEO FRAME RENDERED") }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { logEv("playWhenReady=$playWhenReady") }
        })
        player = p
    }

    /** Video: MediaCodec hardware first (FFmpeg only as fallback). Audio: FFmpeg software first (no passthrough). */
    private fun hybridFactory(): RenderersFactory {
        val hard = NextRenderersFactory(applicationContext).setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        val soft = NextRenderersFactory(applicationContext).setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        return RenderersFactory { handler, videoL, audioL, textOut, metaOut ->
            val h = hard.createRenderers(handler, videoL, audioL, textOut, metaOut)
            val sft = soft.createRenderers(handler, videoL, audioL, textOut, metaOut)
            val out = ArrayList<Renderer>()
            for (r in sft) if (r.trackType == C.TRACK_TYPE_AUDIO) out.add(r)
            for (r in h) if (r.trackType != C.TRACK_TYPE_AUDIO) out.add(r)
            out.toTypedArray()
        }
    }

    /** Called when video does not start or freezes: switch to the VLC engine (or offer it). */
    private fun onStuck(reason: String) {
        bufTicks = 0; frozenTicks = 0; lastRendered = -1; noPicTicks = 0
        logEv("STUCK: $reason")
        val u = currentUri ?: return
        val local = u.scheme == "content" || u.scheme == "file"
        if (sp.getBoolean("autovlc", true) && local && decMode() != 3 && sheet == null) {
            toast("$reason - continuing with the VLC engine")
            openVlc()
        } else offerVlc()
    }

    private fun showPlayError(error: PlaybackException) {
        val box = column()
        box.addView(note("THIS FILE COULD NOT BE PLAYED"))
        box.addView(TextView(this).apply {
            text = "${error.errorCodeName}\n${error.cause?.message ?: error.message ?: ""}"
            setTextIsSelectable(true); setTextColor(th.text); textSize = 12f; setPadding(0, dp(8), 0, dp(10))
        })
        val row = LinearLayout(this)
        row.addView(chip("Open with VLC engine") { closeSheet(false); openVlc() })
        row.addView(chip("SW decoder") { closeSheet(false); switchDecoder(2) }, lp(-2, -2).apply { setMargins(dp(8), 0, 0, 0) })
        row.addView(chip("Diagnose") { closeSheet(false); showDiagnose() }, lp(-2, -2).apply { setMargins(dp(8), 0, 0, 0) })
        box.addView(row)
        openSheet("Playback error", box)
    }

    private fun offerVlc() {
        if (sheet != null || currentUri == null) return
        val box = column()
        box.addView(note("VIDEO IS NOT STARTING"))
        box.addView(TextView(this).apply {
            text = "This file may need another decoder. Try the SW decoder, or open it with the VLC engine (plays almost every format, 4K and 10-bit)."
            setTextColor(th.text); textSize = 13f; setPadding(0, dp(8), 0, dp(10))
        })
        val row = LinearLayout(this)
        row.addView(chip("VLC engine") { closeSheet(false); openVlc() })
        row.addView(chip("SW decoder") { closeSheet(false); switchDecoder(2) }, lp(-2, -2).apply { setMargins(dp(8), 0, 0, 0) })
        row.addView(chip("Diagnose") { closeSheet(false); showDiagnose() }, lp(-2, -2).apply { setMargins(dp(8), 0, 0, 0) })
        box.addView(row)
        openSheet("Playback", box)
    }

    private fun openVlc() {
        val u = currentUri ?: run { toast("Play a video first"); return }
        if (vlc.active) return
        startVlcInline(u, player?.currentPosition ?: 0L)
    }

    private fun onEnded() {
        if (queue.isEmpty()) { setUiVisible(true); return }
        val next = when {
            shuffleOn && queue.size > 1 -> { var r = queueIdx; while (r == queueIdx) r = (0 until queue.size).random(); r }
            queueIdx + 1 in queue.indices -> if (sp.getBoolean("autonext", true) || repeatMode == 2) queueIdx + 1 else -1
            repeatMode == 2 -> 0
            else -> -1
        }
        if (next >= 0) { queueIdx = next; play(queue[next].uri, queue[next].title) } else setUiVisible(true)
    }

    private fun play(uri: Uri, title: String?) {
        val p = player ?: return
        savePos()
        currentUri = uri
        zoom = 1f; videoW = 0; videoH = 0; abA = -1L; abB = -1L
        firstFrameSeen = false; noPicTicks = 0
        val t = title ?: displayName(uri) ?: "Media"
        titleView.text = t
        updateSubLine()
        val resume = if (sp.getBoolean("resume", true)) prefs.getLong(uri.toString(), 0L) else 0L
        logEv("PLAY ${uri.lastPathSegment} mode=${decNames[decMode()]} resume=${fmt(resume)}")
        stopVlcInline()
        val token = ++playToken
        if (decMode() == 3) { startVlcInline(uri, resume); return }
        val key = uri.toString()
        val ext = t.substringAfterLast('.', "").lowercase()
        val notMkv = ext.isNotEmpty() && ext != "mkv" && ext != "webm" && ext != "mk3d"
        if (fixChecked.contains(key) || notMkv || !(uri.scheme == "content" || uri.scheme == "file")) {
            startExo(uri, resume)
        } else {
            showPlayer(true)
            fastPool.execute {
                val plan = try { analyzeFix(uri) } catch (_: Throwable) { null }
                runOnUiThread {
                    fixChecked.add(key)
                    if (plan != null) { fixPlans[key] = plan; logEv("MKV header repaired (tracks were at the end of the file)") }
                    if (token == playToken && currentUri == uri) startExo(uri, resume)
                }
            }
        }
    }

    private fun analyzeFix(uri: Uri): MkvFix.Plan? {
        contentResolver.openFileDescriptor(uri, "r")?.use { f ->
            return MkvFix.analyze(java.io.FileInputStream(f.fileDescriptor).channel)
        }
        return null
    }

    private fun startExo(uri: Uri, resume: Long) {
        val p = player ?: return
        setItem(p, uri, resume)
        p.prepare()
        p.playWhenReady = true
        showPlayer(true)
    }

    /** Hands ExoPlayer the file, through the repaired virtual header when this file needs it. */
    private fun setItem(p: ExoPlayer, uri: Uri, pos: Long, item: MediaItem = MediaItem.fromUri(uri)) {
        val plan = fixPlans[uri.toString()]
        if (plan != null) {
            val factory = DataSource.Factory { PatchedDataSource(applicationContext, plan, uri) }
            p.setMediaSource(DefaultMediaSourceFactory(factory).createMediaSource(item), pos)
        } else p.setMediaItem(item, pos)
    }

    private fun playRelative(d: Int) {
        if (shuffleOn && queue.size > 1 && d > 0) {
            var r = queueIdx; while (r == queueIdx) r = (0 until queue.size).random()
            queueIdx = r; play(queue[r].uri, queue[r].title); return
        }
        val i = queueIdx + d
        if (i in queue.indices) { queueIdx = i; play(queue[i].uri, queue[i].title) } else toast("No more items")
    }

    private fun showPlayer(on: Boolean) {
        playerLayer.visibility = if (on) View.VISIBLE else View.GONE
        libLayer.visibility = if (on) View.GONE else View.VISIBLE
        window.setBackgroundDrawable(if (on) ColorDrawable(Color.BLACK) else (themeBg ?: ColorDrawable(Color.BLACK)))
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
        applyBrightness(on)
    }

    private fun systemBrightness(): Float =
        try { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f } catch (_: Exception) { 0.5f }

    /** Brightness set by swiping only lives while a video is on screen; the library uses the phone's own setting. */
    private fun applyBrightness(inPlayer: Boolean) {
        val lp = window.attributes
        if (!inPlayer && lp.screenBrightness >= 0f) {
            playBright = lp.screenBrightness
            sp.edit().putFloat("playBright", playBright).apply()
        }
        lp.screenBrightness = if (inPlayer) playBright else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    private fun backToLibrary() {
        savePos(); player?.pause(); stopVlcInline(); locked = false; showPlayer(false)
        if (hasPerm()) loadLibrary()
    }

    private fun savePos() {
        val u = currentUri ?: return
        val vA = vlc.active
        val p = player
        if (!vA && p == null) return
        val pos = if (vA) vlc.time() else p!!.currentPosition
        val dur = if (vA) vlc.length() else p!!.duration
        if (u.scheme == "content" || u.scheme == "file") addRecent(u, titleView.text.toString(), if (dur > 0) dur else 0L)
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
        if (requestCode == 1) { queue = emptyList(); play(u, null) } else if (requestCode == 2) loadSubtitle(u) else if (requestCode == 3) savePhoto(u)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        when {
            sheet != null -> closeSheet(true)
            morePanelHost.visibility == View.VISIBLE -> morePanelHost.visibility = View.GONE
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

    /** Files without a seek index cannot be seeked by ExoPlayer (it would restart from 0:00). */
    private fun seekOk(): Boolean {
        val p = player ?: return false
        if (p.playbackState != Player.STATE_READY || p.isCurrentMediaItemSeekable) return true
        toast("This file has no seek index. Use More > VLC engine to seek.")
        return false
    }

    private fun seekBy(ms: Long) {
        if (vlc.active) { vlc.seekTo(vlc.time() + ms); osd(if (ms > 0) "+${ms / 1000}s" else "${ms / 1000}s"); return }
        val p = player ?: return
        if (!seekOk()) return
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
        if (vlc.active) { vlc.aspect(aspectMode); return }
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

    // ---------- Decoder (HW / HW+ / SW / VLC engine) ----------
    private val decNames = arrayOf("HW", "HW+", "SW", "VLC")
    private fun decMode() = sp.getInt("dec2", 1).coerceIn(0, 3)

    private fun updateSubLine() {
        subLine.text = if (videoW > 0) "${videoW}x${videoH}" else ""
        subLine.visibility = if (videoW > 0) View.VISIBLE else View.GONE
        decChip.text = decNames[decMode()]
    }

    private fun showDecoder() {
        listSheet("Video decoder", listOf(
            "HW   -   hardware only",
            "HW+   -   hardware video + software audio (default)",
            "SW   -   software (FFmpeg) first",
            "VLC   -   VLC engine (all formats, 4K, 10-bit)"
        )) { switchDecoder(it) }
    }

    private fun switchDecoder(m: Int) {
        if (m == decMode()) return
        sp.edit().putInt("dec2", m).apply()
        updateSubLine()
        if (m == 3) { vlc.warmUp(); if (playerLayer.visibility == View.VISIBLE) openVlc() else toast("VLC engine will be used for new videos"); return }
        val uri = currentUri
        val pos = if (vlc.active) vlc.time() else (player?.currentPosition ?: 0L)
        val inPlayer = playerLayer.visibility == View.VISIBLE
        stopVlcInline()
        player?.release(); player = null
        initPlayer()
        toast("Decoder: ${decNames[m]}")
        val p = player
        if (inPlayer && uri != null && p != null) {
            setItem(p, uri, pos); p.prepare(); p.playWhenReady = true
        }
    }

    private fun cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3
        player?.repeatMode = if (repeatMode == 1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        osd(arrayOf("Repeat off", "Repeat one", "Repeat all")[repeatMode])
    }

    private fun toggleShuffle() { shuffleOn = !shuffleOn; osd(if (shuffleOn) "Shuffle on" else "Shuffle off") }

    private fun toggleMute() { muted = !muted; player?.volume = if (muted) 0f else 1f; osd(if (muted) "Muted" else "Sound on") }

    private fun toggleAudioOnly() {
        val p = player ?: return
        audioOnly = !audioOnly
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly).build()
        osd(if (audioOnly) "Audio only" else "Video on")
    }

    private fun applySubSize() { subs.setFractionalTextSize(0.03f + sp.getInt("subsize", 40) / 100f * 0.08f) }

    private fun showSubSize() {
        val box = column()
        box.addView(note("SUBTITLE SIZE"))
        box.addView(slider(100, sp.getInt("subsize", 40)) { sp.edit().putInt("subsize", it).apply(); applySubSize() })
        openSheet("Subtitle size", box)
    }

    private fun takeShot() {
        if (videoW == 0) { toast("Nothing to capture yet"); return }
        if (useTexture) { tv.bitmap?.let { saveShot(it) }; return }
        if (Build.VERSION.SDK_INT >= 26) {
            val bmp = Bitmap.createBitmap(sv.width.coerceAtLeast(1), sv.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            PixelCopy.request(sv, bmp, PixelCopy.OnPixelCopyFinishedListener { res ->
                if (res == PixelCopy.SUCCESS) saveShot(bmp) else toast("Screenshot failed")
            }, handler)
        } else toast("Screenshot needs Android 8 or newer")
    }

    private fun saveShot(b: Bitmap) {
        pool.execute {
            var ok = false
            try {
                val name = "One3_${System.currentTimeMillis()}.jpg"
                if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/One3Infinite")
                    }
                    val u = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                    if (u != null) { contentResolver.openOutputStream(u)?.use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }; ok = true }
                } else {
                    val dir = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "One3Infinite"); dir.mkdirs()
                    FileOutputStream(File(dir, name)).use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }; ok = true
                }
            } catch (_: Exception) { }
            runOnUiThread { toast(if (ok) "Screenshot saved (Pictures/One3Infinite)" else "Screenshot failed") }
        }
    }

    // ---------- Tracks, subtitles, info ----------
    private fun showTracks(type: Int, title: String) {
        if (vlc.active) { showVlcTracks(type, title); return }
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
        val newItem = cur.buildUpon().setSubtitleConfigurations(listOf(cfg)).build()
        val cu = currentUri
        if (cu != null) setItem(p, cu, pos, newItem) else p.setMediaItem(newItem, pos)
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

    private fun stateName(s: Int) = when (s) { 1 -> "IDLE"; 2 -> "BUFFERING"; 3 -> "READY"; 4 -> "ENDED"; else -> "?" }

    private fun showInfo() {
        val p = player ?: return
        val v = p.videoFormat
        val a = p.audioFormat
        val sb = StringBuilder("DECODER MODE: ${decNames[decMode()]}\nSTATE: ${stateName(p.playbackState)}   playWhenReady=${p.playWhenReady}   pos=${fmt(p.currentPosition)}\n")
        p.playerError?.let { sb.append("ERROR: ${it.errorCodeName}  ${it.message}\n") }
        sb.append("\nVIDEO\n")
        if (v != null) sb.append("${v.sampleMimeType}   ${v.width} x ${v.height}   ${v.frameRate} fps\ncodec: ${v.codecs}\ncolor: ${v.colorInfo?.toString() ?: "SDR / unknown"}\n")
        else sb.append("none (audio only or not decoded)\n")
        sb.append("\nAUDIO\n")
        if (a != null) sb.append("${a.sampleMimeType}   ${a.channelCount} ch   ${a.sampleRate} Hz\n") else sb.append("none\n")
        sb.append("\nTRACKS (type 1 = audio, 2 = video, 3 = text)\n")
        for (g in p.currentTracks.groups) {
            val f = g.getTrackFormat(0)
            sb.append("type ${g.type}  ${f.sampleMimeType}  supported=${g.isSupported}  selected=${g.isSelected}\n")
        }
        val vm = v?.sampleMimeType ?: "video/hevc"
        sb.append("\nDEVICE DECODERS ($vm)\n${codecReport(vm)}")
        if (vm != "video/hevc") sb.append("\nDEVICE DECODERS (video/hevc)\n${codecReport("video/hevc")}")
        sb.append("\nprofile 1 = Main, 2 = Main10 (10-bit), 4096 = Main10 HDR10")
        val box = column()
        box.addView(TextView(this).apply { text = sb.toString(); setTextColor(th.text); textSize = 12f; setTextIsSelectable(true) })
        openSheet("Media info", box, true)
    }

    // ---------- Diagnose: finds out why a file does not play ----------
    private val appStart = System.currentTimeMillis()
    private val evLog = ArrayList<String>()

    private fun logEv(m: String) {
        synchronized(evLog) {
            evLog.add("%7.1fs  %s".format((System.currentTimeMillis() - appStart) / 1000f, m))
            if (evLog.size > 80) evLog.removeAt(0)
        }
    }

    private fun gv(f: MediaFormat, k: String): String {
        if (!f.containsKey(k)) return "-"
        return try { f.getInteger(k).toString() } catch (_: Throwable) {
            try { f.getFloat(k).toString() } catch (_: Throwable) { "?" }
        }
    }

    private fun playerSnapshot(): String {
        val p = player ?: return "ExoPlayer: not created\n"
        val sb = StringBuilder("EXOPLAYER NOW\n")
        sb.append("state=${stateName(p.playbackState)} playWhenReady=${p.playWhenReady} isPlaying=${p.isPlaying} pos=${fmt(p.currentPosition)} buffered=${fmt(p.bufferedPosition)}\n")
        p.playerError?.let { sb.append("error=${it.errorCodeName} ${it.message}\n") }
        val vf = p.videoFormat
        val af = p.audioFormat
        sb.append("video=${vf?.sampleMimeType} ${vf?.width}x${vf?.height} codecs=${vf?.codecs} color=${vf?.colorInfo}\n")
        sb.append("audio=${af?.sampleMimeType} ${af?.channelCount}ch ${af?.sampleRate}Hz\n")
        val c = p.videoDecoderCounters
        if (c != null) {
            c.ensureUpdated()
            sb.append("video decoder: inits=${c.decoderInitCount} rendered=${c.renderedOutputBufferCount} dropped=${c.droppedBufferCount} skipped=${c.skippedOutputBufferCount}\n")
        }
        for (g in p.currentTracks.groups) sb.append("track type ${g.type}  ${g.getTrackFormat(0).sampleMimeType}  supported=${g.isSupported}  selected=${g.isSelected}\n")
        sb.append("\nEVENTS (oldest first)\n")
        synchronized(evLog) { for (l in evLog) sb.append(l).append('\n') }
        return sb.toString()
    }

    private fun showDiagnose() {
        val u = currentUri
        if (u == null) { toast("Play the file that fails first, then run Diagnose"); return }
        val out = TextView(this).apply {
            text = "Running tests on this file...\n(up to about 20 seconds)"; setTextColor(th.text); textSize = 10.5f
            typeface = Typeface.MONOSPACE; setTextIsSelectable(true)
        }
        val box = column()
        box.addView(out)
        val row = LinearLayout(this)
        row.addView(chip("Copy") {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("report", out.text)); toast("Copied")
        })
        row.addView(chip("Share") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, out.text.toString()), "Send report"))
        }, lp(-2, -2).apply { setMargins(dp(8), 0, 0, 0) })
        box.addView(row, lp(-2, -2).apply { topMargin = dp(10) })
        openSheet("Diagnose", box, true)
        val snap = playerSnapshot()
        Thread {
            val r = try { buildDiagnosis(u, snap) } catch (e: Throwable) { "Diagnose failed: ${e.javaClass.simpleName} ${e.message}\n$snap" }
            runOnUiThread { out.text = r }
        }.start()
    }

    private fun buildDiagnosis(u: Uri, snap: String): String {
        val sb = StringBuilder()
        sb.append("ONE3 INFINITE ${BuildConfig.VERSION_NAME}\n")
        sb.append("Phone: ${Build.MANUFACTURER} ${Build.MODEL}   Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
        sb.append("Chip: ${Build.HARDWARE}${if (Build.VERSION.SDK_INT >= 31) "  " + Build.SOC_MODEL else ""}\n")
        sb.append("Decoder mode: ${decNames[decMode()]}\n")
        val size = try { contentResolver.openFileDescriptor(u, "r")?.use { it.statSize / (1024 * 1024) } } catch (_: Throwable) { null }
        sb.append("File: ${u.lastPathSegment}   size=${size ?: "?"} MB\n\n")

        sb.append(readTest(u)).append('\n')
        sb.append(hevcCaps()).append('\n')
        var vIdx = -1
        var aIdx = -1
        val ex = MediaExtractor()
        try {
            val tEx = SystemClock.elapsedRealtime()
            ex.setDataSource(this, u, null)
            sb.append("MediaExtractor opened in ${SystemClock.elapsedRealtime() - tEx} ms\n")
            sb.append("CONTAINER TRACKS: ${ex.trackCount}\n")
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: "?"
                sb.append("#$i  $mime")
                if (mime.startsWith("video/")) {
                    sb.append("   ${gv(f, MediaFormat.KEY_WIDTH)}x${gv(f, MediaFormat.KEY_HEIGHT)}  fps=${gv(f, MediaFormat.KEY_FRAME_RATE)}  bitrate=${gv(f, MediaFormat.KEY_BIT_RATE)}")
                    sb.append("\n    profile=${gv(f, MediaFormat.KEY_PROFILE)} level=${gv(f, MediaFormat.KEY_LEVEL)} transfer=${gv(f, MediaFormat.KEY_COLOR_TRANSFER)} (3=SDR, 6=HDR10, 7=HLG) standard=${gv(f, MediaFormat.KEY_COLOR_STANDARD)}")
                    if (vIdx < 0) vIdx = i
                } else if (mime.startsWith("audio/")) {
                    sb.append("   ${gv(f, MediaFormat.KEY_CHANNEL_COUNT)}ch  ${gv(f, MediaFormat.KEY_SAMPLE_RATE)}Hz  lang=${if (f.containsKey(MediaFormat.KEY_LANGUAGE)) f.getString(MediaFormat.KEY_LANGUAGE) else "-"}")
                    if (aIdx < 0) aIdx = i
                }
                sb.append('\n')
            }
        } catch (e: Throwable) {
            sb.append("MediaExtractor FAILED: ${e.javaClass.simpleName} ${e.message}\n")
        } finally { ex.release() }

        for ((kind, idx) in listOf("VIDEO" to vIdx, "AUDIO" to aIdx)) {
            if (idx < 0) continue
            sb.append("\n$kind DECODERS\n")
            val cands = ArrayList<String>()
            val ex2 = MediaExtractor()
            try {
                ex2.setDataSource(this, u, null)
                val f = ex2.getTrackFormat(idx)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: "?"
                f.setString(MediaFormat.KEY_FRAME_RATE, null)
                val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                sb.append("platform would pick: ${list.findDecoderForFormat(f) ?: "NONE (no decoder accepts this exact format)"}\n")
                for (ci in list.codecInfos) {
                    if (ci.isEncoder || !ci.supportedTypes.any { it.equals(mime, true) }) continue
                    val ok = try { ci.getCapabilitiesForType(mime).isFormatSupported(f) } catch (_: Throwable) { false }
                    val hw = if (Build.VERSION.SDK_INT >= 29) (if (ci.isHardwareAccelerated) "HW" else "SW") else "?"
                    sb.append("  ${ci.name}  $hw  accepts this file: $ok\n")
                    if (ok) cands.add(ci.name)
                }
            } catch (e: Throwable) {
                sb.append("decoder query failed: ${e.javaClass.simpleName} ${e.message}\n")
            } finally { ex2.release() }
            if (cands.isEmpty()) sb.append("-> no Android decoder for this track (the app needs its FFmpeg software decoder)\n")
            for (name in cands.take(3)) sb.append(decodeTest(u, idx, name, if (kind == "VIDEO") 150 else 150, 5000L))
        }
        sb.append("\n").append(snap)
        return sb.toString()
    }

    /** Checks how fast the file can be read and which container it really is (first 8 bytes). */
    private fun readTest(u: Uri): String {
        val sb = StringBuilder("FILE READ TEST\n")
        try {
            contentResolver.openFileDescriptor(u, "r")?.use { pfd ->
                val ch = java.io.FileInputStream(pfd.fileDescriptor).channel
                val size = ch.size()
                val buf = java.nio.ByteBuffer.allocate(1024 * 1024)
                val t0 = SystemClock.elapsedRealtime()
                val n = ch.read(buf, 0L)
                val ms = SystemClock.elapsedRealtime() - t0
                val a = buf.array()
                val hex = (0 until minOf(8, maxOf(n, 0))).joinToString(" ") { "%02X".format(a[it]) }
                val kind = when {
                    n >= 4 && a[0] == 0x1A.toByte() && a[1] == 0x45.toByte() && a[2] == 0xDF.toByte() && a[3] == 0xA3.toByte() -> "MKV/WebM"
                    n >= 8 && a[4] == 'f'.code.toByte() && a[5] == 't'.code.toByte() && a[6] == 'y'.code.toByte() && a[7] == 'p'.code.toByte() -> "MP4/MOV"
                    else -> "unknown"
                }
                sb.append("size=${size / 1024 / 1024} MB  header=$hex  container=$kind\n")
                sb.append("read first 1 MB: ${ms} ms (got $n bytes)\n")
                buf.clear()
                val t1 = SystemClock.elapsedRealtime()
                val n2 = ch.read(buf, maxOf(0L, size - 1024 * 1024))
                sb.append("read last 1 MB: ${SystemClock.elapsedRealtime() - t1} ms (got $n2 bytes)\n")
                if (kind == "MKV/WebM") {
                    try { sb.append(MkvScan.scan(ch)) } catch (e: Throwable) { sb.append("MKV scan failed: ${e.javaClass.simpleName} ${e.message}\n") }
                }
            } ?: sb.append("could not open file\n")
        } catch (e: Throwable) {
            sb.append("read test FAILED: ${e.javaClass.simpleName} ${e.message}\n")
        }
        return sb.toString()
    }

    /** Lists every HEVC decoder on the phone with its profiles (2 = Main10, 4096 = Main10 HDR10, 8192 = HDR10+). */
    private fun hevcCaps(): String {
        val sb = StringBuilder("HEVC DECODERS ON THIS PHONE\n")
        try {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (ci in list.codecInfos) {
                if (ci.isEncoder || !ci.supportedTypes.any { it.equals("video/hevc", true) }) continue
                val caps = ci.getCapabilitiesForType("video/hevc")
                val prof = caps.profileLevels.map { it.profile }.distinct().joinToString(",")
                val vc = caps.videoCapabilities
                val hw = if (Build.VERSION.SDK_INT >= 29) (if (ci.isHardwareAccelerated) "HW" else "SW") else "?"
                sb.append("  ${ci.name}  $hw  profiles=$prof  max=${vc.supportedWidths.upper}x${vc.supportedHeights.upper}\n")
            }
        } catch (e: Throwable) {
            sb.append("  query failed: ${e.javaClass.simpleName} ${e.message}\n")
        }
        return sb.toString()
    }

    /** Feeds real samples of the file to one decoder (no screen) and counts the frames it produces. */
    private fun decodeTest(u: Uri, idx: Int, name: String, maxFrames: Int, maxMs: Long): String {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        val t0 = SystemClock.elapsedRealtime()
        try {
            ex.setDataSource(this, u, null)
            ex.selectTrack(idx)
            val f = ex.getTrackFormat(idx)
            val c = MediaCodec.createByCodecName(name)
            codec = c
            c.configure(f, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var frames = 0
            var inEos = false
            var first = -1L
            while (SystemClock.elapsedRealtime() - t0 < maxMs && frames < maxFrames) {
                if (!inEos) {
                    val ii = c.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val buf = c.getInputBuffer(ii)
                        val n = if (buf != null) ex.readSampleData(buf, 0) else -1
                        if (n < 0) { c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inEos = true }
                        else { c.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 5000)
                if (oi >= 0) {
                    if (info.size > 0) { frames++; if (first < 0) first = SystemClock.elapsedRealtime() - t0 }
                    c.releaseOutputBuffer(oi, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            val ms = SystemClock.elapsedRealtime() - t0
            val fps = if (ms > 0) frames * 1000f / ms else 0f
            return "  TEST $name: ${if (frames > 0) "OK" else "NO FRAMES"}  frames=$frames in ${ms}ms (${"%.1f".format(fps)} fps)  first frame after ${first}ms\n"
        } catch (e: Throwable) {
            return "  TEST $name: FAILED  ${e.javaClass.simpleName}: ${e.message}\n"
        } finally {
            try { codec?.stop() } catch (_: Throwable) { }
            try { codec?.release() } catch (_: Throwable) { }
            ex.release()
        }
    }

    private fun displayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment
    } catch (_: Exception) { uri.lastPathSegment }

    private fun showSpeed() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        listSheet("Playback speed", speeds.map { "${it}x" }) { speed = speeds[it]; if (vlc.active) vlc.setRate(speed) else player?.setPlaybackSpeed(speed) }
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
        if (session == 0 || (session == effectSession && eq != null)) return
        releaseEffects()
        effectSession = session
        try {
            val e = Equalizer(0, session)
            e.enabled = true
            val saved = (sp.getString("fx_eq", "") ?: "").split(",").mapNotNull { it.toShortOrNull() }
            if (saved.size == e.numberOfBands.toInt()) {
                for (i in saved.indices) { try { e.setBandLevel(i.toShort(), saved[i]) } catch (_: Exception) { } }
            }
            eq = e
        } catch (_: Exception) { }
        reverbIdx = sp.getInt("fx_rev", 0)
        bassStrength = sp.getInt("fx_bass", 0)
        virtStrength = sp.getInt("fx_virt", 0)
        try { reverb = PresetReverb(0, session).apply { enabled = true; preset = reverbIdx.toShort() } } catch (_: Exception) { }
        try { bass = BassBoost(0, session).apply { enabled = true; if (strengthSupported) setStrength(bassStrength.toShort()) } } catch (_: Exception) { }
        try { virt = Virtualizer(0, session).apply { enabled = true; if (strengthSupported) setStrength(virtStrength.toShort()) } } catch (_: Exception) { }
        applyBoost(sp.getInt("fx_boost", 0))
    }

    private fun applyBoost(mB: Int) {
        try {
            if (mB <= 0 && boostFx == null) return
            if (boostFx == null && effectSession != 0) boostFx = LoudnessEnhancer(effectSession)
            boostFx?.setTargetGain(mB)
            boostFx?.enabled = mB > 0
        } catch (_: Exception) { }
    }

    private fun releaseEffects() {
        try { eq?.release(); reverb?.release(); bass?.release(); virt?.release(); boostFx?.release() } catch (_: Exception) { }
        eq = null; reverb = null; bass = null; virt = null; boostFx = null
        effectSession = 0
    }

    private fun saveEq() {
        val e = eq ?: return
        val n = e.numberOfBands.toInt()
        sp.edit().putString("fx_eq", (0 until n).joinToString(",") { e.getBandLevel(it.toShort()).toString() }).apply()
    }

    private fun switchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit): View {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(8), dp(4), dp(8)) }
        r.addView(TextView(this).apply { text = title; textSize = 15f; setTextColor(th.text) }, lp(0, -2, 1f))
        r.addView(Switch(this).apply {
            isChecked = on
            thumbTintList = ColorStateList.valueOf(th.gold); trackTintList = ColorStateList.valueOf(A(th.gold, 0.4f))
            setOnCheckedChangeListener { _, v -> onChange(v) }
        })
        return r
    }

    private fun pushVlcEq() {
        if (!sp.getBoolean("vlc_on", false)) { vlc.setEq(0f, null); return }
        val amps = (sp.getString("vlc_eq", "") ?: "").split(",").mapNotNull { it.toFloatOrNull() }.toFloatArray()
        vlc.setEq(sp.getFloat("vlc_pre", 0f), if (amps.isEmpty()) null else amps)
    }

    private fun bandName(f: Float): String = if (f >= 1000f) "%.1f kHz".format(f / 1000f) else "%.0f Hz".format(f)

    /** Equalizer for the VLC engine (VLC has its own, the Android effects cannot reach it). */
    private fun showVlcAudio() {
        val box = column()
        val n = vlc.bandCount()
        box.addView(switchRow("Equalizer", sp.getBoolean("vlc_on", false)) { v -> sp.edit().putBoolean("vlc_on", v).apply(); pushVlcEq() })
        if (n > 0) {
            val saved = (sp.getString("vlc_eq", "") ?: "").split(",").mapNotNull { it.toFloatOrNull() }
            val amps = FloatArray(n) { saved.getOrNull(it) ?: 0f }
            val np = vlc.presetCount()
            if (np > 0) {
                box.addView(note("PRESETS"))
                val hs2 = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
                val pr = LinearLayout(this)
                for (i in 0 until np) pr.addView(chip(vlc.presetName(i)) {
                    vlc.presetAmps(i)?.let { r ->
                        sp.edit().putBoolean("vlc_on", true).putFloat("vlc_pre", r.first).putString("vlc_eq", r.second.joinToString(",")).apply()
                        pushVlcEq()
                    }
                    closeSheet(false); showVlcAudio()
                }, lp(-2, -2).apply { setMargins(0, dp(6), dp(8), 0) })
                hs2.addView(pr)
                box.addView(hs2)
            }
            box.addView(note("PRE-AMP  (dB)"))
            box.addView(slider(40, Math.round(sp.getFloat("vlc_pre", 0f) + 20f).coerceIn(0, 40)) {
                sp.edit().putFloat("vlc_pre", it - 20f).putBoolean("vlc_on", true).apply(); pushVlcEq()
            })
            box.addView(note("EQUALIZER  (dB)"))
            for (b in 0 until n) {
                box.addView(note(bandName(vlc.bandFreq(b))))
                box.addView(slider(40, Math.round(amps[b] + 20f).coerceIn(0, 40)) {
                    amps[b] = it - 20f
                    sp.edit().putString("vlc_eq", amps.joinToString(",")).putBoolean("vlc_on", true).apply(); pushVlcEq()
                })
            }
        } else box.addView(note("The equalizer is not available in this VLC build."))
        box.addView(note("VOLUME BOOST  (100% = normal, up to 200%)"))
        box.addView(slider(100, (sp.getInt("vlc_vol", 100) - 100).coerceIn(0, 100)) {
            sp.edit().putInt("vlc_vol", 100 + it).apply(); vlc.setVolumePct(100 + it)
        })
        box.addView(chip("Reset all") {
            sp.edit().remove("vlc_eq").remove("vlc_pre").putBoolean("vlc_on", false).putInt("vlc_vol", 100).apply()
            vlc.setVolumePct(100); pushVlcEq(); closeSheet(false); showVlcAudio()
        }, lp(-2, -2).apply { topMargin = dp(14) })
        openSheet("Audio lab  (VLC)", box, true)
    }

    private fun showAudio() {
        if (vlc.active) { showVlcAudio(); return }
        val p = player
        val session = p?.audioSessionId ?: 0
        val box = column()
        if (session == 0) {
            box.addView(note("Start playing a video first, then open Audio lab. Your settings are saved and applied automatically."))
            openSheet("Audio lab", box, true)
            return
        }
        val fxOn = sp.getBoolean("fx_on", true)
        sp.edit().putBoolean("fx_on", fxOn).apply()
        if (fxOn) setupEffects(session)
        box.addView(switchRow("Audio effects", fxOn) { v ->
            sp.edit().putBoolean("fx_on", v).apply()
            if (v) setupEffects(session) else releaseEffects()
            closeSheet(false); showAudio()
        })
        val e = eq
        if (!fxOn) {
            box.addView(note("Effects are off."))
        } else if (e == null) {
            box.addView(note("Audio effects are not available on this device."))
        } else {
            val np = e.numberOfPresets.toInt()
            if (np > 0) {
                box.addView(note("PRESETS"))
                val hs2 = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
                val pr = LinearLayout(this)
                for (i in 0 until np) pr.addView(chip(e.getPresetName(i.toShort())) { e.usePreset(i.toShort()); saveEq(); closeSheet(false); showAudio() },
                    lp(-2, -2).apply { setMargins(0, dp(6), dp(8), 0) })
                hs2.addView(pr)
                box.addView(hs2)
            }
            box.addView(note("EQUALIZER"))
            val lo = e.bandLevelRange[0].toInt()
            val hi = e.bandLevelRange[1].toInt()
            for (b in 0 until e.numberOfBands) {
                val band = b.toShort()
                box.addView(note(bandName(e.getCenterFreq(band) / 1000f)))
                box.addView(slider(hi - lo, e.getBandLevel(band).toInt() - lo) {
                    try { e.setBandLevel(band, (it + lo).toShort()) } catch (_: Exception) { }
                    saveEq()
                })
            }
            box.addView(note("REVERB"))
            val names = arrayOf("None", "Small room", "Medium room", "Large room", "Medium hall", "Large hall", "Plate")
            val sp2 = Spinner(this)
            sp2.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
            sp2.setSelection(reverbIdx.coerceIn(0, names.size - 1))
            sp2.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    (v as? TextView)?.setTextColor(th.text)
                    reverbIdx = pos
                    sp.edit().putInt("fx_rev", pos).apply()
                    try { reverb?.preset = pos.toShort() } catch (_: Exception) { }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) { }
            }
            box.addView(sp2)
            box.addView(note("BASS BOOST"))
            if (bass?.strengthSupported == true) {
                box.addView(slider(1000, bassStrength) {
                    bassStrength = it; sp.edit().putInt("fx_bass", it).apply()
                    try { bass?.setStrength(it.toShort()) } catch (_: Exception) { }
                })
            } else box.addView(note("Not supported on this phone."))
            box.addView(note("SURROUND WIDENING"))
            if (virt?.strengthSupported == true) {
                box.addView(slider(1000, virtStrength) {
                    virtStrength = it; sp.edit().putInt("fx_virt", it).apply()
                    try { virt?.setStrength(it.toShort()) } catch (_: Exception) { }
                })
            } else box.addView(note("Not supported on this phone."))
            box.addView(note("VOLUME BOOST"))
            box.addView(slider(1500, sp.getInt("fx_boost", 0)) { sp.edit().putInt("fx_boost", it).apply(); applyBoost(it) })
            box.addView(chip("Reset all") {
                sp.edit().remove("fx_eq").remove("fx_rev").remove("fx_bass").remove("fx_virt").remove("fx_boost").apply()
                releaseEffects(); setupEffects(session); closeSheet(false); showAudio()
            }, lp(-2, -2).apply { topMargin = dp(14) })
        }
        openSheet("Audio lab", box, true)
    }

    private fun showDim() {
        val box = column()
        box.addView(note("DIM THE SCREEN  (0 = off)"))
        box.addView(slider(75, (dimView.alpha * 100).toInt()) { dimView.alpha = it / 100f })
        box.addView(note("Handy at night. Works with every engine."))
        openSheet("Screen dim", box)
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
        card.addView(TextView(this).apply { text = title; textSize = 20f; setTextColor(th.gold); typeface = tfTitle() })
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

    private fun tfTitle(): Typeface = if (th.t.luxe) Typeface.create(Typeface.SERIF, Typeface.BOLD) else Typeface.DEFAULT_BOLD
    private fun tfBody(): Typeface = if (th.t.luxe) Typeface.SERIF else Typeface.DEFAULT

    /** Sahil Studio glass: gradient tint fill + gradient rim for the active theme. */
    private fun glass(r: Int, strong: Boolean = false): Drawable =
        ThGlass(dp(r).toFloat(), th.fill(strong), th.rimColors(strong), (if (th.t.studio) 1.5f else 1f) * resources.displayMetrics.density, if (th.t.flat) 0f else 1f)

    /** Highlighted (now playing) glass with an accent border. */
    private fun glassHi(r: Int): Drawable =
        ThGlass(dp(r).toFloat(), th.fill(true), intArrayOf(th.gold, th.gold), 2f * resources.displayMetrics.density, if (th.t.flat) 0f else 1f)

    private fun styleChip(t: TextView, selected: Boolean) {
        if (selected) {
            t.background = GradientDrawable().apply { cornerRadius = dp(50).toFloat(); setColor(th.gold) }
            t.setTextColor(th.onGold); t.typeface = Typeface.DEFAULT_BOLD
        } else {
            t.background = glass(20)
            t.setTextColor(A(th.text, 0.8f)); t.typeface = Typeface.DEFAULT
        }
    }

    private fun chip(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 13f; gravity = Gravity.CENTER; maxLines = 1
        setPadding(dp(16), dp(9), dp(16), dp(9)); setOnClickListener { safe { onClick() } }
        styleChip(this, false)
    }

    private fun sliderEnd(maxV: Int, cur: Int, onEnd: (Int) -> Unit) = SeekBar(this).apply {
        max = maxV; progress = cur; tintBar(this)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { }
            override fun onStartTrackingTouch(s: SeekBar?) { }
            override fun onStopTrackingTouch(s: SeekBar?) { onEnd(s?.progress ?: 0) }
        })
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
        if (!isInPictureInPictureMode && !sp.getBoolean("bgplay", false)) { player?.pause(); vlc.pause() }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releaseEffects()
        player?.release(); player = null
        vlc.release()
        pool.shutdown()
        thumbPool.shutdown()
        fastPool.shutdown()
        super.onDestroy()
    }
}
