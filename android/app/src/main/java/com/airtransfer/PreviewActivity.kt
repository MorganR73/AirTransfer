package com.airtransfer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.media.*
import android.net.Uri
import android.os.*
import android.view.*
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

/** Pratinjau berkas yang baru diterima. Hanya dibuka oleh service. */
class PreviewActivity : Activity() {
    class Item(val name: String, val uri: String, val mime: String, val time: Long)

    companion object {
        private var items: List<Item> = emptyList()
        fun open(context: Context, list: List<Item>) {
            if (list.isEmpty()) return
            items = list
            context.startActivity(Intent(context, PreviewActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
    }

    private var index = 0
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var body: FrameLayout
    private lateinit var counter: TextView
    private val swipe by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
                if (Math.abs(vx) <= Math.abs(vy)) return false
                val next = index + if (vx < 0) 1 else -1
                if (next in items.indices) { index = next; render() }
                return true
            }
        })
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun text(t: String, size: Float = 16f) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Color.WHITE); gravity = Gravity.CENTER
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (items.isEmpty()) return finish()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            fitsSystemWindows = true
        }
        val bar = LinearLayout(this)
        val back = text("←", 26f).apply { setOnClickListener { goHome() } }
        counter = text("")
        val info = text("ⓘ", 26f).apply { setOnClickListener { showInfo() } }
        bar.addView(back, dp(56), dp(56))
        bar.addView(counter, LinearLayout.LayoutParams(0, dp(56), 1f))
        bar.addView(info, dp(56), dp(56))
        body = FrameLayout(this)
        root.addView(bar)
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        index = 0
        render()
    }

    private fun goHome() {
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = goHome()

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
    }

    override fun onStop() {
        super.onStop()
        player?.let { if (it.isPlaying) it.pause() }
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun render() {
        release()
        body.removeAllViews()
        val item = items[index]
        val uri = Uri.parse(item.uri)
        counter.text = if (items.size > 1) "${index + 1} / ${items.size}" else ""
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setOnTouchListener { _, e -> swipe.onTouchEvent(e) }
        }
        body.addView(column, -1, -1)
        val fill = LinearLayout.LayoutParams(-1, 0, 1f)
        try {
            when {
                item.mime.startsWith("image/") -> column.addView(ImageView(this).apply { loadImage(this, uri) }, fill)
                item.mime.startsWith("video/") -> {
                    val surface = SurfaceView(this)
                    val frame = FrameLayout(this)
                    frame.addView(surface, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
                    column.addView(frame, fill)
                    addPlayer(column, uri, surface, frame)
                }
                item.mime.startsWith("audio/") -> {
                    column.addView(text("♪", 72f))
                    column.addView(text(item.name))
                    addPlayer(column, uri, null, null)
                }
                else -> {
                    column.addView(text("📄", 80f))
                    column.addView(text(item.name))
                }
            }
        } catch (e: Exception) {
            column.addView(text("Tidak bisa menampilkan ${item.name}"))
        }
    }

    private fun loadImage(view: ImageView, uri: Uri) {
        if (Build.VERSION.SDK_INT >= 28) {
            view.setImageDrawable(ImageDecoder.decodeDrawable(ImageDecoder.createSource(contentResolver, uri)) { d, i, _ ->
                var n = 1
                while (maxOf(i.size.width, i.size.height) / n > 2048) n *= 2
                d.setTargetSampleSize(n)
            })
        } else {
            val o = BitmapFactory.Options().apply { inSampleSize = 2 }
            view.setImageBitmap(contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) })
        }
    }

    private fun clock(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    /** Kontrol sederhana: play, slider durasi, volume. */
    private fun addPlayer(column: LinearLayout, uri: Uri, surface: SurfaceView?, frame: FrameLayout?) {
        val p = MediaPlayer()
        player = p
        p.setDataSource(this, uri)
        val play = Button(this).apply { text = "▶" }
        val time = text("0:00", 13f)
        val seek = SeekBar(this)
        val volume = SeekBar(this).apply { max = 100; progress = 100 }
        var ready = false
        column.addView(seek, -1, -2)
        column.addView(time)
        column.addView(play, -2, -2)
        column.addView(text("Volume", 13f))
        column.addView(volume, -1, -2)
        fun listen(bar: SeekBar, f: (Int) -> Unit) = bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) { if (user) f(v) }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        listen(seek) { if (ready) p.seekTo(it) }
        listen(volume) { p.setVolume(it / 100f, it / 100f) }
        play.setOnClickListener { if (ready) { if (p.isPlaying) p.pause() else p.start() } }
        surface?.holder?.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) { if (player === p) p.setDisplay(h) }
            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) {}
            override fun surfaceDestroyed(h: SurfaceHolder) { if (player === p) p.setDisplay(null) }
        })
        p.setOnVideoSizeChangedListener { _, w, h ->
            if (surface == null || frame == null || w == 0 || h == 0) return@setOnVideoSizeChangedListener
            val k = minOf(frame.width.toFloat() / w, frame.height.toFloat() / h)
            surface.layoutParams = FrameLayout.LayoutParams((w * k).toInt(), (h * k).toInt(), Gravity.CENTER)
        }
        p.setOnPreparedListener {
            ready = true
            seek.max = p.duration
            if (surface != null) p.seekTo(1)
            val tick = object : Runnable {
                override fun run() {
                    seek.progress = p.currentPosition
                    time.text = "${clock(p.currentPosition)} / ${clock(p.duration)}"
                    play.text = if (p.isPlaying) "❚❚" else "▶"
                    handler.postDelayed(this, 250)
                }
            }
            tick.run()
        }
        p.prepareAsync()
    }

    private fun showInfo() {
        val item = items[index]
        val uri = Uri.parse(item.uri)
        val lines = mutableListOf(
            "Waktu diterima: " + SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale("id")).format(Date(item.time)),
            "Nama file: ${item.name}",
            "Path: ${path(uri)}"
        )
        try {
            if (item.mime.startsWith("image/")) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                lines.add("Ukuran piksel: ${o.outWidth} × ${o.outHeight}")
            }
            if (item.mime.startsWith("video/") || item.mime.startsWith("audio/")) {
                val r = MediaMetadataRetriever()
                r.setDataSource(this, uri)
                if (item.mime.startsWith("video/")) {
                    lines.add("Ukuran piksel: ${r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)} × " +
                        "${r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)}")
                }
                val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
                lines.add("Durasi: ${clock(ms)}")
                r.release()
            }
            if (item.mime.startsWith("audio/")) {
                val x = MediaExtractor()
                x.setDataSource(this, uri, null)
                val f = x.getTrackFormat(0)
                if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) lines.add("Sample rate: ${f.getInteger(MediaFormat.KEY_SAMPLE_RATE)} Hz")
                x.release()
            }
            contentResolver.openFileDescriptor(uri, "r")?.use {
                lines.add("Ukuran file: %.2f MB".format(it.statSize / 1048576.0))
            }
        } catch (e: Exception) {
            lines.add("Sebagian metadata tidak terbaca")
        }
        AlertDialog.Builder(this).setTitle("Informasi").setMessage(lines.joinToString("\n\n"))
            .setPositiveButton("Tutup", null).show()
    }

    private fun path(uri: Uri): String {
        if (uri.scheme == "file") return uri.path.orEmpty()
        try {
            contentResolver.query(uri, arrayOf("relative_path", "_display_name"), null, null, null)?.use {
                if (it.moveToFirst() && it.getString(0) != null) return it.getString(0) + it.getString(1)
            }
        } catch (e: Exception) {
            // folder pilihan pengguna (SAF) tidak punya relative_path
        }
        return uri.lastPathSegment.orEmpty()
    }
}
