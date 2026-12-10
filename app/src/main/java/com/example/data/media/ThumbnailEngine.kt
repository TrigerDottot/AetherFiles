package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.graphics.drawable.toDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ThumbnailRequest(
    val uriString: String,
    val mimeType: String
)

/**
 * Low-memory Coil [ImageLoader] singleton configured with capped RAM/disk caches and a custom
 * [MediaThumbnailFetcher] for local images, video frames, embedded audio art, and PDF pages.
 */
object ThumbnailEngine {
    @Volatile
    private var imageLoader: ImageLoader? = null

    fun getImageLoader(context: Context): ImageLoader {
        return imageLoader ?: synchronized(this) {
            imageLoader ?: ImageLoader.Builder(context.applicationContext)
                .memoryCache {
                    MemoryCache.Builder(context.applicationContext)
                        .maxSizePercent(0.08) // Keep memory footprint intentionally low
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(context.cacheDir, "thumb_cache"))
                        .maxSizeBytes(16L * 1024L * 1024L)
                        .build()
                }
                .components {
                    add(MediaThumbnailFetcher.Factory(context.applicationContext))
                }
                .crossfade(true)
                .build()
                .also { imageLoader = it }
        }
    }
}

private class MediaThumbnailFetcher(
    private val context: Context,
    private val data: ThumbnailRequest
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val uri = Uri.parse(data.uriString)
        val bitmap: Bitmap? = when {
            data.mimeType.startsWith("image/") -> decodeSampledImage(uri, 96, 96)
            data.mimeType.startsWith("video/") -> decodeVideoFrame(uri, 96, 96)
            data.mimeType.startsWith("audio/") -> decodeAudioArt(uri, 96, 96)
            data.mimeType == "application/pdf" -> decodePdfThumb(uri, 96, 120)
            else -> null
        }
        bitmap?.let {
            DrawableResult(
                drawable = it.toDrawable(context.resources),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }
    }

    private fun decodeSampledImage(uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            openStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    private fun decodeVideoFrame(uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (uri.scheme == "file") {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, reqW, reqH)
            } else {
                retriever.getFrameAtTime(0L)?.let { Bitmap.createScaledBitmap(it, reqW, reqH, true) }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeAudioArt(uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (uri.scheme == "file") {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val bytes = retriever.embeddedPicture ?: return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 4
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.let {
                Bitmap.createScaledBitmap(it, reqW, reqH, true)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodePdfThumb(uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = if (uri.scheme == "file") {
                uri.path?.let { ParcelFileDescriptor.open(File(it), ParcelFileDescriptor.MODE_READ_ONLY) }
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")
            }
            if (pfd == null) return null
            renderer = PdfRenderer(pfd)
            if (renderer.pageCount <= 0) return null
            val page = renderer.openPage(0)
            val bmp = Bitmap.createBitmap(reqW, reqH, Bitmap.Config.RGB_565)
            Canvas(bmp).drawColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            bmp
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    private fun openStream(uri: Uri) = if (uri.scheme == "file") {
        uri.path?.let { File(it).inputStream() }
    } else {
        context.contentResolver.openInputStream(uri)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    class Factory(private val context: Context) : Fetcher.Factory<ThumbnailRequest> {
        override fun create(data: ThumbnailRequest, options: Options, imageLoader: ImageLoader): Fetcher {
            return MediaThumbnailFetcher(context, data)
        }
    }
}
