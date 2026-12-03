package com.example.services

import android.content.Context
import com.example.domain.model.MapLayerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.MapTileIndex
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.tan

object OsmTileSources {

    val esriSatellite: OnlineTileSourceBase = object : XYTileSource(
        "EsriWorldImagery",
        0, 18, 256, "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
        "Esri World Imagery"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "${baseUrl}$z/$y/$x"
        }
    }

    val openTopoMap: OnlineTileSourceBase = XYTileSource(
        "OpenTopoMap",
        0, 17, 256, ".png",
        arrayOf(
            "https://a.tile.opentopomap.org/",
            "https://b.tile.opentopomap.org/",
            "https://c.tile.opentopomap.org/"
        ),
        "© OpenTopoMap (CC-BY-SA)"
    )

    val cartoDark: OnlineTileSourceBase = XYTileSource(
        "CartoDarkMatter",
        0, 19, 256, ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/dark_all/",
            "https://b.basemaps.cartocdn.com/dark_all/",
            "https://c.basemaps.cartocdn.com/dark_all/"
        ),
        "© OpenStreetMap, © CARTO"
    )

    val cartoPositron: OnlineTileSourceBase = XYTileSource(
        "CartoPositron",
        0, 19, 256, ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/light_all/",
            "https://b.basemaps.cartocdn.com/light_all/",
            "https://c.basemaps.cartocdn.com/light_all/"
        ),
        "© OpenStreetMap, © CARTO"
    )

    fun forLayer(layer: MapLayerType): OnlineTileSourceBase = when (layer) {
        MapLayerType.STANDARD -> TileSourceFactory.MAPNIK
        MapLayerType.SATELLITE -> esriSatellite
        MapLayerType.TERRAIN -> openTopoMap
        MapLayerType.DARK -> cartoDark
        MapLayerType.LIGHT_MINIMAL -> cartoPositron
    }

    fun rainViewerOverlaySource(host: String, path: String): ITileSource {
        val cleanHost = host.trimEnd('/')
        val cleanPath = path.trimStart('/')
        return object : XYTileSource(
            "RainViewer_${path.hashCode()}",
            0, 12, 256, ".png",
            arrayOf("$cleanHost/$cleanPath/256/")
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val z = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$cleanHost/$cleanPath/256/$z/$x/$y/2/1_1.png"
            }
        }
    }
}

class OfflineTileManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    data class DownloadOutcome(
        val downloadedTiles: Int,
        val totalBytes: Long
    )

    fun getCacheSizeBytes(): Long {
        val cacheDir = Configuration.getInstance().osmdroidTileCache ?: File(context.cacheDir, "osmdroid/tiles")
        return folderSize(cacheDir)
    }

    private fun folderSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }

    fun clearTileCache() {
        runCatching {
            val writer = SqlTileWriter()
            writer.purgeCache()
            writer.onDetach()
        }
        val cacheDir = Configuration.getInstance().osmdroidTileCache
        cacheDir?.listFiles()?.forEach { it.deleteRecursively() }
    }

    /**
     * Downloads bounded tiles for offline-permitted Carto/OpenTopoMap tile sources into osmdroid's SqlTileWriter cache.
     * Strictly enforces tile cap (<= 180 tiles) and avoids OSM's tile.openstreetmap.org bulk download restriction.
     */
    suspend fun downloadBoundedArea(
        layer: MapLayerType,
        north: Double,
        south: Double,
        east: Double,
        west: Double,
        minZoom: Int,
        maxZoom: Int,
        onProgress: (done: Int, total: Int) -> Unit
    ): Result<DownloadOutcome> = withContext(Dispatchers.IO) {
        if (!layer.supportsOfflineDownload) {
            return@withContext Result.failure(
                IllegalArgumentException("Select Terrain, Dark Night, or Minimal Light for offline downloads to respect public OSM/Esri tile policies.")
            )
        }

        val tileSource = OsmTileSources.forLayer(layer)
        val writer = SqlTileWriter()
        val tilesToDownload = mutableListOf<Long>()

        for (z in minZoom..maxZoom) {
            val n = 1 shl z
            val xMin = (((west + 180.0) / 360.0) * n).toInt().coerceIn(0, n - 1)
            val xMax = (((east + 180.0) / 360.0) * n).toInt().coerceIn(0, n - 1)
            val yMin = latToTileY(north, n)
            val yMax = latToTileY(south, n)
            for (x in minOf(xMin, xMax)..maxOf(xMin, xMax)) {
                for (y in minOf(yMin, yMax)..maxOf(yMin, yMax)) {
                    tilesToDownload.add(MapTileIndex.getTileIndex(z, x, y))
                    if (tilesToDownload.size >= 180) break
                }
                if (tilesToDownload.size >= 180) break
            }
            if (tilesToDownload.size >= 180) break
        }

        var downloaded = 0
        var bytes = 0L
        val total = tilesToDownload.size.coerceAtLeast(1)
        val expiryMs = System.currentTimeMillis() + 30L * 24L * 3600L * 1000L

        try {
            tilesToDownload.forEachIndexed { index, tileIndex ->
                val url = tileSource.getTileURLString(tileIndex)
                if (!url.isNullOrBlank()) {
                    val req = Request.Builder().url(url).build()
                    runCatching {
                        httpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val bodyBytes = resp.body?.bytes()
                                if (bodyBytes != null && bodyBytes.isNotEmpty()) {
                                    writer.saveFile(tileSource, tileIndex, bodyBytes.inputStream(), expiryMs)
                                    downloaded++
                                    bytes += bodyBytes.size
                                }
                            }
                        }
                    }
                }
                onProgress(index + 1, total)
            }
            Result.success(DownloadOutcome(downloaded, bytes))
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            writer.onDetach()
        }
    }

    private fun latToTileY(lat: Double, n: Int): Int {
        val rad = Math.toRadians(lat.coerceIn(-85.05, 85.05))
        return ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
    }
}
