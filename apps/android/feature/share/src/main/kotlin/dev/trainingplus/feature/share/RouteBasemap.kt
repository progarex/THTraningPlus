package dev.trainingplus.feature.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Properties
import java.util.concurrent.Semaphore

/** Provider identity shown wherever basemap pixels appear. */
object OsmTiles {
    const val ATTRIBUTION = "© OpenStreetMap contributors"
    const val URL_TEMPLATE = "https://tile.openstreetmap.org/%d/%d/%d.png"

    fun url(tile: TileKey): String = URL_TEMPLATE.format(java.util.Locale.ROOT, tile.zoom, tile.x, tile.y)
}

/** Response of one conditional tile request. */
sealed interface TileResponse {
    class Image(val bytes: ByteArray, val expiresAt: Long, val etag: String?, val lastModified: String?) : TileResponse

    class NotModified(val expiresAt: Long) : TileResponse

    class Failure(val message: String) : TileResponse
}

fun interface TileFetcher {
    fun fetch(
        tile: TileKey,
        etag: String?,
        lastModified: String?,
    ): TileResponse
}

/** OSM tile usage policy: identifiable User-Agent, HTTPS, conditional revalidation, at most two downloads at once. */
class HttpTileFetcher(private val userAgent: String) : TileFetcher {
    override fun fetch(
        tile: TileKey,
        etag: String?,
        lastModified: String?,
    ): TileResponse {
        downloads.acquire()
        val connection = URL(OsmTiles.url(tile)).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", userAgent)
            etag?.let { connection.setRequestProperty("If-None-Match", it) }
            lastModified?.let { connection.setRequestProperty("If-Modified-Since", it) }
            val now = System.currentTimeMillis()
            val code = connection.responseCode
            val expiresAt =
                TileCachePolicy.expiresAt(
                    now,
                    connection.getHeaderField("Cache-Control"),
                    connection.getHeaderFieldDate("Expires", 0L).takeIf { it > 0 },
                )
            when (code) {
                HttpURLConnection.HTTP_OK ->
                    TileResponse.Image(
                        connection.inputStream.use { it.readBytes() },
                        expiresAt,
                        connection.getHeaderField("ETag"),
                        connection.getHeaderField("Last-Modified"),
                    )
                HttpURLConnection.HTTP_NOT_MODIFIED -> TileResponse.NotModified(expiresAt)
                else -> TileResponse.Failure("OpenStreetMap tile server returned HTTP $code")
            }
        } catch (failure: IOException) {
            TileResponse.Failure("Network unavailable (${failure.javaClass.simpleName})")
        } catch (failure: SecurityException) {
            TileResponse.Failure("Network permission denied (${failure.javaClass.simpleName})")
        } finally {
            connection.disconnect()
            downloads.release()
        }
    }

    private companion object {
        val downloads = Semaphore(2)
    }
}

/** Basemap tiles frozen for one activity; renderers only ever read these local files. */
class FrozenBasemap(val zoom: Int, val tiles: Map<TileKey, Bitmap>) {
    val attribution: String get() = OsmTiles.ATTRIBUTION
}

data class BasemapCapture(val available: Int, val required: Int, val error: String?)

/**
 * Opt-in OpenStreetMap basemap. Only tile coordinates around the privacy-trimmed route are
 * requested (the provider sees the map area and IP address, never the route). Disabled by
 * default; disabling deletes the HTTP cache and every frozen activity basemap.
 */
