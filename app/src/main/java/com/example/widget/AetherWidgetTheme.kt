package com.example.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.example.data.db.IndexedFileEntity
import com.example.data.mime.ApkMetadataHelper
import com.example.data.mime.FileCategory
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.CatArchives
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocuments
import com.example.ui.theme.CatImages
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVault
import com.example.ui.theme.CatVideo
import com.example.ui.theme.CrystalInk
import com.example.ui.theme.CrystalMint
import com.example.ui.theme.CustomThemeOverrides
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolvePresetVisualPalette
import com.example.ui.theme.wcagContrastRatio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

/**
 * Resolved Expressive Crystal color palette for the Glance home-screen widget, synchronized
 * with the user's [WorkspacePreferences] (`themeMode`, `accentPreset`, `glassIntensity`,
 * and 6-slot `custom*Color` overrides).
 */
data class WidgetCrystalPalette(
    val isDark: Boolean,
    val canvasTop: Color,
    val canvasMid: Color,
    val canvasBottom: Color,
    val causticMint: Color,
    val causticLavender: Color,
    val causticCoral: Color,
    val cardSurface: Color,
    val cardElevated: Color,
    val pillSurface: Color,
    val borderHighlight: Color,
    val borderHairline: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val iconTint: Color,
    val dangerBg: Color,
    val dangerText: Color,
    val successText: Color,
    val glassFillAlpha: Float,
    val reducedTransparency: Boolean,
    val glassIntensity: GlassIntensity = GlassIntensity.CRYSTAL
)

fun isWidgetSystemDark(context: Context): Boolean {
    val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return nightMask == Configuration.UI_MODE_NIGHT_YES
}

fun isWidgetReducedTransparency(context: Context): Boolean {
    return runCatching {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val highTextContrast = runCatching {
            Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
        }.getOrDefault(false)
        highTextContrast || (am?.isEnabled == true && am.isTouchExplorationEnabled)
    }.getOrDefault(false)
}

private fun ensureTextContrast(preferred: Color, background: Color, fallbackDark: Color = CrystalInk, fallbackLight: Color = PureWhite): Color {
    if (wcagContrastRatio(preferred, background) >= 4.5f) return preferred
    return if (wcagContrastRatio(fallbackDark, background) >= wcagContrastRatio(fallbackLight, background)) {
        fallbackDark
    } else {
        fallbackLight
    }
}

/**
 * Maps live app preferences into a high-contrast Expressive Crystal widget palette using the same
 * calibrated preset & caustic spectrum as the main Compose application.
 */
fun resolveWidgetCrystalPalette(
    prefs: WorkspacePreferences,
    systemDark: Boolean,
    reducedTransparency: Boolean = false
): WidgetCrystalPalette {
    val baseDark = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val customOverrides = CustomThemeOverrides(
        backgroundColor = prefs.customBackgroundColor?.let { Color(it) },
        cardColor = prefs.customCardColor?.let { Color(it) },
        primaryColor = prefs.customPrimaryColor?.let { Color(it) },
        textColor = prefs.customTextColor?.let { Color(it) },
        iconColor = prefs.customIconColor?.let { Color(it) },
        borderColor = prefs.customBorderColor?.let { Color(it) }
    )
    val resolved = resolvePresetVisualPalette(
        accentPreset = prefs.accentPreset,
        darkTheme = baseDark,
        customOverrides = customOverrides
    )
    val effectiveDark = resolved.isDark

    val baseCard = resolved.surfaceBase
    val baseElevated = resolved.elevatedSurface
    val fillAlpha = if (reducedTransparency) 0.99f else prefs.glassIntensity.fillAlpha
    val cardAlpha = if (reducedTransparency) 1f else (fillAlpha + 0.16f).coerceAtMost(0.94f)
    val pillAlpha = if (reducedTransparency) 0.98f else if (effectiveDark) 0.78f else 0.86f

    val cardSurface = baseCard.copy(alpha = fillAlpha)
    val cardElevated = baseElevated.copy(alpha = cardAlpha)
    val pillSurface = baseElevated.copy(alpha = pillAlpha)

    val onSurface = ensureTextContrast(resolved.onSurface, baseCard.copy(alpha = 1f))
    val onSurfaceVariant = ensureTextContrast(resolved.onSurfaceVariant.copy(alpha = 1f), baseCard.copy(alpha = 1f))

    val borderHighlight = if (effectiveDark) Color.White.copy(alpha = 0.28f) else PureWhite.copy(alpha = 0.94f)
    val borderHairline = resolved.hairline.copy(
        alpha = if (reducedTransparency) 0.74f else prefs.glassIntensity.borderAlpha
    )

    val causticPrimary = resolved.causticPrimary.copy(alpha = if (effectiveDark) 0.28f else 0.56f)
    val causticSecondary = resolved.causticSecondary.copy(alpha = if (effectiveDark) 0.22f else 0.46f)
    val causticTertiary = resolved.causticTertiary.copy(alpha = if (effectiveDark) 0.18f else 0.34f)

    val dangerBg = if (effectiveDark) Color(0xFF542028) else Color(0xFFFDE8EA)
    val dangerText = if (effectiveDark) Color(0xFFFFB4AB) else StatusError
    val successText = if (effectiveDark) CrystalMint else StatusSuccess

    return WidgetCrystalPalette(
        isDark = effectiveDark,
        canvasTop = resolved.canvasTop,
        canvasMid = resolved.canvasMid,
        canvasBottom = resolved.canvasBottom,
        causticMint = causticPrimary,
        causticLavender = causticSecondary,
        causticCoral = causticTertiary,
        cardSurface = cardSurface,
        cardElevated = cardElevated,
        pillSurface = pillSurface,
        borderHighlight = borderHighlight,
        borderHairline = borderHairline,
        primary = resolved.primary,
        onPrimary = resolved.onPrimary,
        primaryContainer = resolved.primaryContainer,
        onPrimaryContainer = resolved.onPrimaryContainer,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        iconTint = customOverrides.iconColor ?: resolved.primary,
        dangerBg = dangerBg,
        dangerText = dangerText,
        successText = successText,
        glassFillAlpha = fillAlpha,
        reducedTransparency = reducedTransparency,
        glassIntensity = prefs.glassIntensity
    )
}

