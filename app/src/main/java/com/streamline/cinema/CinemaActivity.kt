package com.streamline.cinema

import android.content.Context
import android.os.Bundle
import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import com.streamline.cinema.data.CacheCleaner

/** Shared by both activities so volume keys adjust media volume with the system slider. */
open class CinemaActivity : ComponentActivity() {

    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    companion object {
        @Volatile
        var activityCount: Int = 0

        fun shouldClearCache(activityCount: Int, isFinishing: Boolean): Boolean =
            activityCount == 0 && isFinishing
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityCount++
    }

    override fun onDestroy() {
        activityCount = (activityCount - 1).coerceAtLeast(0)
        // Only the last activity leaving means the app is really exiting; a
        // player closing back to the main screen must not wipe the cache.
        if (shouldClearCache(activityCount, isFinishing)) CacheCleaner.clearIfEnabled(this)
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Consuming both DOWN and UP keeps the player and any controller from
        // reacting to the same key.
        if (VolumeKeys.handle(audioManager, event.keyCode, event.action)) return true
        return super.dispatchKeyEvent(event)
    }
}
