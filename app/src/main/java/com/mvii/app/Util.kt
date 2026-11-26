package com.mvii.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri

object Util {
    private fun scale(b: Bitmap, max: Int): Bitmap {
        val f = max.toFloat() / maxOf(b.width, b.height)
        return if (f >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * f).toInt(), (b.height * f).toInt(), true)
    }

    fun loadBitmap(c: Context, s: String?, max: Int, video: Boolean = false): Bitmap? {
        if (s.isNullOrEmpty()) return null
        return try {
            val u = Uri.parse(s)
            if (video) {
                val r = MediaMetadataRetriever()
                r.setDataSource(c, u)
                val b = r.getFrameAtTime(0)
                r.release()
                b?.let { scale(it, max) }
            } else {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
                var ss = 1
                while (o.outWidth / ss > max * 2 || o.outHeight / ss > max * 2) ss *= 2
                val o2 = BitmapFactory.Options().apply { inSampleSize = ss }
                c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) }?.let { scale(it, max) }
            }
        } catch (e: Exception) { null }
    }
}
