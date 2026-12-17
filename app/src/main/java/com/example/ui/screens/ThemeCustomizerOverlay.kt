package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.ui.lumo.components.Slider
import com.example.ui.lumo.components.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.prefs.CustomColorSlot
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.components.AetherMotion
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.pressScale
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.rememberMorphingCornerShape
import java.util.Locale

private val PaletteSwatches: List<Long> = listOf(
    0xFFE8F3F8L, // Sky Mist
    0xFFCBEAE2L, // Crystal Mint
    0xFFE2DCFAL, // Soft Lavender
    0xFFF7A894L, // Pastel Coral
    0xFF235B67L, // Crystal Teal
    0xFFCA0013L, // Vibrant Red
    0xFF171E19L, // Charcoal
    0xFFF4F7FAL, // Frost White
    0xFFFFFFFFL, // Pure White
    0xFFB7C6C2L, // Gray-Green
    0xFF2B6CB0L, // Cobalt Blue
    0xFF1F6E58L, // Forest Sage
    0xFF6D28D9L, // Deep Violet
    0xFFD97706L, // Amber Gold
    0xFF0F766EL, // Ocean Teal
    0xFF0F172AL, // Midnight Slate
    0xFFE11D48L  // Crimson Rose
)

/**
 * Ad-free live theme customizer overlay with 6-slot ARGB color selection, HSL/hex sliders,
 * curated swatches, and an interactive Expressive Crystal UI preview card.
 */
