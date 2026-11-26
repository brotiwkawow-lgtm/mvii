package com.mvii.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews

class MviiWidget : AppWidgetProvider() {

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = update(c)

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        val t = MediaState.controller?.transportControls ?: return
        when (i.action) {
            "mvii.PREV" -> t.skipToPrevious()
            "mvii.NEXT" -> t.skipToNext()
            "mvii.PLAY" -> if (MediaState.playing) t.pause() else t.play()
        }
    }

    companion object {
        private var cacheKey = ""
        private var cacheBmp: android.graphics.Bitmap? = null

        private fun pi(c: Context, a: String) = PendingIntent.getBroadcast(
            c, a.hashCode(),
            Intent(c, MviiWidget::class.java).setAction(a),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun update(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, MviiWidget::class.java))
            if (ids.isEmpty()) return
            val sp = Prefs.sp(c)
            val accent = sp.getInt("accent", Prefs.PINK)
            val alpha = sp.getInt("alpha", 220)
            val style = sp.getInt("style", 0)

            val rv = RemoteViews(c.packageName, R.layout.widget)
            val bg = sp.getString("bg", null)
            val bgVid = sp.getString("bgType", "") == "video"
            val bmp = if (bg != null) {
                val k = bg + bgVid
                if (k != cacheKey) { cacheKey = k; cacheBmp = Util.loadBitmap(c, bg, 500, bgVid) }
                cacheBmp
            } else null
            if (bmp != null) {
                rv.setImageViewBitmap(R.id.bg, bmp)
                rv.setInt(R.id.bg, "setColorFilter", 0x99000000.toInt())
            } else {
                rv.setImageViewResource(R.id.bg, R.drawable.widget_bg)
                rv.setInt(R.id.bg, "setColorFilter", 0xFF000000.toInt())
            }
            rv.setInt(R.id.bg, "setImageAlpha", alpha)
            rv.setTextViewText(R.id.title, MediaState.title)
            rv.setTextViewText(R.id.artist, MediaState.artist)
            MediaState.cover?.let { rv.setImageViewBitmap(R.id.cover, it) }
                ?: rv.setImageViewResource(R.id.cover, R.drawable.cover_placeholder)

            val dur = MediaState.duration.coerceAtLeast(1).toInt()
            rv.setProgressBar(R.id.progress, dur, MediaState.position.toInt().coerceIn(0, dur), false)
            if (Build.VERSION.SDK_INT >= 31)
                rv.setColorStateList(R.id.progress, "setProgressTintList", ColorStateList.valueOf(accent))

            rv.setImageViewResource(R.id.play, if (MediaState.playing) R.drawable.ic_pause else R.drawable.ic_play)
            for (id in intArrayOf(R.id.prev, R.id.play, R.id.next)) {
                rv.setInt(id, "setColorFilter", accent)
                rv.setInt(id, "setBackgroundResource", when (style) { 0 -> R.drawable.btn_round; 2 -> R.drawable.btn_square; else -> 0 })
            }
            rv.setOnClickPendingIntent(R.id.prev, pi(c, "mvii.PREV"))
            rv.setOnClickPendingIntent(R.id.play, pi(c, "mvii.PLAY"))
            rv.setOnClickPendingIntent(R.id.next, pi(c, "mvii.NEXT"))
            rv.setOnClickPendingIntent(
                R.id.cover,
                PendingIntent.getActivity(
                    c, 0, Intent(c, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            mgr.updateAppWidget(ids, rv)
        }
    }
}
