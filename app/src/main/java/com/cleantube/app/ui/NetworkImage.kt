package com.cleantube.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.cleantube.app.BuildConfig
import com.cleantube.app.ui.theme.CreamCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

private object ImageMemoryCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 10L)
        .toInt()
        .coerceIn(8 * 1024, 32 * 1024)

    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
        }
    }

    fun get(url: String): ImageBitmap? = cache.get(url)
    fun put(url: String, bmp: ImageBitmap) {
        cache.put(url, bmp)
    }
}

private val allowedImageHosts = listOf("ytimg.com", "ggpht.com", "googleusercontent.com", "youtube.com")

private fun isAllowedImageUrl(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    return allowedImageHosts.any { host == it || host.endsWith(".$it") }
}

private fun decodeSampledBitmap(bytes: ByteArray, maxWidth: Int = 720): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxWidth) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}

@Composable
fun NetworkImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val normalizedUrl = remember(url) {
        if (url.startsWith("//")) "https:$url" else url
    }

    var bitmap by remember(normalizedUrl) {
        mutableStateOf(if (normalizedUrl.isNotBlank()) ImageMemoryCache.get(normalizedUrl) else null)
    }

    LaunchedEffect(normalizedUrl) {
        if (normalizedUrl.isBlank() || bitmap != null || !isAllowedImageUrl(normalizedUrl)) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(normalizedUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                if (conn.responseCode !in 200..299) return@withContext null
                val maxBytes = 5 * 1024 * 1024
                val bytes = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) return@withContext null
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                decodeSampledBitmap(bytes)
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) {
                    Log.w("CleanTubeImg", "Failed to load $normalizedUrl: ${t.message}")
                }
                null
            } finally {
                conn?.disconnect()
            }
        }
        if (loaded != null) {
            ImageMemoryCache.put(normalizedUrl, loaded)
            bitmap = loaded
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(CreamCard))
    }
}
