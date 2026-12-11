package com.sienna.virtual

import android.app.Application
import android.content.Context
import android.util.Log
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.vfs.VFileSystem
import timber.log.Timber

/**
 * Sienna Virtual Application Class
 * Initializes the virtual engine on app startup
 */
class SiennaApplication : Application() {

    companion object {
        private const val TAG = "SiennaApplication"
        @Volatile private var sInstance: SiennaApplication? = null

        fun getInstance(): SiennaApplication =
            sInstance ?: throw IllegalStateException("Application not initialized")
    }

    override fun onCreate() {
        super.onCreate()

        sInstance = this

        // Initialize Timber for logging
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        Log.i(TAG, "Sienna Virtual starting...")

        // Initialize Virtual Engine asynchronously
        // This sets up all virtualization subsystems
        VirtualEngine.initialize(this)

        // Initialize VFS
        VFileSystem.init(this)

        Log.i(TAG, "Sienna Virtual initialized")
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Could notify virtual engine to clean up caches
    }

    override fun onLowMemory() {
        super.onLowMemory()
        // Could trigger virtual engine memory cleanup
    }
}