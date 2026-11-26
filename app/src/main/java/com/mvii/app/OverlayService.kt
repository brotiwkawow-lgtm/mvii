package com.mvii.app

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var sp: SharedPreferences
    private var card: FrameLayout? = null
    private val h = Handler(Looper.getMainLooper())
    private lateinit var bgImg: ImageView
    private var video: VideoTexture? = null
    private lateinit var scrim: View
    private lateinit var disc: DiscView
    private lateinit var wave: WaveView
    private lateinit var seek: SeekView
    private lateinit var titleTv: TextView
    private lateinit var artistTv: TextView
    private lateinit var lyr1: TextView
    private lateinit var lyr2: TextView
    private lateinit var lyrBox: LinearLayout
    private lateinit var playBtn: ImageButton
    private lateinit var spin: ObjectAnimator
    private val btns = mutableListOf<ImageButton>()
    private var lastKey = ""
    private var lastDisc: Bitmap? = null
    private var lastPl: Boolean? = null
    private var avatar: Bitmap? = null
    private var bgKey = "init"
    private var vw = 0
    private var vh = 0
    private var lyrics: List<Pair<Long, String>> = emptyList()
    private var lyricsMsg = ""
    private var lastIdx = -2

    private val prefL = SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
        if (k != "ox" && k != "oy") applyPrefs()
    }
    private val tick = object : Runnable {
        override fun run() { update(); h.postDelayed(this, 250) }
    }
    private val lrc = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?](.*)""")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (card == null) {
            startFg()
            build()
            MediaState.overlayOn = true
            h.post(tick)
        }
        return START_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("mvii", "mvii", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "mvii").setContentTitle("mvii")
            .setContentText("Плавающий виджет включён").setSmallIcon(R.drawable.ic_play).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    private fun tv(sz: Float, color: Int, bold: Boolean) = TextView(this).apply {
        textSize = sz; setTextColor(color); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun build() {
        sp = Prefs.sp(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        lp = WindowManager.LayoutParams(
            dp(320), dp(244), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = sp.getInt("ox", dp(20)); y = sp.getInt("oy", dp(120))
        }
        val c = FrameLayout(this)
        card = c
        c.clipToOutline = true
        c.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(26).toFloat()) }
        }
        bgImg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        scrim = View(this)
        c.addView(bgImg, FrameLayout.LayoutParams(-1, -1))
        c.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(10))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        disc = DiscView(this)
        spin = ObjectAnimator.ofFloat(disc, "rotation", 0f, 360f).apply {
            duration = 9000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        }
        top.addView(disc, LinearLayout.LayoutParams(dp(84), dp(84)))
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleTv = tv(16f, Color.WHITE, true)
        artistTv = tv(13f, 0xB3FFFFFF.toInt(), false)
        wave = WaveView(this)
        info.addView(titleTv); info.addView(artistTv)
        info.addView(wave, LinearLayout.LayoutParams(-1, dp(30)).apply { topMargin = dp(6) })
        top.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })
        col.addView(top)

        lyrBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lyr1 = tv(14f, Color.WHITE, true)
        lyr2 = tv(12f, 0x99FFFFFF.toInt(), false)
        lyrBox.addView(lyr1); lyrBox.addView(lyr2)
        col.addView(lyrBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        seek = SeekView(this)
        seek.onSeek = { f -> MediaState.controller?.transportControls?.seekTo((f * MediaState.duration).toLong()) }
        col.addView(seek, LinearLayout.LayoutParams(-1, dp(22)).apply { topMargin = dp(4) })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun b(res: Int, sz: Int, on: () -> Unit): ImageButton {
            val ib = ImageButton(this).apply {
                setImageResource(res); scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(9), dp(9), dp(9), dp(9)); setOnClickListener { on() }
            }
            row.addView(ib, LinearLayout.LayoutParams(dp(sz), dp(sz)).apply { marginStart = dp(5); marginEnd = dp(5) })
            btns.add(ib)
            return ib
        }
        b(R.drawable.ic_prev, 40) { MediaState.controller?.transportControls?.skipToPrevious() }
        playBtn = b(R.drawable.ic_play, 46) {
            val t = MediaState.controller?.transportControls
            if (MediaState.playing) t?.pause() else t?.play()
        }
        b(R.drawable.ic_next, 40) { MediaState.controller?.transportControls?.skipToNext() }
        b(R.drawable.ic_lyrics, 40) { sp.edit().putBoolean("lyrics", !sp.getBoolean("lyrics", true)).apply() }
        b(R.drawable.ic_close, 40) { stopSelf() }
        col.addView(row, LinearLayout.LayoutParams(-1, -2))
        c.addView(col, FrameLayout.LayoutParams(-1, -1))

        var dx = 0f; var dy = 0f; var sx = 0; var sy = 0
        c.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; sx = lp.x; sy = lp.y }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - dx).toInt(); lp.y = sy + (e.rawY - dy).toInt()
                    wm.updateViewLayout(c, lp)
                }
                MotionEvent.ACTION_UP -> sp.edit().putInt("ox", lp.x).putInt("oy", lp.y).apply()
            }
            true
        }
        wm.addView(c, lp)
        applyPrefs()
        sp.registerOnSharedPreferenceChangeListener(prefL)
    }

    private fun coverVideo() {
        val v = video ?: return
        if (vw == 0 || vh == 0) return
        val k = maxOf(lp.width.toFloat() / vw, lp.height.toFloat() / vh)
        v.layoutParams = FrameLayout.LayoutParams((vw * k).toInt(), (vh * k).toInt(), Gravity.CENTER)
    }

    private fun applyPrefs() {
        val c = card ?: return
        val accent = sp.getInt("accent", Prefs.PINK)
        val alpha = sp.getInt("alpha", 220)
        val bg = sp.getString("bg", null)
        val isVid = sp.getString("bgType", "") == "video"
        val key = "$bg|$isVid"
        if (key != bgKey) {
            bgKey = key
            video?.let { c.removeView(it); it.release() }
            video = null; vw = 0; vh = 0
            bgImg.setImageDrawable(null)
            if (bg != null) {
                if (isVid) {
                    val v = VideoTexture(this, Uri.parse(bg))
                    v.onSize = { w, hh -> vw = w; vh = hh; coverVideo() }
                    video = v
                    c.addView(v, 1, FrameLayout.LayoutParams(-1, -1))
                } else bgImg.setImageBitmap(Util.loadBitmap(this, bg, 900))
            }
        }
        scrim.setBackgroundColor(Color.argb(if (bg != null) (alpha * 0.7f).toInt() else alpha, 0, 0, 0))
        avatar = Util.loadBitmap(this, sp.getString("avatar", null), 400)
        lastDisc = null
        disc.accent = accent; wave.color = accent
        seek.accent = accent; seek.style = sp.getInt("seek", 0); seek.invalidate()
        val st = sp.getInt("style", 0)
        for (b in btns) {
            b.setColorFilter(accent)
            b.background = when (st) {
                0 -> getDrawable(R.drawable.btn_round)
                2 -> getDrawable(R.drawable.btn_square)
                else -> null
            }
        }
        val showL = sp.getBoolean("lyrics", true)
        lyrBox.visibility = if (showL) View.VISIBLE else View.GONE
        lp.height = dp(if (showL) 244 else 190)
        try { wm.updateViewLayout(c, lp) } catch (e: Exception) { }
        coverVideo()
    }

    private fun update() {
        val key = MediaState.title + "|" + MediaState.artist
        if (key != lastKey) {
            lastKey = key
            titleTv.text = MediaState.title; artistTv.text = MediaState.artist
            fetchLyrics(MediaState.title, MediaState.artist)
        }
        val d = avatar ?: MediaState.cover
        if (d !== lastDisc) { lastDisc = d; disc.bmp = d }
        val pl = MediaState.playing
        if (pl != lastPl) {
            lastPl = pl
            playBtn.setImageResource(if (pl) R.drawable.ic_pause else R.drawable.ic_play)
        }
        wave.setPlaying(pl)
        if (pl) { if (!spin.isStarted) spin.start() else if (spin.isPaused) spin.resume() }
        else if (spin.isRunning) spin.pause()
        val pos = if (pl) MediaState.position + (SystemClock.elapsedRealtime() - MediaState.posTime) else MediaState.position
        if (!seek.dragging) {
            seek.frac = if (MediaState.duration > 0) (pos.toFloat() / MediaState.duration).coerceIn(0f, 1f) else 0f
            seek.invalidate()
        }
        showLyric(pos)
    }

    private fun showLyric(pos: Long) {
        if (lyrics.isEmpty()) {
            if (lastIdx != -3) { lastIdx = -3; lyr1.text = lyricsMsg; lyr2.text = "" }
            return
        }
        var idx = -1
        for (i in lyrics.indices) { if (lyrics[i].first <= pos + 300) idx = i else break }
        if (idx != lastIdx) {
            lastIdx = idx
            lyr1.text = if (idx >= 0) lyrics[idx].second.ifBlank { "♪" } else "♪"
            lyr2.text = lyrics.getOrNull(idx + 1)?.second ?: ""
        }
    }

    private fun parseLrc(s: String): List<Pair<Long, String>> = s.lines().mapNotNull { l ->
        val m = lrc.find(l.trim()) ?: return@mapNotNull null
        val (mm, ss, fr, tx) = m.destructured
        val ms = if (fr.isEmpty()) 0L else fr.padEnd(3, '0').take(3).toLong()
        Pair(mm.toLong() * 60000 + ss.toLong() * 1000 + ms, tx.trim())
    }.sortedBy { it.first }

    private fun fetchLyrics(t: String, a: String) {
        lyrics = emptyList(); lastIdx = -2
        if (a.isBlank() || t == "Ничего не играет") { lyricsMsg = ""; return }
        lyricsMsg = "Ищу текст…"
        val key = lastKey
        Thread {
            var res: List<Pair<Long, String>> = emptyList()
            var msg = "Текст не найден"
            try {
                val u = URL("https://lrclib.net/api/get?track_name=" + URLEncoder.encode(t, "UTF-8") +
                        "&artist_name=" + URLEncoder.encode(a, "UTF-8"))
                val cn = u.openConnection() as HttpURLConnection
                cn.connectTimeout = 8000; cn.readTimeout = 8000
                cn.setRequestProperty("User-Agent", "mvii/0.1")
                if (cn.responseCode == 200) {
                    val s = JSONObject(cn.inputStream.bufferedReader().readText()).optString("syncedLyrics", "")
                    res = parseLrc(s)
                }
            } catch (e: Exception) { msg = "Нет интернета" }
            h.post { if (key == lastKey) { lyrics = res; lyricsMsg = msg; lastIdx = -2 } }
        }.start()
    }

    override fun onDestroy() {
        h.removeCallbacks(tick)
        if (::sp.isInitialized) sp.unregisterOnSharedPreferenceChangeListener(prefL)
        if (::spin.isInitialized) spin.cancel()
        video?.release()
        card?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        card = null
        MediaState.overlayOn = false
        super.onDestroy()
    }
}
