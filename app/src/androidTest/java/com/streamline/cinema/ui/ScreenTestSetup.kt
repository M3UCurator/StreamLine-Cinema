package com.streamline.cinema.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.streamline.cinema.CinemaViewModel

/**
 * Small helpers for instrumented screen tests. These tests need a real
 * [CinemaViewModel], so they run on a device or emulator. They are not JVM tests.
 */
object ScreenTestSetup {

    fun createViewModel(): CinemaViewModel {
        val application = ApplicationProvider.getApplicationContext<Application>()
        return CinemaViewModel(application)
    }
}