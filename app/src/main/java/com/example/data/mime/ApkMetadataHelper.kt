package com.example.data.mime

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Scraped package archive identity, versioning, SDK bounds, and launcher icon bitmap. */
data class ApkMetadata(
    val packageName: String,
    val appLabel: String,
    val versionName: String?,
    val versionCode: Long,
    val minSdk: Int?,
    val targetSdk: Int?,
    val iconBitmap: ImageBitmap?
)

/** Outcome of delegating an `.apk` installation to Android's native Package Installer. */
sealed interface ApkInstallResult {
    data object Launched : ApkInstallResult
    data object PermissionSettingsOpened : ApkInstallResult
    data class Failed(val reason: String) : ApkInstallResult
}

/**
 * Extracts package metadata and app icons from local or `content://` APK archives (cached in an
 * in-memory [LruCache]) and launches Android's native package installer via `FileProvider`.
 */
object ApkMetadataHelper {
    private val cache = LruCache<String, ApkMetadata>(64)

    /** Returns true when [mimeType] or [fileName] indicates an Android application package (`.apk`). */
    fun isApkFile(mimeType: String, fileName: String): Boolean {
        return mimeType.equals("application/vnd.android.package-archive", ignoreCase = true) ||
            fileName.endsWith(".apk", ignoreCase = true)
    }

    fun getCached(uriString: String, sizeBytes: Long, lastModified: Long): ApkMetadata? {
        return cache.get("$uriString|$sizeBytes|$lastModified")
    }

    suspend fun loadApkMetadata(
        context: Context,
        uriString: String,
        sizeBytes: Long = 0L,
        lastModified: Long = 0L
    ): ApkMetadata? {
        val cacheKey = "$uriString|$sizeBytes|$lastModified"
        cache.get(cacheKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            cache.get(cacheKey)?.let { return@withContext it }
            val parsed = Uri.parse(uriString)
            var tempFile: File? = null
            val apkPath: String = try {
                when {
                    parsed.scheme == "file" || parsed.scheme == null -> {
                        val f = parsed.path?.let { File(it) }
                        if (f == null || !f.exists() || !f.isFile) return@withContext null
                        f.absolutePath
                    }
                    else -> {
                        val inspectDir = File(context.cacheDir, "apk_inspect").apply { mkdirs() }
                        val tmp = File(inspectDir, "inspect_${uriString.hashCode()}.apk")
                        tempFile = tmp
                        context.contentResolver.openInputStream(parsed)?.use { input ->
                            tmp.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                        } ?: return@withContext null
                        if (!tmp.exists() || tmp.length() == 0L) return@withContext null
                        tmp.absolutePath
                    }
                }
            } catch (_: Throwable) {
                tempFile?.delete()
                return@withContext null
            }

            try {
                val parsedMeta = parsePackageArchive(context, apkPath)
                if (parsedMeta != null) {
                    cache.put(cacheKey, parsedMeta)
                }
                parsedMeta
            } finally {
                tempFile?.delete()
            }
        }
    }

    private fun parsePackageArchive(context: Context, apkPath: String): ApkMetadata? {
        val pm = context.packageManager
        val flags = PackageManager.GET_META_DATA or PackageManager.GET_ACTIVITIES
        val pkgInfo: PackageInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkPath, flags)
            }
        }.getOrNull() ?: return null

        val appInfo = pkgInfo.applicationInfo
        if (appInfo != null) {
            appInfo.sourceDir = apkPath
            appInfo.publicSourceDir = apkPath
        }

        val label = runCatching {
            appInfo?.loadLabel(pm)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull() ?: pkgInfo.packageName ?: File(apkPath).nameWithoutExtension

        val iconBitmap = runCatching {
            appInfo?.loadIcon(pm)?.toImageBitmap(96)
        }.getOrNull()

        val verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }

        val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            appInfo?.minSdkVersion?.takeIf { it > 0 }
        } else null

        val targetSdk = appInfo?.targetSdkVersion?.takeIf { it > 0 }

        return ApkMetadata(
            packageName = pkgInfo.packageName ?: "unknown.package",
            appLabel = label,
            versionName = pkgInfo.versionName,
            versionCode = verCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            iconBitmap = iconBitmap
        )
    }

    /**
     * Checks `REQUEST_INSTALL_PACKAGES` authorization on API 26+ (opening system Unknown App
     * Sources settings if needed) and otherwise launches Android's native `ACTION_VIEW` installer.
     */
    fun launchNativeApkInstaller(
        context: Context,
        uriString: String,
        resolvedShareUri: Uri? = null
    ): ApkInstallResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(settingsIntent)
                ApkInstallResult.PermissionSettingsOpened
            }.getOrElse { err ->
                ApkInstallResult.Failed(err.message ?: "Unable to open Unknown Apps settings")
            }
        }

        val parsed = Uri.parse(uriString)
        val installUri: Uri? = when {
            resolvedShareUri != null && resolvedShareUri.scheme == "content" -> resolvedShareUri
            parsed.scheme == "file" || parsed.scheme == null -> {
                val localFile = parsed.path?.let { File(it) }
                if (localFile == null || !localFile.exists()) {
                    return ApkInstallResult.Failed("APK file does not exist")
                }
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        localFile
                    )
                }.getOrElse {
                    // Stage in cache/apk_install if localFile lies outside direct provider root
                    runCatching {
                        val stageDir = File(context.cacheDir, "apk_install").apply { mkdirs() }
                        val staged = File(stageDir, localFile.name)
                        localFile.inputStream().use { input ->
                            staged.outputStream().use { out -> input.copyTo(out, 128 * 1024) }
                        }
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
                    }.getOrNull()
                }
            }
            parsed.scheme == "content" -> parsed
            else -> null
        }

        if (installUri == null) {
            return ApkInstallResult.Failed("Could not prepare shareable URI for APK")
        }

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(installUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            ApkInstallResult.Launched
        }.getOrElse { err ->
            ApkInstallResult.Failed(err.message ?: "No native package installer available")
        }
    }

    private fun Drawable.toImageBitmap(sizePx: Int): ImageBitmap? {
        if (this is BitmapDrawable && bitmap != null) {
            return bitmap.asImageBitmap()
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        return bmp.asImageBitmap()
    }
}
