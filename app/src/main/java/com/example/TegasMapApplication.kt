package com.example

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File

class TegasMapApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Configure osmdroid user agent & tile cache directory before any MapView is created
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = "TegasMapAndroid/1.0 (${packageName})"
        val basePath = File(filesDir, "osmdroid")
        if (!basePath.exists()) basePath.mkdirs()
        osmConfig.osmdroidBasePath = basePath
        val tileCache = File(cacheDir, "osmdroid/tiles")
        if (!tileCache.exists()) tileCache.mkdirs()
        osmConfig.osmdroidTileCache = tileCache
    }
}
