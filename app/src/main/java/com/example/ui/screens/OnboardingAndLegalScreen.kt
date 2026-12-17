package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import com.example.ads.AdsConsentUiState
import com.example.data.prefs.CURRENT_LEGAL_VERSION
import com.example.ui.components.AetherBrandBadge
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalLiquidGlass
import kotlinx.coroutines.launch

private data class WelcomeSlide(
    val badgeLabel: String,
    val title: String,
    val summary: String,
    val highlights: List<String>,
    val icon: ImageVector
)

private val WelcomeSlides = listOf(
    WelcomeSlide(
        badgeLabel = "Workspace",
        title = "Meet AetherFiles",
        summary = "Your local-first, Liquid Glass file manager built for speed, clarity, and complete ownership of your storage.",
        highlights = listOf(
            "Browse Internal Memory, Workspace, SD Cards, and USB OTG drives in List or Glass Grid view.",
            "Quick-jump fast scroller, smart tags, duplicate detector, and ZIP / RAR extraction.",
            "Zero private telemetry servers — your file index stays 100% on your device."
        ),
        icon = Icons.Filled.FolderOpen
    ),
    WelcomeSlide(
        badgeLabel = "Encrypted Vault",
        title = "Zero-Knowledge Vault & Safe Sharing",
        summary = "Encrypt files with hardware-backed AES-256-GCM keys, PIN-wrapped Vault DEKs, and plausible-deniability Decoy mode.",
        highlights = listOf(
            "Screenshot & screen-recording blocker (FLAG_SECURE) plus configurable auto-lock timer.",
            "Share Vault items cleanly: choose a temporary readable copy, .aethervault, or AES-256 .zip.",
            "Built-in decoder unlocks received .aethervault and encrypted .zip files right inside the app."
        ),
        icon = Icons.Filled.Lock
    ),
    WelcomeSlide(
        badgeLabel = "Connect",
        title = "Plug-n-Play LAN E2EE, SFTP/WebDAV & DLNA",
        summary = "Send files across Wi-Fi with zero manual PIN typing, mount encrypted SFTP or WebDAV storage, or stream media to Smart TVs.",
        highlights = listOf(
            "LAN E2EE uses ephemeral ECDH P-256 keys: pair with a 4-digit Match Code or scan a QR code.",
            "Pre-upload E2EE optionally seals files locally into .aethervault before WebDAV or SFTP transfer.",
            "DLNA UPnP server streams local video, music, and photos to Smart TVs on the same Wi-Fi."
        ),
        icon = Icons.Filled.WifiTethering
    )
)

enum class LegalTab(val label: String) {
    EULA("EULA"),
    PRIVACY("Privacy"),
    ADS("Ads & Consent")
}

/**
 * Interactive 4-page onboarding pager introducing Workspace, Encrypted Vault, and LAN/SFTP/DLNA,
 * paired with a versioned EULA, Privacy Policy, and Google UMP advertising consent gate.
 */
