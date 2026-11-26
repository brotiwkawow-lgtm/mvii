package com.mvii.app

import android.content.Context
import android.graphics.Bitmap
import android.media.session.MediaController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf

object Prefs {
    const val PINK = 0xFFFF2D95.toInt()
    fun sp(c: Context) = c.getSharedPreferences("mvii", Context.MODE_PRIVATE)
}

object MediaState {
    var controller: MediaController? = null
    var title by mutableStateOf("Ничего не играет")
    var artist by mutableStateOf("")
    var cover by mutableStateOf<Bitmap?>(null)
    var playing by mutableStateOf(false)
    var duration by mutableStateOf(0L)
    var position by mutableStateOf(0L)
    var posTime = 0L
    var overlayOn by mutableStateOf(false)
    val packages = mutableStateListOf<String>()
}
