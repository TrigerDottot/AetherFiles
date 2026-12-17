package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class NativeAdPlacement {
    DASHBOARD,
    CONNECT
}

data class AdsConsentUiState(
    val canRequestAds: Boolean = false,
    val isMobileAdsInitialized: Boolean = false,
    val isPrivacyOptionsRequired: Boolean = false,
    val isUsingTestIds: Boolean = true,
    val consentStatusLabel: String = "Checking privacy consent..."
)

/**
 * Manages Google User Messaging Platform (UMP) privacy consent, AdMob SDK initialization,
 * and cached native ad loading for general browsing placements (`DASHBOARD`, `CONNECT`).
 */
class AdMobCoordinator(context: Context) {

    companion object {
        private const val TAG = "AdMobCoordinator"
        const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
        const val TEST_BANNER_UNIT_ID = "ca-app-pub-3940256099942544/9214589741"
        const val TEST_NATIVE_UNIT_ID = "ca-app-pub-3940256099942544/2247696110"
    }

    private val appContext: Context = context.applicationContext
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val isMobileAdsInitStarted = AtomicBoolean(false)
    private val isConsentGatherInFlight = AtomicBoolean(false)

    val appId: String = BuildConfig.ADMOB_APP_ID.ifBlank { TEST_APP_ID }
    val bannerUnitId: String = BuildConfig.ADMOB_BANNER_UNIT_ID.ifBlank { TEST_BANNER_UNIT_ID }
    val nativeUnitId: String = BuildConfig.ADMOB_NATIVE_UNIT_ID.ifBlank { TEST_NATIVE_UNIT_ID }
    val isUsingTestIds: Boolean = appId == TEST_APP_ID

    private val consentInformation: ConsentInformation by lazy {
        UserMessagingPlatform.getConsentInformation(appContext)
    }

    private val _uiState = MutableStateFlow(
        AdsConsentUiState(
            canRequestAds = false,
            isMobileAdsInitialized = false,
            isPrivacyOptionsRequired = false,
            isUsingTestIds = isUsingTestIds,
            consentStatusLabel = if (isUsingTestIds) "Test ads active" else "Checking privacy consent..."
        )
    )
    val uiState: StateFlow<AdsConsentUiState> = _uiState.asStateFlow()

    private val _dashboardNativeAd = MutableStateFlow<NativeAd?>(null)
    val dashboardNativeAd: StateFlow<NativeAd?> = _dashboardNativeAd.asStateFlow()

    private val _connectNativeAd = MutableStateFlow<NativeAd?>(null)
    val connectNativeAd: StateFlow<NativeAd?> = _connectNativeAd.asStateFlow()

    private var dashboardLoading = false
    private var connectLoading = false
    private val webViewCacheLock = Any()

    private fun ensureWebViewCacheDirectories() {
        synchronized(webViewCacheLock) {
            runCatching {
                val cacheRoot = appContext.cacheDir
                if (!cacheRoot.exists()) {
                    cacheRoot.mkdirs()
                }
                val codeCacheRoot = appContext.codeCacheDir
                if (!codeCacheRoot.exists()) {
                    codeCacheRoot.mkdirs()
                }
                val targets = listOf(
                    File(cacheRoot, "WebView/Default/HTTP Cache/Code Cache/js"),
                    File(cacheRoot, "WebView/Default/HTTP Cache/Code Cache/wasm"),
                    File(cacheRoot, "WebView/Default/HTTP Cache/Cache_Data")
                )
                targets.forEach { dir ->
                    if (dir.exists() && !dir.isDirectory) {
                        dir.delete()
                    }
                    if (!dir.exists()) {
                        dir.mkdirs()
                    }
                }
            }
        }
    }