@Composable
fun OnboardingAndLegalScreen(
    isReplayOnly: Boolean,
    alreadyAcceptedLegal: Boolean,
    adsConsentState: AdsConsentUiState,
    onManageAdPrivacy: () -> Unit,
    onAcceptAndEnter: () -> Unit,
    onDismissReplay: (() -> Unit)? = null
) {
    val totalPages = WelcomeSlides.size + 1
    val pagerState = rememberPagerState(pageCount = { totalPages })
    val scope = rememberCoroutineScope()
    var agreedToTerms by remember(alreadyAcceptedLegal) { mutableStateOf(alreadyAcceptedLegal) }

    LiquidGlassBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("onboarding_legal_screen"),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AetherBrandBadge(size = 36.dp)
                    Text(
                        text = "AetherFiles",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (isReplayOnly && onDismissReplay != null) {
                    TextButton(onClick = onDismissReplay) {
                        Text("Close")
                    }
                } else if (pagerState.currentPage < WelcomeSlides.size) {
                    TextButton(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(WelcomeSlides.size) }
                        },
                        modifier = Modifier.testTag("skip_to_legal_btn")
                    ) {
                        Text("Skip to Terms")
                    }
                }
            }

            val glass = LocalLiquidGlass.current

            // Pager Content with launcher-style scrubbable depth/scale/parallax
            HorizontalPager(
                state = pagerState,
                pageSpacing = 12.dp,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!glass.reducedMotion) {
                                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(-1f, 1f)
                                val absOffset = abs(pageOffset)
                                val scale = 1f - (absOffset * 0.08f)
                                scaleX = scale
                                scaleY = scale
                                alpha = (1f - absOffset * 0.36f).coerceIn(0.60f, 1f)
                                translationX = pageOffset * size.width * 0.06f
                            }
                        }
                ) {
                    if (page < WelcomeSlides.size) {
                        WelcomeSlideCard(slide = WelcomeSlides[page])
                    } else {
                        LegalAgreementPage(
                            agreedToTerms = agreedToTerms,
                            onAgreedChange = { agreedToTerms = it },
                            adsConsentState = adsConsentState,
                            onManageAdPrivacy = onManageAdPrivacy
                        )
                    }
                }
            }

            // Bottom Pager Dots + Navigation CTA
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(totalPages) { idx ->
                        val active = pagerState.currentPage == idx
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 8.dp,
                            animationSpec = if (glass.reducedMotion) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "onboarding_dot_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (pagerState.currentPage > 0) {
                        SecondaryOutlineButton(
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            },
                            modifier = Modifier.weight(0.42f)
                        ) {
                            Text("Back")
                        }
                    }

                    if (pagerState.currentPage < WelcomeSlides.size) {
                        PrimaryCtaButton(
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("onboarding_next_btn")
                        ) {
                            Text(
                                if (pagerState.currentPage == WelcomeSlides.lastIndex) {
                                    "Review Legal & Ad Terms"
                                } else {
                                    "Continue"
                                }
                            )
                        }
                    } else {
                        PrimaryCtaButton(
                            onClick = onAcceptAndEnter,
                            enabled = agreedToTerms,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("accept_legal_enter_btn")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isReplayOnly) "Done & Return" else "Accept & Enter Workspace")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeSlideCard(slide: WelcomeSlide) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        ContentSurfaceCard(
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = slide.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column {
                        Text(
                            text = slide.badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = slide.title,
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }

                Text(
                    text = slide.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    slide.highlights.forEach { bullet ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Text(
                                text = bullet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegalAgreementPage(
    agreedToTerms: Boolean,
    onAgreedChange: (Boolean) -> Unit,
    adsConsentState: AdsConsentUiState,
    onManageAdPrivacy: () -> Unit
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val selectedTab = LegalTab.entries[selectedTabIndex]

    ContentSurfaceCard(
        shape = RoundedCornerShape(32.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Legal, EULA & Advertising Terms", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Agreement v$CURRENT_LEGAL_VERSION — Review before entering",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LegalTab.entries.forEachIndexed { idx, tab ->
                    FilterChip(
                        selected = selectedTabIndex == idx,
                        onClick = { selectedTabIndex = idx },
                        label = { Text(tab.label, maxLines = 1) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LegalDocumentContent(
                    tab = selectedTab,
                    adsConsentState = adsConsentState,
                    onManageAdPrivacy = onManageAdPrivacy
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onAgreedChange(!agreedToTerms) }
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = agreedToTerms,
                    onCheckedChange = onAgreedChange,
                    modifier = Modifier.testTag("legal_accept_checkbox")
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "I have read and agree to the EULA, Privacy Policy, and Advertising Consent terms.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun LegalDocumentContent(
    tab: LegalTab,
    adsConsentState: AdsConsentUiState,
    onManageAdPrivacy: () -> Unit
) {
    when (tab) {
        LegalTab.EULA -> {
            LegalClause("1. End-User License & Ownership", "AetherFiles grants you a personal, non-exclusive, revocable license to use the application. You retain full ownership of every file, folder, Vault archive, and media asset you manage.")
            LegalClause("2. Zero-Knowledge Vault Key Notice", "Vault PINs, Decoy PINs, Remote E2EE passphrases, and portable .aethervault / AES-256 .zip passwords never leave your device. AetherFiles cannot recover forgotten PINs or decrypt locked containers without your secret.")
            LegalClause("3. User Responsibility for Transfers & DLNA", "You are solely responsible for verifying recipients during LAN E2EE transfers and understanding that DLNA/UPnP streams media unencrypted over your local Wi-Fi network for Smart TV compatibility.")
            LegalClause("4. Warranty & Liability Limitation", "AetherFiles is provided on an 'AS IS' basis without implied warranties. Always keep backups of irreplaceable files before deleting, moving, deduplicating, or defragmenting storage.")
        }

        LegalTab.PRIVACY -> {
            LegalClause("1. Local-First Processing", "All file indexing, metadata extraction, thumbnails, tag databases, and encryption operations run locally on your Android device. AetherFiles maintains no private cloud analytics database.")
            LegalClause("2. Least-Privilege Permissions", "Camera access is requested only if you open the LAN QR Scanner. Notification access is requested only for foreground DLNA/transfer alerts. All Files Access is optional and user-controlled.")
            LegalClause("3. Direct SFTP & WebDAV Connections", "When you configure SFTP or WebDAV mounts, credentials are sealed in Android Keystore and transmitted directly to the server endpoints you specify.")
        }

        LegalTab.ADS -> {
            LegalClause("1. Advertising Model & Ad-Free Safety Zones", "Free access to AetherFiles is supported by Google Mobile Ads banners and native cards shown in general browsing views (Files, Dashboard, Connect). Zero ads ever appear inside the Encrypted Vault, File Previews, Share Sheet, or Theme Studio.")
            LegalClause("2. Consent Management (UMP)", "Where required by regional privacy laws (GDPR, EEA, UK, or US state frameworks), Google User Messaging Platform (UMP) collects your personalized vs. non-personalized advertising choices. Status: ${adsConsentState.consentStatusLabel}.")
            LegalClause("3. Changing Your Choice", "You can revisit your ad consent choice anytime from Studio -> Legal, EULA & Ad Terms.")
            SecondaryOutlineButton(
                onClick = onManageAdPrivacy,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.testTag("legal_ump_manage_btn")
            ) {
                Icon(Icons.Filled.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Google Ad Privacy Form")
            }
        }
    }
}

@Composable
private fun LegalClause(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = heading, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(text = body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun LegalAndAdAgreementDialog(
    acceptedVersion: Int,
    acceptedAtEpochMs: Long,
    adsConsentState: AdsConsentUiState,
    onManageAdPrivacy: () -> Unit,
    onReplayWelcomeTour: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlass.current
    var selectedTab by remember { mutableStateOf(LegalTab.EULA) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(40.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 8.dp,
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .border(1.dp, glass.glassBorder, RoundedCornerShape(40.dp))
                .testTag("legal_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Legal, EULA & Ad Terms", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = if (acceptedAtEpochMs > 0L) {
                                    "Accepted v$acceptedVersion on ${formatTimestamp(acceptedAtEpochMs)}"
                                } else {
                                    "Agreement v$CURRENT_LEGAL_VERSION"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close legal terms")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LegalTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 360.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LegalDocumentContent(
                        tab = selectedTab,
                        adsConsentState = adsConsentState,
                        onManageAdPrivacy = onManageAdPrivacy
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onReplayWelcomeTour) {
                        Text("Replay Welcome Tour")
                    }
                    PrimaryCtaButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
