package com.example.ads

import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.components.AetherMotion
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.theme.LocalLiquidGlass
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.AdChoicesView
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * Renders a consent-aware Google AdMob anchored adaptive banner inside general browsing screens,
 * keeping ad-free privacy zones untouched.
 */
@Composable
fun AnchoredAdaptiveBannerSlot(
    adUnitId: String,
    isVisible: Boolean,
    canRequestAds: Boolean,
    isMobileAdsInitialized: Boolean,
    modifier: Modifier = Modifier
) {
    if (!isVisible || !canRequestAds || !isMobileAdsInitialized || adUnitId.isBlank()) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glass = LocalLiquidGlass.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut))
            .testTag("anchored_banner_slot")
    ) {
        val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
        val adSize = remember(widthDp, context) {
            AdSize.getLargeAnchoredAdaptiveBannerAdSize(context, widthDp)
        }

        var adViewRef by remember { mutableStateOf<AdView?>(null) }
        var isLoaded by remember { mutableStateOf(false) }

        DisposableEffect(lifecycleOwner, adViewRef) {
            val view = adViewRef
            if (view == null) {
                onDispose {}
            } else {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> view.resume()
                        Lifecycle.Event.ON_PAUSE -> view.pause()
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isLoaded) Modifier.background(glass.glassSurfaceElevated)
                    else Modifier
                )
        ) {
            if (isLoaded) {
                HorizontalDivider(thickness = 0.5.dp, color = glass.glassBorder)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            constraints.copy(maxHeight = Constraints.Infinity)
                        )
                        val allocatedHeight = if (isLoaded) placeable.height else 0
                        layout(placeable.width, allocatedHeight) {
                            if (isLoaded) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                    }
                    .alpha(if (isLoaded) 1f else 0f)
                    .padding(vertical = if (isLoaded) 4.dp else 0.dp),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { ctx ->
                        AdView(ctx).apply {
                            this.adUnitId = adUnitId
                            setAdSize(adSize)
                            adListener = object : AdListener() {
                                override fun onAdLoaded() {
                                    isLoaded = true
                                }

                                override fun onAdFailedToLoad(error: LoadAdError) {
                                    isLoaded = false
                                }
                            }
                            loadAd(AdRequest.Builder().build())
                            adViewRef = this
                        }
                    },
                    onRelease = { view ->
                        view.destroy()
                        if (adViewRef === view) {
                            adViewRef = null
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun LiquidGlassNativeAdCard(
    nativeAd: NativeAd?,
    modifier: Modifier = Modifier
) {
    if (nativeAd == null) return

    val glass = LocalLiquidGlass.current
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val onPrimaryArgb = MaterialTheme.colorScheme.onPrimary.toArgb()
    val onSurfaceArgb = MaterialTheme.colorScheme.onSurface.toArgb()
    val onSurfaceVarArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val badgeBgArgb = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f).toArgb()
    val borderArgb = glass.glassBorder.toArgb()

    ContentSurfaceCard(
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("native_ad_glass_card")
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                val view = LayoutInflater.from(ctx).inflate(
                    R.layout.admob_native_glass_card,
                    null,
                    false
                ) as NativeAdView
                view.headlineView = view.findViewById(R.id.ad_headline)
                view.bodyView = view.findViewById(R.id.ad_body)
                view.callToActionView = view.findViewById(R.id.ad_call_to_action)
                view.iconView = view.findViewById(R.id.ad_app_icon)
                view.advertiserView = view.findViewById(R.id.ad_advertiser)
                view.mediaView = view.findViewById(R.id.ad_media)
                view.adChoicesView = view.findViewById<AdChoicesView>(R.id.ad_choices_view)

                val density = ctx.resources.displayMetrics.density
                view.findViewById<ImageView>(R.id.ad_app_icon)?.apply {
                    clipToOutline = true
                    outlineProvider = roundedOutlineProvider(14f * density)
                }
                view.findViewById<MediaView>(R.id.ad_media)?.apply {
                    clipToOutline = true
                    outlineProvider = roundedOutlineProvider(20f * density)
                }
                view
            },
            update = { adView ->
                val density = adView.resources.displayMetrics.density

                adView.findViewById<TextView>(R.id.ad_attribution)?.apply {
                    setTextColor(primaryArgb)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 10f * density
                        setColor(badgeBgArgb)
                        setStroke((1f * density).toInt().coerceAtLeast(1), borderArgb)
                    }
                }

                (adView.advertiserView as? TextView)?.apply {
                    val advertiserText = nativeAd.advertiser ?: nativeAd.store ?: "Sponsored"
                    text = advertiserText
                    setTextColor(onSurfaceVarArgb)
                }

                (adView.headlineView as? TextView)?.apply {
                    text = nativeAd.headline.orEmpty()
                    setTextColor(onSurfaceArgb)
                }

                (adView.bodyView as? TextView)?.apply {
                    val body = nativeAd.body
                    if (body.isNullOrBlank()) {
                        visibility = View.GONE
                    } else {
                        visibility = View.VISIBLE
                        text = body
                        setTextColor(onSurfaceVarArgb)
                    }
                }

                (adView.iconView as? ImageView)?.apply {
                    val drawable = nativeAd.icon?.drawable
                    if (drawable == null) {
                        visibility = View.GONE
                    } else {
                        visibility = View.VISIBLE
                        setImageDrawable(drawable)
                    }
                }

                adView.mediaView?.apply {
                    val content = nativeAd.mediaContent
                    val showMedia = content != null && (content.hasVideoContent() || nativeAd.images.isNotEmpty())
                    if (showMedia) {
                        visibility = View.VISIBLE
                        mediaContent = content
                    } else {
                        visibility = View.GONE
                    }
                }

                adView.findViewById<TextView>(R.id.ad_store_price)?.apply {
                    val meta = listOfNotNull(
                        nativeAd.store?.takeIf { it.isNotBlank() },
                        nativeAd.price?.takeIf { it.isNotBlank() }
                    ).joinToString("  ")
                    if (meta.isBlank()) {
                        visibility = View.GONE
                    } else {
                        visibility = View.VISIBLE
                        text = meta
                        setTextColor(onSurfaceVarArgb)
                    }
                }

                (adView.callToActionView as? Button)?.apply {
                    val cta = nativeAd.callToAction
                    if (cta.isNullOrBlank()) {
                        visibility = View.INVISIBLE
                    } else {
                        visibility = View.VISIBLE
                        text = cta
                        setTextColor(onPrimaryArgb)
                        backgroundTintList = null
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 24f * density
                            setColor(primaryArgb)
                        }
                    }
                }

                if (adView.getTag(R.id.native_ad_view) !== nativeAd) {
                    adView.setTag(R.id.native_ad_view, nativeAd)
                    adView.setNativeAd(nativeAd)
                }
            }
        )
    }
}

private fun roundedOutlineProvider(radiusPx: Float): ViewOutlineProvider {
    return object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }
}
