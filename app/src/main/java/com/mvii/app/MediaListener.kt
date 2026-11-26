package com.mvii.app

import android.content.ComponentName
import android.content.SharedPreferences
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService

class MediaListener : NotificationListenerService() {
    private var msm: MediaSessionManager? = null
    private var current: MediaController? = null
    private val comp by lazy { ComponentName(this, MediaListener::class.java) }

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = push()
        override fun onPlaybackStateChanged(state: PlaybackState?) = push()
    }
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { refresh(it) }
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "pkg") refresh(msm?.getActiveSessions(comp))
    }

    override fun onListenerConnected() {
        msm = getSystemService(MediaSessionManager::class.java)
        msm?.addOnActiveSessionsChangedListener(sessions, comp)
        Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefListener)
        refresh(msm?.getActiveSessions(comp))
    }

    override fun onListenerDisconnected() {
        msm?.removeOnActiveSessionsChangedListener(sessions)
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefListener)
        current?.unregisterCallback(cb)
    }

    private fun refresh(list: List<MediaController>?) {
        val l = list.orEmpty()
        MediaState.packages.clear()
        MediaState.packages.addAll(l.map { it.packageName })
        val pkg = Prefs.sp(this).getString("pkg", null)
        val c = l.firstOrNull { it.packageName == pkg } ?: l.firstOrNull()
        current?.unregisterCallback(cb)
        current = c
        MediaState.controller = c
        c?.registerCallback(cb)
        push()
    }

    private fun push() {
        val c = current
        val m = c?.metadata
        MediaState.title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Ничего не играет"
        MediaState.artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        MediaState.cover = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        MediaState.duration = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val st = c?.playbackState
        MediaState.playing = st?.state == PlaybackState.STATE_PLAYING
        MediaState.position = st?.position ?: 0L
        MediaState.posTime = st?.lastPositionUpdateTime ?: android.os.SystemClock.elapsedRealtime()
        MviiWidget.update(this)
    }
}
