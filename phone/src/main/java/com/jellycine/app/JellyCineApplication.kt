package com.jellycine.app

import android.app.Application
import android.content.Context
import coil3.*
import com.jellycine.locale.AppLanguageManager
import com.jellycine.util.logging.CrashHandler
import com.jellycine.util.image.ImageLoaderConfig
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class JellyCineApplication : Application(), SingletonImageLoader.Factory {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        AppLanguageManager.applySavedLanguage(this)

        // Initialize crash handler for better crash log collection
        CrashHandler.initialize(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoaderConfig.createOptimizedImageLoader(context)
    }
}
