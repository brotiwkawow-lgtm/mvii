package com.mvii.app

import android.content.Context
import android.graphics.*
import android.media.MediaPlayer
import android.net.Uri
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import kotlin.math.sin

class DiscView(c: Context) : View(c) {
    var bmp: Bitmap? = null
        set(v) { field = v; shader = null; invalidate() }
    var accent = Color.MAGENTA
    private var shader: BitmapShader? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val s = width.toFloat(); val r = s / 2f
        val b = bmp
        p.style = Paint.Style.FILL
        if (b != null) {
            if (shader == null) {
                val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val k = maxOf(s / b.width, s / b.height)
                val m = Matrix()
                m.postScale(k, k)
                m.postTranslate((s - b.width * k) / 2f, (s - b.height * k) / 2f)
                sh.setLocalMatrix(m)
                shader = sh
            }
            p.shader = shader; cv.drawCircle(r, r, r, p); p.shader = null
        } else { p.color = 0xFF222222.toInt(); cv.drawCircle(r, r, r, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.04f; p.color = accent
        cv.drawCircle(r, r, r - s * 0.02f, p)
        p.style = Paint.Style.FILL; p.color = Color.BLACK; cv.drawCircle(r, r, s * 0.09f, p)
        p.color = accent; cv.drawCircle(r, r, s * 0.04f, p)
    }
}

class WaveView(c: Context) : View(c) {
    var color = Color.MAGENTA
    private var playing = false
    private var amp = 0.1f
    private var ph = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setPlaying(b: Boolean) {
        val was = playing; playing = b
        if (b && !was) postInvalidateOnAnimation()
    }

    override fun onDraw(cv: Canvas) {
        val n = 28; val w = width.toFloat() / n; p.color = color
        for (i in 0 until n) {
            val s = (sin(ph + i * 0.45f) * 0.5f + 0.5f) * (0.6f + 0.4f * sin(ph * 0.7f + i * 1.3f))
            val hh = height * (0.12f + 0.88f * s * amp)
            val x = i * w + w * 0.15f
            cv.drawRoundRect(x, (height - hh) / 2f, x + w * 0.7f, (height + hh) / 2f, w, w, p)
        }
        ph += 0.18f
        amp += ((if (playing) 1f else 0f) - amp) * 0.08f
        if (playing || amp > 0.02f) postInvalidateOnAnimation()
    }
}

class SeekView(c: Context) : View(c) {
    var frac = 0f
    var style = 0
    var accent = Color.MAGENTA
    var dragging = false
    var onSeek: ((Float) -> Unit)? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val cy = height / 2f; val d = resources.displayMetrics.density
        if (style == 2) {
            val n = 32; val step = w / n
            for (i in 0 until n) {
                p.color = if ((i + 0.5f) / n <= frac) accent else 0x44FFFFFF
                cv.drawCircle(i * step + step / 2f, cy, 2.5f * d, p)
            }
        } else {
            val th = (if (style == 1) 10f else 3f) * d
            p.color = 0x44FFFFFF; cv.drawRoundRect(0f, cy - th / 2f, w, cy + th / 2f, th, th, p)
            p.color = accent; cv.drawRoundRect(0f, cy - th / 2f, w * frac, cy + th / 2f, th, th, p)
            if (style == 0) cv.drawCircle(w * frac, cy, 6f * d, p)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true; parent.requestDisallowInterceptTouchEvent(true)
                frac = (e.x / width).coerceIn(0f, 1f); invalidate()
            }
            MotionEvent.ACTION_MOVE -> { frac = (e.x / width).coerceIn(0f, 1f); invalidate() }
            MotionEvent.ACTION_UP -> { dragging = false; onSeek?.invoke(frac) }
            MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }
}

class VideoTexture(c: Context, private val uri: Uri) : TextureView(c), TextureView.SurfaceTextureListener {
    private var mp: MediaPlayer? = null
    var onSize: ((Int, Int) -> Unit)? = null

    init { surfaceTextureListener = this }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        try {
            mp = MediaPlayer().apply {
                setDataSource(context, uri)
                setSurface(Surface(st))
                isLooping = true
                setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, vw, vh -> onSize?.invoke(vw, vh) }
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        } catch (e: Exception) { }
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { release(); return true }
    fun release() { try { mp?.release() } catch (e: Exception) { }; mp = null }
}