class RouteBasemapStore(
    context: Context,
    private val fetcher: TileFetcher = HttpTileFetcher(userAgent(context)),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val app = context.applicationContext
    private val preferences = app.getSharedPreferences("route_basemap", Context.MODE_PRIVATE)
    private val cache = File(app.cacheDir, "osm-tiles")
    private val frozenRoot = File(app.filesDir, "route-basemaps")

    var enabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, false)
        set(value) {
            preferences.edit().putBoolean(KEY_ENABLED, value).apply()
            if (!value) clear()
        }

    fun clear() {
        synchronized(lock) {
            cache.deleteRecursively()
            frozenRoot.deleteRecursively()
        }
    }

    /** File-only read; returns null when disabled, unplanned or nothing has been captured. */
    fun frozen(
        trackId: String,
        route: List<List<RoutePoint>>,
    ): FrozenBasemap? {
        if (!enabled) return null
        val plan = BasemapPlanner.plan(route) ?: return null
        val directory = frozenDirectory(trackId)
        val tiles =
            plan.tiles.mapNotNull { tile ->
                File(directory, tile.fileName).takeIf(File::isFile)?.let { file ->
                    BitmapFactory.decodeFile(file.path)?.let { tile to it }
                }
            }.toMap()
        return if (tiles.isEmpty()) null else FrozenBasemap(plan.zoom, tiles)
    }

    /** Blocking; call on Dispatchers.IO. Fresh cache hits make no request; stale tiles are revalidated. */
    fun capture(
        trackId: String,
        route: List<List<RoutePoint>>,
    ): BasemapCapture {
        check(enabled) { "OpenStreetMap basemap is off" }
        val plan = BasemapPlanner.plan(route) ?: return BasemapCapture(0, 0, null)
        val directory = frozenDirectory(trackId)
        directory.mkdirs()
        var error: String? = null
        var available = 0
        plan.tiles.forEach { tile ->
            val frozen = File(directory, tile.fileName)
            val cached = cachedTile(tile, frozen.isFile) { error = error ?: it }
            if (cached != null) {
                synchronized(lock) {
                    if (enabled && (!frozen.isFile || frozen.length() != cached.length())) cached.copyTo(frozen, overwrite = true)
                }
            }
            if (frozen.isFile) available++
        }
        directory.setLastModified(clock())
        trim()
        trimFrozen(directory)
        return BasemapCapture(available, plan.tiles.size, error)
    }

    private fun cachedTile(
        tile: TileKey,
        frozen: Boolean,
        failed: (String) -> Unit,
    ): File? {
        val image = File(cache, tile.fileName)
        val meta = File(cache, tile.fileName + ".meta")
        val properties = Properties().apply { if (meta.isFile) meta.inputStream().use(::load) }
        val expiresAt = properties.getProperty("expiresAt")?.toLongOrNull() ?: 0L
        val now = clock()
        if (image.isFile && now < expiresAt) return image
        // A frozen copy without a cache entry is never re-downloaded; it is already a local capture.
        if (!image.isFile && frozen) return null
        val etag = properties.getProperty("etag").takeIf { image.isFile }
        val modified = properties.getProperty("lastModified").takeIf { image.isFile }
        when (val response = fetcher.fetch(tile, etag, modified)) {
            is TileResponse.Image -> {
                val decoded = BitmapFactory.decodeByteArray(response.bytes, 0, response.bytes.size)
                if (decoded == null) {
                    failed("OpenStreetMap returned an unreadable tile")
                    return image.takeIf(File::isFile)
                }
                decoded.recycle()
                synchronized(lock) {
                    if (!enabled) return null
                    cache.mkdirs()
                    image.writeBytes(response.bytes)
                    write(meta, response.expiresAt, response.etag, response.lastModified)
                }
                return image
            }
            is TileResponse.NotModified -> {
                synchronized(lock) {
                    if (enabled && image.isFile) {
                        write(meta, response.expiresAt, properties.getProperty("etag"), properties.getProperty("lastModified"))
                    }
                }
                return image.takeIf(File::isFile)
            }
            is TileResponse.Failure -> {
                Log.w(TAG, "Tile ${tile.zoom}/${tile.x}/${tile.y} unavailable: ${response.message}")
                failed(response.message)
                // Expired copies remain usable offline; they are only refreshed when the network allows.
                return image.takeIf(File::isFile)
            }
        }
    }

    private fun write(
        meta: File,
        expiresAt: Long,
        etag: String?,
        lastModified: String?,
    ) {
        val properties = Properties()
        properties.setProperty("expiresAt", expiresAt.toString())
        etag?.let { properties.setProperty("etag", it) }
        lastModified?.let { properties.setProperty("lastModified", it) }
        meta.outputStream().use { properties.store(it, null) }
    }

    private fun trim() =
        synchronized(lock) {
            val images = cache.listFiles { file -> file.name.endsWith(".png") }.orEmpty().sortedBy(File::lastModified)
            var total = images.sumOf(File::length)
            for (image in images) {
                if (total <= MAX_CACHE_BYTES) break
                total -= image.length()
                image.delete()
                File(image.path + ".meta").delete()
            }
        }

    /** Frozen captures have their own budget; the least recently captured activities are dropped first. */
    private fun trimFrozen(keep: File) =
        synchronized(lock) {
            val directories = frozenRoot.listFiles(File::isDirectory).orEmpty().sortedBy(File::lastModified)
            var total = directories.sumOf(::directorySize)
            for (directory in directories) {
                if (total <= MAX_FROZEN_BYTES) break
                if (directory == keep) continue
                total -= directorySize(directory)
                directory.deleteRecursively()
            }
        }

    private fun directorySize(directory: File) = directory.listFiles().orEmpty().sumOf(File::length)

    private fun frozenDirectory(trackId: String) = File(frozenRoot, trackId.replace(Regex("[^A-Za-z0-9_-]"), "_"))

    companion object {
        private const val TAG = "RouteBasemap"
        private const val KEY_ENABLED = "osmEnabled"
        private const val MAX_CACHE_BYTES = 40L * 1024 * 1024
        private const val MAX_FROZEN_BYTES = 40L * 1024 * 1024
        private val lock = Any()

        fun userAgent(context: Context): String {
            val version =
                runCatching {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: "dev"
            return "OpenTrainingPlus-Android/$version (${context.packageName})"
        }
    }
}

/** Draws frozen tiles and the attribution with the shared [RouteViewport]; no network access. */
object RouteBasemapRenderer {
    fun drawTiles(
        canvas: Canvas,
        basemap: FrozenBasemap,
        viewport: RouteViewport,
        clip: RectF,
    ) {
        val save = canvas.save()
        canvas.clipRect(clip)
        canvas.drawColor(Color.rgb(242, 239, 233))
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val size = viewport.tileSize()
        basemap.tiles.forEach { (tile, bitmap) ->
            if (tile.zoom != viewport.zoom) return@forEach
            val left = viewport.tileLeft(tile)
            val top = viewport.tileTop(tile)
            // Half-pixel overlap hides seams from fractional scaling.
            canvas.drawBitmap(bitmap, null, RectF(left - .5f, top - .5f, left + size + .5f, top + size + .5f), paint)
        }
        canvas.restoreToCount(save)
    }

    fun drawAttribution(
        canvas: Canvas,
        clip: RectF,
        text: String = OsmTiles.ATTRIBUTION,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = (clip.height() * .035f).coerceIn(11f, 26f)
        val width = paint.measureText(text)
        val padding = paint.textSize * .4f
        val box =
            RectF(
                clip.right - width - 3 * padding,
                clip.bottom - paint.textSize - 3 * padding,
                clip.right - padding,
                clip.bottom - padding,
            )
        paint.color = Color.argb(200, 255, 255, 255)
        canvas.drawRect(box, paint)
        paint.color = Color.rgb(34, 34, 34)
        canvas.drawText(text, box.left + padding, box.bottom - padding * 1.4f, paint)
    }
}