/**
 * Generates bounded, memory-safe Expressive Crystal bitmaps for Glance `RemoteViews` surfaces
 * (backdrop glass canvas, storage progress meter, and downsampled inline file previews).
 */
object WidgetBitmapRenderer {
    const val MAX_WIDGET_BITMAP_BYTES = 1_500_000

    fun calculateSampledDimension(srcW: Int, srcH: Int, maxDim: Int): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0 || maxDim <= 0) return maxDim.coerceAtLeast(1) to maxDim.coerceAtLeast(1)
        val longest = maxOf(srcW, srcH)
        if (longest <= maxDim) return srcW to srcH
        val scale = maxDim.toFloat() / longest.toFloat()
        return (srcW * scale).toInt().coerceAtLeast(1) to (srcH * scale).toInt().coerceAtLeast(1)
    }

    fun renderCrystalBackdropBitmap(
        palette: WidgetCrystalPalette,
        widthPx: Int = 360,
        heightPx: Int = 240
    ): Bitmap {
        val w = widthPx.coerceIn(120, 400)
        val h = heightPx.coerceIn(80, 280)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val radius = min(w, h) * 0.14f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    palette.canvasTop.toArgb(),
                    palette.canvasMid.toArgb(),
                    palette.canvasBottom.toArgb()
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        if (!palette.reducedTransparency) {
            val causticBoost = when (palette.glassIntensity) {
                GlassIntensity.CRYSTAL -> 1.0f
                GlassIntensity.FROSTED -> 0.72f
                GlassIntensity.SUBTLE -> 0.85f
            }
            val mintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.84f, h * 0.16f, w * 0.66f,
                    intArrayOf(
                        palette.causticMint.copy(alpha = (palette.causticMint.alpha * causticBoost).coerceAtMost(0.75f)).toArgb(),
                        android.graphics.Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, mintPaint)

            val lavPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.16f, h * 0.86f, w * 0.62f,
                    intArrayOf(
                        palette.causticLavender.copy(alpha = (palette.causticLavender.alpha * causticBoost).coerceAtMost(0.70f)).toArgb(),
                        android.graphics.Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, lavPaint)

            val coralPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.76f, h * 0.82f, w * 0.56f,
                    intArrayOf(
                        palette.causticCoral.copy(alpha = (palette.causticCoral.alpha * causticBoost).coerceAtMost(0.60f)).toArgb(),
                        android.graphics.Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, coralPaint)
        }

        // Optical glass veil: Crystal stays optically luminous; Frosted adds denser milky diffusion
        val veilAlpha = if (palette.reducedTransparency) {
            0.96f
        } else {
            when (palette.glassIntensity) {
                GlassIntensity.CRYSTAL -> (palette.glassFillAlpha * 0.60f).coerceIn(0.16f, 0.42f)
                GlassIntensity.FROSTED -> (palette.glassFillAlpha * 0.78f).coerceIn(0.42f, 0.88f)
                GlassIntensity.SUBTLE -> (palette.glassFillAlpha * 0.52f).coerceIn(0.20f, 0.58f)
            }
        }
        val frostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardSurface.copy(alpha = veilAlpha).toArgb()
        }
        canvas.drawRoundRect(rect, radius, radius, frostPaint)

        // Luminous top specular highlight scaled by refraction strength
        if (!palette.reducedTransparency) {
            val specularBoost = palette.glassIntensity.refractionStrength
            val sheenAlpha = (if (palette.isDark) 0.14f else 0.44f) * (0.6f + 0.45f * specularBoost)
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.44f,
                    intArrayOf(
                        palette.borderHighlight.copy(alpha = sheenAlpha.coerceAtMost(0.75f)).toArgb(),
                        android.graphics.Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, sheenPaint)
        }

        // Specular bevel + chromatic caustic rim border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (palette.glassIntensity == GlassIntensity.CRYSTAL) 2.5f else 2.0f
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    palette.borderHighlight.toArgb(),
                    palette.borderHairline.toArgb(),
                    palette.causticMint.copy(alpha = if (palette.isDark) 0.34f else 0.56f).toArgb()
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        val borderRect = RectF(1.25f, 1.25f, w - 1.25f, h - 1.25f)
        canvas.drawRoundRect(borderRect, radius, radius, borderPaint)

        return bmp
    }

    fun renderStorageMeterBitmap(
        usedRatio: Float,
        palette: WidgetCrystalPalette,
        widthPx: Int = 220,
        heightPx: Int = 12
    ): Bitmap {
        val w = widthPx.coerceIn(80, 320)
        val h = heightPx.coerceIn(8, 24)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val radius = h / 2f
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface.copy(alpha = if (palette.isDark) 0.14f else 0.10f).toArgb()
        }
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, trackPaint)

        val clamped = usedRatio.coerceIn(0.04f, 1f)
        val fillW = (w * clamped).coerceAtLeast(h.toFloat())
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, fillW, 0f,
                palette.primary.toArgb(),
                lerp(palette.primary, palette.causticMint.copy(alpha = 1f), 0.35f).toArgb(),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(0f, 0f, fillW, h.toFloat()), radius, radius, fillPaint)
        return bmp
    }

    suspend fun decodeWidgetPreviewBitmap(
        context: Context,
        file: IndexedFileEntity,
        palette: WidgetCrystalPalette,
        sizePx: Int = 144
    ): Bitmap = withContext(Dispatchers.IO) {
        val target = sizePx.coerceIn(72, 160)
        val uri = runCatching { Uri.parse(file.uriString) }.getOrNull()
        val mime = file.mimeType.lowercase()

        val rawBitmap: Bitmap? = when {
            file.isEncrypted -> null // Never leak encrypted thumbnails on home screen
            uri != null && ApkMetadataHelper.isApkFile(file.mimeType, file.displayName) -> {
                runCatching {
                    ApkMetadataHelper.loadApkMetadata(context, file.uriString, file.sizeBytes, file.lastModified)
                        ?.iconBitmap
                        ?.asAndroidBitmap()
                }.getOrNull()
            }
            uri != null && mime.startsWith("image/") -> decodeSampledImage(context, uri, target, target)
            uri != null && mime.startsWith("video/") -> decodeVideoFrame(context, uri, target, target)
            uri != null && mime.startsWith("audio/") -> decodeAudioArt(context, uri, target, target)
            uri != null && (mime == "application/pdf" || file.displayName.endsWith(".pdf", true)) ->
                decodePdfThumb(context, uri, target, target)
            else -> null
        }

        if (rawBitmap != null) {
            framePreviewBitmap(rawBitmap, target, palette, isVideo = mime.startsWith("video/"))
        } else {
            renderCategoryEmblemBitmap(file, palette, target)
        }
    }

    private fun framePreviewBitmap(
        src: Bitmap,
        target: Int,
        palette: WidgetCrystalPalette,
        isVideo: Boolean
    ): Bitmap {
        val out = Bitmap.createBitmap(target, target, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)
        canvas.drawColor(palette.cardElevated.copy(alpha = 1f).toArgb())

        val srcW = src.width.coerceAtLeast(1)
        val srcH = src.height.coerceAtLeast(1)
        val scale = maxOf(target.toFloat() / srcW, target.toFloat() / srcH)
        val drawW = srcW * scale
        val drawH = srcH * scale
        val left = (target - drawW) / 2f
        val top = (target - drawH) / 2f

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), imgPaint)

        if (isVideo) {
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(170, 15, 24, 28)
            }
            val cx = target / 2f
            val cy = target / 2f
            val r = target * 0.19f
            canvas.drawCircle(cx, cy, r, badgePaint)
            val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
            val path = android.graphics.Path().apply {
                moveTo(cx - r * 0.28f, cy - r * 0.42f)
                lineTo(cx + r * 0.48f, cy)
                lineTo(cx - r * 0.28f, cy + r * 0.42f)
                close()
            }
            canvas.drawPath(path, triPaint)
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = palette.borderHairline.toArgb()
        }
        canvas.drawRect(1.5f, 1.5f, target - 1.5f, target - 1.5f, borderPaint)
        return out
    }

    fun renderCategoryEmblemBitmap(
        file: IndexedFileEntity,
        palette: WidgetCrystalPalette,
        sizePx: Int = 144
    ): Bitmap {
        val target = sizePx.coerceIn(72, 160)
        val out = Bitmap.createBitmap(target, target, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)
        val accent = categoryAccentColor(file)
        val bgBase = lerp(palette.cardElevated.copy(alpha = 1f), accent, if (palette.isDark) 0.28f else 0.16f)
        val bgBottom = lerp(palette.canvasBottom, accent, if (palette.isDark) 0.18f else 0.24f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, target.toFloat(), target.toFloat(),
                bgBase.toArgb(), bgBottom.toArgb(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, target.toFloat(), target.toFloat(), bgPaint)

        // Accent circle badge
        val cx = target / 2f
        val cy = target * 0.44f
        val r = target * 0.23f
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent.copy(alpha = if (palette.isDark) 0.34f else 0.18f).toArgb()
        }
        canvas.drawCircle(cx, cy, r, circlePaint)

        val label = categoryShortBadge(file)
        val textColor = ensureTextContrast(accent, bgBase)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor.toArgb()
            textAlign = Paint.Align.CENTER
            textSize = target * 0.20f
            isFakeBoldText = true
        }
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, textY, textPaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant.toArgb()
            textAlign = Paint.Align.CENTER
            textSize = target * 0.115f
        }
        val extLabel = file.displayName.substringAfterLast('.', "").uppercase().take(5)
            .ifBlank { if (file.isEncrypted) "VAULT" else "FILE" }
        canvas.drawText(extLabel, cx, target * 0.84f, subPaint)
        return out
    }

    fun categoryAccentColor(file: IndexedFileEntity): Color {
        if (file.isEncrypted) return CatVault
        return when (runCatching { FileCategory.valueOf(file.category) }.getOrDefault(FileCategory.OTHER)) {
            FileCategory.DOCUMENTS -> CatDocuments
            FileCategory.IMAGES -> CatImages
            FileCategory.VIDEO -> CatVideo
            FileCategory.AUDIO -> CatAudio
            FileCategory.ARCHIVES -> CatArchives
            FileCategory.CODE -> CatDocuments
            FileCategory.VAULT -> CatVault
            FileCategory.OTHER -> CatOther
        }
    }

    fun categoryShortBadge(file: IndexedFileEntity): String {
        if (file.isEncrypted) return "LOCK"
        val mime = file.mimeType.lowercase()
        val name = file.displayName.lowercase()
        return when {
            ApkMetadataHelper.isApkFile(file.mimeType, file.displayName) -> "APK"
            mime == "application/pdf" || name.endsWith(".pdf") -> "PDF"
            mime.startsWith("image/") -> "IMG"
            mime.startsWith("video/") -> "VID"
            mime.startsWith("audio/") -> "AUD"
            file.category == FileCategory.ARCHIVES.name -> "ZIP"
            file.category == FileCategory.CODE.name -> "CODE"
            file.category == FileCategory.DOCUMENTS.name -> "DOC"
            else -> "FILE"
        }
    }

    private fun decodeSampledImage(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var inSampleSize = 1
            if (bounds.outHeight > reqH || bounds.outWidth > reqW) {
                val halfH = bounds.outHeight / 2
                val halfW = bounds.outWidth / 2
                while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                    inSampleSize *= 2
                }
            }
            val opts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    private fun decodeVideoFrame(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (uri.scheme == "file") retriever.setDataSource(uri.path)
            else retriever.setDataSource(context, uri)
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

    private fun decodeAudioArt(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (uri.scheme == "file") retriever.setDataSource(uri.path)
            else retriever.setDataSource(context, uri)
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

    private fun decodePdfThumb(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = if (uri.scheme == "file") {
                uri.path?.let { ParcelFileDescriptor.open(File(it), ParcelFileDescriptor.MODE_READ_ONLY) }
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")
            } ?: return null
            renderer = PdfRenderer(pfd)
            if (renderer.pageCount <= 0) return null
            val page = renderer.openPage(0)
            val bmp = Bitmap.createBitmap(reqW, reqH, Bitmap.Config.RGB_565)
            Canvas(bmp).drawColor(android.graphics.Color.WHITE)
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

    private fun openStream(context: Context, uri: Uri) = if (uri.scheme == "file") {
        uri.path?.let { File(it).inputStream() }
    } else {
        context.contentResolver.openInputStream(uri)
    }
}
