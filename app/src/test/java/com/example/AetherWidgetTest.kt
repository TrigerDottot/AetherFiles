package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.appwidget.action.ActionCallback
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AetherDatabase
import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.wcagContrastRatio
import com.example.widget.AetherWidget
import com.example.widget.CloseWidgetFileDetailsAction
import com.example.widget.ConfirmDeleteWidgetFileAction
import com.example.widget.EncryptWidgetFileAction
import com.example.widget.RefreshWidgetAction
import com.example.widget.SelectWidgetFileAction
import com.example.widget.ToggleWidgetDeleteConfirmAction
import com.example.widget.WidgetBitmapRenderer
import com.example.widget.WidgetExtraActionKey
import com.example.widget.WidgetExtraFileUriKey
import com.example.widget.WidgetExtraTabKey
import com.example.widget.resolveWidgetCrystalPalette
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AetherWidgetTest {

    @Test
    fun widgetPaletteFollowsThemeModeAccentPresetsAndCustomOverridesWithContrast() {
        val lightPrefs = WorkspacePreferences(
            themeMode = ThemeMode.LIGHT,
            accentPreset = AccentPreset.EXPRESSIVE_CRYSTAL,
            glassIntensity = GlassIntensity.CRYSTAL
        )
        val lightPalette = resolveWidgetCrystalPalette(lightPrefs, systemDark = true)
        assertFalse(lightPalette.isDark)
        assertTrue(wcagContrastRatio(lightPalette.onSurface, lightPalette.cardSurface.copy(alpha = 1f)) >= 4.5f)
        assertTrue(wcagContrastRatio(lightPalette.onSurfaceVariant, lightPalette.cardSurface.copy(alpha = 1f)) >= 4.5f)

        val darkPrefs = WorkspacePreferences(
            themeMode = ThemeMode.DARK,
            accentPreset = AccentPreset.SLATE_COBALT,
            glassIntensity = GlassIntensity.SUBTLE
        )
        val darkPalette = resolveWidgetCrystalPalette(darkPrefs, systemDark = false)
        assertTrue(darkPalette.isDark)
        assertEquals(GlassIntensity.SUBTLE.fillAlpha, darkPalette.glassFillAlpha, 0.001f)
        assertTrue(wcagContrastRatio(darkPalette.onSurface, darkPalette.cardSurface.copy(alpha = 1f)) >= 4.5f)

        val customPrimaryArgb = 0xFF0EA5E9L
        val customBgArgb = 0xFF0B1120L
        val customCardArgb = 0xFF1E293BL
        val customTextArgb = 0xFFF8FAFC
        val customIconArgb = 0xFF38BDF8L
        val customBorderArgb = 0xFF64748BL
        val customPrefs = WorkspacePreferences(
            themeMode = ThemeMode.LIGHT,
            customBackgroundColor = customBgArgb,
            customCardColor = customCardArgb,
            customPrimaryColor = customPrimaryArgb,
            customTextColor = customTextArgb,
            customIconColor = customIconArgb,
            customBorderColor = customBorderArgb
        )
        val customPalette = resolveWidgetCrystalPalette(customPrefs, systemDark = false, reducedTransparency = true)
        assertTrue(customPalette.isDark)
        assertEquals(Color(customPrimaryArgb), customPalette.primary)
        assertEquals(Color(customBgArgb), customPalette.canvasTop)
        assertEquals(Color(customTextArgb), customPalette.onSurface)
        assertEquals(Color(customIconArgb), customPalette.iconTint)
        assertEquals(0.99f, customPalette.glassFillAlpha, 0.001f)

        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            val canvasColors = AccentPreset.entries.map { preset ->
                val p = resolveWidgetCrystalPalette(
                    WorkspacePreferences(
                        themeMode = mode,
                        accentPreset = preset,
                        glassIntensity = GlassIntensity.CRYSTAL
                    ),
                    systemDark = false
                )
                assertTrue(wcagContrastRatio(p.onSurface, p.cardSurface.copy(alpha = 1f)) >= 4.5f)
                assertTrue(wcagContrastRatio(p.onSurfaceVariant, p.cardSurface.copy(alpha = 1f)) >= 4.5f)
                assertEquals(GlassIntensity.CRYSTAL, p.glassIntensity)
                Triple(p.canvasTop, p.primary, p.causticMint)
            }
            assertEquals(AccentPreset.entries.size, canvasColors.toSet().size)
        }
    }

    @Test
    fun widgetBitmapRendererCapsMemoryAndRendersInlineFilePreviews() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val palette = resolveWidgetCrystalPalette(WorkspacePreferences(), systemDark = false)

        val backdrop = WidgetBitmapRenderer.renderCrystalBackdropBitmap(palette)
        val meter = WidgetBitmapRenderer.renderStorageMeterBitmap(0.62f, palette)
        assertTrue(backdrop.byteCount < WidgetBitmapRenderer.MAX_WIDGET_BITMAP_BYTES)
        assertTrue(meter.byteCount < 32_000)

        val imgFile = File(context.cacheDir, "widget_sample.png")
        val raw = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        raw.eraseColor(AndroidColor.CYAN)
        imgFile.outputStream().use { out -> raw.compress(Bitmap.CompressFormat.PNG, 90, out) }

        val entity = IndexedFileEntity(
            uriString = Uri.fromFile(imgFile).toString(),
            displayName = "widget_sample.png",
            parentPath = "Pictures",
            sourceType = "LOCAL_WORKSPACE",
            sourceId = "internal",
            mimeType = "image/png",
            category = "IMAGES",
            sizeBytes = imgFile.length(),
            lastModified = 1_700_000_000_000L,
            lastAccessedAt = 1_700_000_000_000L,
            sha256Hash = "",
            isEncrypted = false,
            isStarred = false,
            isHiddenOrTemp = false
        )
        val previewBmp = WidgetBitmapRenderer.decodeWidgetPreviewBitmap(context, entity, palette, sizePx = 144)
        assertEquals(144, previewBmp.width)
        assertEquals(144, previewBmp.height)
        assertEquals(Bitmap.Config.RGB_565, previewBmp.config)
        assertTrue(previewBmp.byteCount <= 64 * 1024)

        val encryptedEntity = entity.copy(
            displayName = "secret.aethervault",
            isEncrypted = true,
            category = "VAULT"
        )
        val vaultBmp = WidgetBitmapRenderer.decodeWidgetPreviewBitmap(context, encryptedEntity, palette, sizePx = 144)
        assertNotNull(vaultBmp)
        assertEquals("LOCK", WidgetBitmapRenderer.categoryShortBadge(encryptedEntity))
        assertEquals(360, backdrop.width)
        assertEquals(240, backdrop.height)
        assertEquals(Bitmap.Config.ARGB_8888, backdrop.config)
        assertEquals(144 to 72, WidgetBitmapRenderer.calculateSampledDimension(2000, 1000, 144))
    }

    @Test
    fun widgetCallbacksHaveZeroArgConstructorsAndIntentKeysMatchMainActivity() {
        val callbacks: List<Class<out ActionCallback>> = listOf(
            RefreshWidgetAction::class.java,
            SelectWidgetFileAction::class.java,
            CloseWidgetFileDetailsAction::class.java,
            ToggleWidgetDeleteConfirmAction::class.java,
            ConfirmDeleteWidgetFileAction::class.java,
            EncryptWidgetFileAction::class.java
        )
        callbacks.forEach { clazz ->
            val instance = clazz.getDeclaredConstructor().newInstance()
            assertNotNull(instance)
        }
        assertEquals("extra_tab", WidgetExtraTabKey.name)
        assertEquals("extra_file_uri", WidgetExtraFileUriKey.name)
        assertEquals("extra_action", WidgetExtraActionKey.name)
    }

    @Test
    fun filterRecentFilesRespectsSourceMimeAndLimit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val allFiles = (1..5).map { idx ->
                IndexedFileEntity(
                    uriString = "file:///tmp/item_$idx.pdf",
                    displayName = "item_$idx.pdf",
                    parentPath = if (idx <= 3) "Documents" else "Media",
                    sourceType = "LOCAL_WORKSPACE",
                    sourceId = "internal",
                    mimeType = if (idx <= 3) "application/pdf" else "image/jpeg",
                    category = if (idx <= 3) "DOCUMENTS" else "IMAGES",
                    sizeBytes = 1024L * idx,
                    lastModified = idx.toLong(),
                    lastAccessedAt = idx * 100L,
                    sha256Hash = "",
                    isEncrypted = false,
                    isStarred = false,
                    isHiddenOrTemp = false
                )
            }
            val prefs = WorkspacePreferences(
                widgetFolderSource = "Documents",
                widgetMimeFilter = "DOCUMENTS",
                widgetRecentLimit = 2
            )
            val filtered = AetherWidget.filterRecentFiles(allFiles, prefs)
            assertEquals(2, filtered.size)
            assertEquals("item_3.pdf", filtered[0].displayName)
            assertEquals("item_2.pdf", filtered[1].displayName)
        } finally {
            db.close()
        }
    }
}