@Composable
fun ThemeCustomizerOverlay(
    preferences: WorkspacePreferences,
    onSetCustomColor: (CustomColorSlot, Long?) -> Unit,
    onResetAllColors: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var selectedSlot by remember { mutableStateOf(CustomColorSlot.PRIMARY_ACCENT) }
    val glass = LocalLiquidGlass.current
    val iconColor = glass.customIconTint ?: MaterialTheme.colorScheme.primary

    val currentColorForSlot: Color = when (selectedSlot) {
        CustomColorSlot.BACKGROUND -> preferences.customBackgroundColor?.let { Color(it) } ?: MaterialTheme.colorScheme.background
        CustomColorSlot.CARD_SURFACE -> preferences.customCardColor?.let { Color(it) } ?: MaterialTheme.colorScheme.surface
        CustomColorSlot.PRIMARY_ACCENT -> preferences.customPrimaryColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
        CustomColorSlot.TEXT -> preferences.customTextColor?.let { Color(it) } ?: MaterialTheme.colorScheme.onBackground
        CustomColorSlot.ICONS -> preferences.customIconColor?.let { Color(it) } ?: iconColor
        CustomColorSlot.BORDERS -> preferences.customBorderColor?.let { Color(it) } ?: MaterialTheme.colorScheme.outline.copy(alpha = 1f)
    }

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val ringColor = MaterialTheme.colorScheme.primary

    fun Modifier.targetRing(slot: CustomColorSlot, radius: Int = 20): Modifier {
        val active = selectedSlot == slot
        val ringShape = RoundedCornerShape(radius.dp)
        return this
            .clip(ringShape)
            .border(
                width = if (active) 2.5.dp else 0.dp,
                color = if (active) ringColor else Color.Transparent,
                shape = ringShape
            )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(CrystalMotion.effectsFloatSpec(glass.reducedMotion)) +
            scaleIn(
                initialScale = 0.94f,
                animationSpec = CrystalMotion.windowScaleSpring(glass.reducedMotion)
            ),
        exit = fadeOut(CrystalMotion.effectsFloatSpec(glass.reducedMotion))
    ) {
        LiquidGlassBackground(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { selectedSlot = CustomColorSlot.BACKGROUND }
                .testTag("theme_customizer_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                // Interactive Live Replica of the Starting Page (Files Workspace UI)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Replica
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .targetRing(CustomColorSlot.TEXT, radius = 16)
                                .clickable { selectedSlot = CustomColorSlot.TEXT }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "All Indexed",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Tap any item below to recolor it live",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .targetRing(CustomColorSlot.ICONS, radius = 18)
                                .clickable { selectedSlot = CustomColorSlot.ICONS }
                                .padding(6.dp)
                        ) {
                            Icon(Icons.Filled.GridView, contentDescription = "Layout Icon", tint = iconColor)
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh Icon", tint = iconColor)
                        }
                    }

                    // Search Bar Replica (Borders & Text)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .targetRing(CustomColorSlot.BORDERS, radius = 24)
                            .background(glass.glassSurface)
                            .clickable { selectedSlot = CustomColorSlot.BORDERS }
                            .border(1.5.dp, glass.glassBorder, RoundedCornerShape(24.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "Search icon",
                            tint = iconColor,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable { selectedSlot = CustomColorSlot.ICONS }
                        )
                        Text(
                            text = "Tap border to style outlines & hairlines",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedSlot = CustomColorSlot.TEXT }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    // Starting Page Storage Glass Card Replica
                    HeroGlassCard(
                        shape = RoundedCornerShape(CrystalRadii.featureCard),
                        cornerRadiusHint = CrystalRadii.featureCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .targetRing(CustomColorSlot.CARD_SURFACE, radius = 28),
                        onClick = { selectedSlot = CustomColorSlot.CARD_SURFACE }
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedSlot = CustomColorSlot.TEXT }
                                        .padding(2.dp)
                                ) {
                                    Text(
                                        text = "Device Storage",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Balanced Glass Surface",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .targetRing(CustomColorSlot.PRIMARY_ACCENT)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { selectedSlot = CustomColorSlot.PRIMARY_ACCENT }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Accent",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { 0.66f },
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { selectedSlot = CustomColorSlot.PRIMARY_ACCENT }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { selectedSlot = CustomColorSlot.ICONS }
                                        .padding(4.dp)
                                ) {
                                    Icon(Icons.Filled.Folder, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
                                    Icon(Icons.Filled.Image, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
                                    Icon(Icons.Filled.Description, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
                                }
                                PrimaryCtaButton(
                                    onClick = { selectedSlot = CustomColorSlot.PRIMARY_ACCENT },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    modifier = Modifier.targetRing(CustomColorSlot.PRIMARY_ACCENT)
                                ) {
                                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Primary CTA")
                                }
                            }
                        }
                    }

                    // Sample File Row Replica
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .targetRing(CustomColorSlot.CARD_SURFACE, radius = 24),
                        onClick = { selectedSlot = CustomColorSlot.CARD_SURFACE }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .targetRing(CustomColorSlot.ICONS, radius = 14)
                                    .background(iconColor.copy(alpha = 0.14f))
                                    .clickable { selectedSlot = CustomColorSlot.ICONS },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null, tint = iconColor)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .targetRing(CustomColorSlot.TEXT, radius = 12)
                                    .clickable { selectedSlot = CustomColorSlot.TEXT }
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "Quarterly_Brief.docx",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "2.4 MB / Documents",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { selectedSlot = CustomColorSlot.ICONS }
                                    .padding(6.dp)
                            )
                        }
                    }

                    // Bottom Navbar Replica
                    GlassCard(
                        shape = RoundedCornerShape(26.dp),
                        elevated = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .targetRing(CustomColorSlot.CARD_SURFACE, radius = 26),
                        onClick = { selectedSlot = CustomColorSlot.CARD_SURFACE }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                Icons.Filled.Analytics to "Dashboard",
                                Icons.Filled.CloudSync to "Connect",
                                Icons.Filled.Folder to "Files",
                                Icons.Filled.Lock to "Vault",
                                Icons.Filled.Tune to "Studio"
                            ).forEachIndexed { idx, (navIcon, label) ->
                                val isCenter = idx == 2
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            selectedSlot = if (isCenter) CustomColorSlot.PRIMARY_ACCENT else CustomColorSlot.ICONS
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = navIcon,
                                        contentDescription = label,
                                        tint = if (isCenter) MaterialTheme.colorScheme.primary else iconColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isCenter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Interactive Color Picker Studio Sheet
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 10.dp,
                    shadowElevation = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = glass.glassBorder,
                            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Editing ${selectedSlot.label}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = selectedSlot.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                val argbInt = currentColorForSlot.toArgb()
                                val hexStr = String.format(Locale.US, "#%06X", argbInt and 0xFFFFFF)
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(currentColorForSlot)
                                        .border(1.dp, glass.glassBorder, CircleShape)
                                )
                                Text(
                                    text = hexStr,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // Component Target Selector Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CustomColorSlot.entries.forEach { slot ->
                                val isSelected = selectedSlot == slot
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedSlot = slot },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = glass.pillContainer,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = glass.pillBorder,
                                        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
                                    ),
                                    shape = rememberMorphingCornerShape(isSelected),
                                    label = { Text(slot.label, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("color_slot_${slot.name}")
                                )
                            }
                        }

                        // Palette Swatches
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PaletteSwatches.forEach { swatchHex ->
                                val swatchColor = Color(swatchHex)
                                val isCurrent = (swatchHex and 0xFFFFFFL) == (currentColorForSlot.toArgb().toLong() and 0xFFFFFFL)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onSetCustomColor(selectedSlot, swatchHex) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .pressScale()
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (isCurrent) 2.5.dp else 1.dp,
                                                color = if (isCurrent) MaterialTheme.colorScheme.primary else glass.glassBorder,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isCurrent) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = "Selected color",
                                                tint = if (swatchHex in setOf(
                                                        0xFFFFFFFFL,
                                                        0xFFF4F7FAL,
                                                        0xFFB7C6C2L,
                                                        0xFFE8F3F8L,
                                                        0xFFCBEAE2L,
                                                        0xFFE2DCFAL,
                                                        0xFFF7A894L
                                                    )
                                                ) {
                                                    Color.Black
                                                } else {
                                                    Color.White
                                                },
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Fine RGB Sliders
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            RgbChannelSlider(
                                label = "R",
                                value = currentColorForSlot.red,
                                trackColor = Color(0xFFE11D48),
                                onChange = { r ->
                                    val updated = Color(r, currentColorForSlot.green, currentColorForSlot.blue, 1f)
                                    onSetCustomColor(selectedSlot, updated.toArgb().toLong() and 0xFFFFFFFFL)
                                }
                            )
                            RgbChannelSlider(
                                label = "G",
                                value = currentColorForSlot.green,
                                trackColor = Color(0xFF10B981),
                                onChange = { g ->
                                    val updated = Color(currentColorForSlot.red, g, currentColorForSlot.blue, 1f)
                                    onSetCustomColor(selectedSlot, updated.toArgb().toLong() and 0xFFFFFFFFL)
                                }
                            )
                            RgbChannelSlider(
                                label = "B",
                                value = currentColorForSlot.blue,
                                trackColor = Color(0xFF2563EB),
                                onChange = { b ->
                                    val updated = Color(currentColorForSlot.red, currentColorForSlot.green, b, 1f)
                                    onSetCustomColor(selectedSlot, updated.toArgb().toLong() and 0xFFFFFFFFL)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { onSetCustomColor(selectedSlot, null) }) {
                                    Text("Reset Slot")
                                }
                                if (preferences.hasCustomColors) {
                                    TextButton(onClick = onResetAllColors) {
                                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reset All")
                                    }
                                }
                            }
                            PrimaryCtaButton(
                                onClick = onDismiss,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("customizer_done_btn")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Done")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RgbChannelSlider(
    label: String,
    value: Float,
    trackColor: Color,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = trackColor,
            modifier = Modifier.width(16.dp)
        )
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            colors = SliderDefaults.colors(
                thumbColor = trackColor,
                activeTrackColor = trackColor,
                inactiveTrackColor = trackColor.copy(alpha = 0.22f)
            ),
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
        )
        Text(
            text = "${(value * 255).toInt().coerceIn(0, 255)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(28.dp)
        )
    }
}
