package com.one3infinite.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerControlView

class MainActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var root: FrameLayout
    private lateinit var tv: TextureView
    private lateinit var controls: PlayerControlView
    private lateinit var topBar: LinearLayout
    private lateinit var hint: TextView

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        tv = TextureView(this)
        root.addView(tv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))

        hint = TextView(this).apply {
            text = "One3 Infinite\nTap Open to choose a video or audio file"
            setTextColor(Color.LTGRAY); gravity = Gravity.CENTER; textSize = 16f
        }
        root.addView(hint, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))

        controls = PlayerControlView(this)
        root.addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        topBar = LinearLayout(this).apply { setBackgroundColor(0x99000000.toInt()) }
        topBar.addView(label("Open") { openPicker() })
        topBar.addView(label("Audio") { showAudio() })
        topBar.addView(label("Picture") { showPicture() })
        topBar.addView(label("Speed") { showSpeed() })
        topBar.addView(label("About") { showAbout() })
        root.addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        controls.addVisibilityListener { v -> topBar.visibility = v }
        root.setOnClickListener { if (controls.isVisible) controls.hide() else controls.show() }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitVideo() }
        setContentView(root)

        val p = ExoPlayer.Builder(this).build()
        p.setVideoTextureView(tv)
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoW = videoSize.width; videoH = videoSize.height
                if (videoW > 0) hint.visibility = View.GONE
                fitVideo()
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { setupEffects(audioSessionId) }
        })
        controls.player = p
        controls.show()
        player = p
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); handleIntent(intent) }

    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) i.data?.let { play(it) }
    }

    private fun play(uri: Uri) {
        val p = player ?: return
        hint.text = "Playing: ${uri.lastPathSegment ?: "media"}"
        p.setMediaItem(MediaItem.fromUri(uri))
        p.prepare()
        p.playWhenReady = true
        if (p.audioSessionId != 0) setupEffects(p.audioSessionId)
    }

    private fun openPicker() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/*", "audio/*"))
        }
        startActivityForResult(i, 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK) data?.data?.let { play(it) }
    }

    private fun fitVideo() {
        val cw = root.width; val ch = root.height
        if (videoW == 0 || videoH == 0 || cw == 0 || ch == 0) return
        val s = minOf(cw.toFloat() / videoW, ch.toFloat() / videoH)
        val nw = (videoW * s).toInt(); val nh = (videoH * s).toInt()
        val lp = tv.layoutParams
        if (lp.width == nw && lp.height == nh) return
        tv.layoutParams = FrameLayout.LayoutParams(nw, nh, Gravity.CENTER)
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
        } catch (e: Exception) { /* device may not support some effects */ }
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
                    try { reverb?.preset = pos.toShort() } catch (_: Exception) {}
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
            box.addView(sp)
            box.addView(note("Bass boost"))
            box.addView(slider(1000, bassStrength) { bassStrength = it; try { bass?.setStrength(it.toShort()) } catch (_: Exception) {} })
            box.addView(note("Surround widening (virtualizer)"))
            box.addView(slider(1000, virtStrength) { virtStrength = it; try { virt?.setStrength(it.toShort()) } catch (_: Exception) {} })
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

    private fun showSpeed() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Playback speed")
            .setItems(speeds.map { "${it}x" }.toTypedArray()) { _, i -> player?.setPlaybackSpeed(speeds[i]) }
            .show()
    }

    private fun showAbout() {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("One3 Infinite - Video Player")
            .setMessage("Version ${BuildConfig.VERSION_NAME}\nDeveloper: One3 Infinite Studio")
            .setPositiveButton("OK", null).show()
    }

    // ---------- UI helpers ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = 14f
        setPadding(dp(14), dp(10), dp(14), dp(10))
        setOnClickListener { onClick() }
    }

    private fun note(t: String) = TextView(this).apply {
        text = t; setTextColor(Color.LTGRAY); textSize = 12f; setPadding(0, dp(10), 0, 0)
    }

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8))
    }

    private fun slider(maxV: Int, cur: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
        max = maxV; progress = cur
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }

    private fun panel(title: String, content: View): AlertDialog =
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setView(ScrollView(this).apply { addView(content, ViewGroup.LayoutParams(-1, -2)) })
            .setPositiveButton("Done", null)
            .show()

    override fun onStop() { super.onStop(); player?.pause() }

    override fun onDestroy() {
        releaseEffects()
        player?.release(); player = null
        super.onDestroy()
    }
}