    fun gatherConsentAndInitialize(activity: Activity) {
        if (!isConsentGatherInFlight.compareAndSet(false, true)) return
        bgScope.launch { ensureWebViewCacheDirectories() }

        val info = consentInformation
        val cachedAllowed = info.canRequestAds()
        val cachedPrivacyReq = info.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        if (cachedAllowed || cachedPrivacyReq) {
            _uiState.update {
                it.copy(
                    canRequestAds = cachedAllowed || isUsingTestIds,
                    isPrivacyOptionsRequired = cachedPrivacyReq
                )
            }
        }

        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { loadAndShowError ->
                    isConsentGatherInFlight.set(false)
                    if (loadAndShowError != null) {
                        Log.w(TAG, "UMP form notice: ${loadAndShowError.message}")
                    }
                    val privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    val allowed = consentInformation.canRequestAds() || isUsingTestIds
                    val statusText = when {
                        consentInformation.canRequestAds() -> "Consent verified"
                        isUsingTestIds -> "Test mode active (UMP fallback)"
                        else -> "Ads paused until consent is granted"
                    }
                    _uiState.update {
                        it.copy(
                            canRequestAds = allowed,
                            isPrivacyOptionsRequired = privacyRequired,
                            consentStatusLabel = statusText
                        )
                    }
                    if (allowed) {
                        initializeMobileAdsOnce()
                    }
                }
            },
            { requestConsentError ->
                isConsentGatherInFlight.set(false)
                Log.w(TAG, "UMP update skipped/failed: ${requestConsentError.message}")
                val privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                val allowed = consentInformation.canRequestAds() || isUsingTestIds
                _uiState.update {
                    it.copy(
                        canRequestAds = allowed,
                        isPrivacyOptionsRequired = privacyRequired,
                        consentStatusLabel = if (isUsingTestIds) {
                            "Test ads active"
                        } else if (allowed) {
                            "Consent cached"
                        } else {
                            "Consent unavailable offline"
                        }
                    )
                }
                if (allowed) {
                    initializeMobileAdsOnce()
                }
            }
        )

        if (consentInformation.canRequestAds()) {
            initializeMobileAdsOnce()
        }
    }

    fun showPrivacyOptionsForm(activity: Activity, onDismissed: (String?) -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            val privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            val allowed = consentInformation.canRequestAds() || isUsingTestIds
            _uiState.update {
                it.copy(
                    canRequestAds = allowed,
                    isPrivacyOptionsRequired = privacyRequired,
                    consentStatusLabel = if (consentInformation.canRequestAds()) {
                        "Privacy preferences saved"
                    } else if (isUsingTestIds) {
                        "Test mode active"
                    } else {
                        "Personalized ads disabled"
                    }
                )
            }
            if (allowed) {
                initializeMobileAdsOnce()
            } else {
                clearCachedAds()
            }
            onDismissed(formError?.message)
        }
    }

    private fun initializeMobileAdsOnce() {
        if (!isMobileAdsInitStarted.compareAndSet(false, true)) {
            if (_uiState.value.isMobileAdsInitialized) {
                preloadAllNativeSlots()
            }
            return
        }
        bgScope.launch {
            ensureWebViewCacheDirectories()
            runCatching {
                MobileAds.initialize(appContext) {
                    _uiState.update { it.copy(isMobileAdsInitialized = true) }
                    mainScope.launch {
                        preloadAllNativeSlots()
                    }
                }
            }.onFailure { err ->
                Log.e(TAG, "MobileAds initialization error", err)
                isMobileAdsInitStarted.set(false)
            }
        }
    }

    private fun preloadAllNativeSlots() {
        preloadNativeAdIfNeeded(NativeAdPlacement.DASHBOARD)
        preloadNativeAdIfNeeded(NativeAdPlacement.CONNECT)
    }

    fun preloadNativeAdIfNeeded(placement: NativeAdPlacement) {
        val state = _uiState.value
        if (!state.canRequestAds || !state.isMobileAdsInitialized) return

        when (placement) {
            NativeAdPlacement.DASHBOARD -> {
                if (_dashboardNativeAd.value != null || dashboardLoading) return
                dashboardLoading = true
                loadNativeAd(
                    onLoaded = { ad ->
                        val prev = _dashboardNativeAd.getAndUpdate { ad }
                        prev?.destroy()
                        dashboardLoading = false
                    },
                    onFailed = { dashboardLoading = false }
                )
            }

            NativeAdPlacement.CONNECT -> {
                if (_connectNativeAd.value != null || connectLoading) return
                connectLoading = true
                loadNativeAd(
                    onLoaded = { ad ->
                        val prev = _connectNativeAd.getAndUpdate { ad }
                        prev?.destroy()
                        connectLoading = false
                    },
                    onFailed = { connectLoading = false }
                )
            }
        }
    }

    private fun loadNativeAd(
        onLoaded: (NativeAd) -> Unit,
        onFailed: () -> Unit
    ) {
        val options = NativeAdOptions.Builder()
            .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
            .build()

        val loader = AdLoader.Builder(appContext, nativeUnitId)
            .forNativeAd { nativeAd ->
                onLoaded(nativeAd)
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    Log.w(TAG, "Native ad failed (${adError.code}): ${adError.message}")
                    onFailed()
                }
            })
            .withNativeAdOptions(options)
            .build()

        loader.loadAd(AdRequest.Builder().build())
    }

    fun clearCachedAds() {
        _dashboardNativeAd.getAndUpdate { null }?.destroy()
        _connectNativeAd.getAndUpdate { null }?.destroy()
    }
}
