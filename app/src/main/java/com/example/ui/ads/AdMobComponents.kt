package com.example.ui.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
import com.example.i18n.AppLang
import com.example.i18n.tr
import com.example.ui.theme.LightSurfaceWhite
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MedicalBlue
import com.example.ui.theme.MedicalTeal
import com.example.ui.theme.OutlineSoft
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.UnityAds
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean

object AdMobInitializer {
    private const val TAG = "AdMobInitializer"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val initStarted = AtomicBoolean(false)
    @Volatile
    private var initCompleted = false
    private val pendingCallbacks = mutableListOf<() -> Unit>()
    private val lock = Any()

    @Volatile
    var syncedRemoteAppId: String = ""
        private set

    fun isRunningOnEmulator(): Boolean {
        val brand = Build.BRAND.orEmpty()
        val device = Build.DEVICE.orEmpty()
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()
        val model = Build.MODEL.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val board = Build.BOARD.orEmpty()
        return (brand.startsWith("generic", ignoreCase = true) && device.startsWith("generic", ignoreCase = true)) ||
            fingerprint.startsWith("generic", ignoreCase = true) ||
            fingerprint.startsWith("unknown", ignoreCase = true) ||
            fingerprint.contains("aosp_cf_", ignoreCase = true) ||
            fingerprint.contains("vsoc", ignoreCase = true) ||
            hardware.contains("goldfish", ignoreCase = true) ||
            hardware.contains("ranchu", ignoreCase = true) ||
            hardware.contains("cutf", ignoreCase = true) ||
            hardware.contains("vsoc", ignoreCase = true) ||
            hardware.contains("qemu", ignoreCase = true) ||
            board.contains("cutf", ignoreCase = true) ||
            model.contains("google_sdk", ignoreCase = true) ||
            model.contains("Emulator", ignoreCase = true) ||
            model.contains("Android SDK built for", ignoreCase = true) ||
            model.contains("Cuttlefish", ignoreCase = true) ||
            manufacturer.contains("Genymotion", ignoreCase = true) ||
            device.contains("vsoc", ignoreCase = true) ||
            device.contains("emulator", ignoreCase = true) ||
            product.contains("sdk_gphone", ignoreCase = true) ||
            product.contains("sdk_x86", ignoreCase = true) ||
            product.contains("sdk_google", ignoreCase = true) ||
            product.contains("aosp_cf_", ignoreCase = true) ||
            product.contains("cf_x86", ignoreCase = true) ||
            product.contains("cf_arm", ignoreCase = true) ||
            product.contains("vsoc", ignoreCase = true) ||
            product.contains("emulator", ignoreCase = true) ||
            product.contains("simulator", ignoreCase = true) ||
            product.contains("vbox86", ignoreCase = true)
    }

    private fun postToMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { block() }
        } else {
            mainHandler.post { runCatching { block() } }
        }
    }

    fun ensureInitialized(context: Context) {
        runWhenInitialized(context) {}
    }

    fun runWhenInitialized(context: Context, onReady: () -> Unit) {
        var shouldRunNow = false
        var shouldStartInit = false
        synchronized(lock) {
            if (initCompleted) {
                shouldRunNow = true
            } else {
                pendingCallbacks.add(onReady)
                if (initStarted.compareAndSet(false, true)) {
                    shouldStartInit = true
                }
            }
        }
        if (shouldRunNow) {
            postToMain(onReady)
            return
        }
        if (shouldStartInit) {
            runCatching {
                val requestConfig = RequestConfiguration.Builder()
                    .setTestDeviceIds(listOf(AdRequest.DEVICE_ID_EMULATOR))
                    .build()
                MobileAds.setRequestConfiguration(requestConfig)

                MobileAds.initialize(context.applicationContext) {
                    Log.d(TAG, "Google Mobile Ads SDK initialized")
                    val callbacks = synchronized(lock) {
                        initCompleted = true
                        val copy = pendingCallbacks.toList()
                        pendingCallbacks.clear()
                        copy
                    }
                    postToMain {
                        callbacks.forEach { cb -> runCatching { cb() } }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "MobileAds initialization skipped: ${err.message}")
                val callbacks = synchronized(lock) {
                    initStarted.set(false)
                    val copy = pendingCallbacks.toList()
                    pendingCallbacks.clear()
                    copy
                }
                postToMain {
                    callbacks.forEach { cb -> runCatching { cb() } }
                }
            }
        }
    }

    fun syncRemoteAppId(context: Context, remoteAppId: String) {
        val clean = remoteAppId.trim()
        if (clean != syncedRemoteAppId) {
            syncedRemoteAppId = clean
            Log.d(TAG, "Synced remote AdMob App ID: ${if (clean.isBlank()) "(cleared)" else clean}")
        }
        ensureInitialized(context)
    }
}

object UnityAdsInitializer {
    private const val TAG = "UnityAdsInitializer"
    private const val NO_FILL_COOLDOWN_MS = 120_000L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    @Volatile
    private var initializedGameId: String = ""
    @Volatile
    private var initializedTestMode: Boolean = false
    @Volatile
    private var initInProgress: Boolean = false
    private val waiters = mutableListOf<(Boolean) -> Unit>()
    private val failedPlacementUntilMs = HashMap<String, Long>()
    private val inFlightBannerLoads = HashSet<String>()

    private fun placementKey(gameId: String, placementId: String): String =
        "${gameId.trim()}|${placementId.trim()}"

    fun tryBeginBannerLoad(gameId: String, placementId: String): Boolean {
        val cleanGame = gameId.trim()
        val cleanPlacement = placementId.trim()
        if (cleanGame.isBlank() || cleanPlacement.isBlank()) return false
        if (AdMobInitializer.isRunningOnEmulator()) return false
        val now = SystemClock.elapsedRealtime()
        val key = placementKey(cleanGame, cleanPlacement)
        return synchronized(lock) {
            val until = failedPlacementUntilMs[key] ?: 0L
            if (until > now) return@synchronized false
            if (until > 0L) failedPlacementUntilMs.remove(key)
            if (key in inFlightBannerLoads) return@synchronized false
            inFlightBannerLoads.add(key)
            true
        }
    }

    fun endBannerLoad(gameId: String, placementId: String) {
        val cleanGame = gameId.trim()
        val cleanPlacement = placementId.trim()
        if (cleanGame.isBlank() || cleanPlacement.isBlank()) return
        synchronized(lock) {
            inFlightBannerLoads.remove(placementKey(cleanGame, cleanPlacement))
        }
    }

    fun isPlacementInCooldown(gameId: String, placementId: String): Boolean {
        if (AdMobInitializer.isRunningOnEmulator()) return true
        val cleanGame = gameId.trim()
        val cleanPlacement = placementId.trim()
        if (cleanGame.isBlank() || cleanPlacement.isBlank()) return true
        val now = SystemClock.elapsedRealtime()
        return synchronized(lock) {
            val until = failedPlacementUntilMs[placementKey(cleanGame, cleanPlacement)] ?: 0L
            if (until > now) {
                true
            } else {
                if (until > 0L) failedPlacementUntilMs.remove(placementKey(cleanGame, cleanPlacement))
                false
            }
        }
    }

    fun markPlacementFailed(gameId: String, placementId: String, cooldownMs: Long = NO_FILL_COOLDOWN_MS) {
        val cleanGame = gameId.trim()
        val cleanPlacement = placementId.trim()
        if (cleanGame.isBlank() || cleanPlacement.isBlank()) return
        val until = SystemClock.elapsedRealtime() + cooldownMs.coerceAtLeast(10_000L)
        val key = placementKey(cleanGame, cleanPlacement)
        synchronized(lock) {
            inFlightBannerLoads.remove(key)
            failedPlacementUntilMs[key] = until
        }
    }

    fun clearPlacementCooldown(gameId: String, placementId: String) {
        val cleanGame = gameId.trim()
        val cleanPlacement = placementId.trim()
        if (cleanGame.isBlank() || cleanPlacement.isBlank()) return
        val key = placementKey(cleanGame, cleanPlacement)
        synchronized(lock) {
            inFlightBannerLoads.remove(key)
            failedPlacementUntilMs.remove(key)
        }
    }

    private fun postToMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { block() }
        } else {
            mainHandler.post { runCatching { block() } }
        }
    }

    fun ensureInitialized(
        context: Context,
        gameId: String,
        @Suppress("UNUSED_PARAMETER") testMode: Boolean = false,
        onResult: (Boolean) -> Unit
    ) {
        val cleanGameId = gameId.trim()
        val liveTestMode = false
        if (cleanGameId.isBlank() || AdMobInitializer.isRunningOnEmulator()) {
            postToMain { onResult(false) }
            return
        }

        var shouldStartInit = false
        synchronized(lock) {
            if (UnityAds.isInitialized && initializedGameId == cleanGameId && initializedTestMode == liveTestMode) {
                postToMain { onResult(true) }
                return
            }
            waiters.add(onResult)
            if (!initInProgress) {
                initInProgress = true
                shouldStartInit = true
            }
        }

        if (!shouldStartInit) return

        postToMain {
            runCatching {
                UnityAds.initialize(
                    context.applicationContext,
                    cleanGameId,
                    liveTestMode,
                    object : IUnityAdsInitializationListener {
                        override fun onInitializationComplete() {
                            Log.d(TAG, "Unity Ads initialized in LIVE mode (gameId=$cleanGameId, testMode=$liveTestMode)")
                            val cbs = synchronized(lock) {
                                initializedGameId = cleanGameId
                                initializedTestMode = liveTestMode
                                initInProgress = false
                                waiters.toList().also { waiters.clear() }
                            }
                            postToMain { cbs.forEach { cb -> runCatching { cb(true) } } }
                        }

                        override fun onInitializationFailed(
                            error: UnityAds.UnityAdsInitializationError?,
                            message: String?
                        ) {
                            Log.w(TAG, "Unity Ads init failed: $error - $message")
                            val cbs = synchronized(lock) {
                                initInProgress = false
                                waiters.toList().also { waiters.clear() }
                            }
                            postToMain { cbs.forEach { cb -> runCatching { cb(false) } } }
                        }
                    }
                )
            }.onFailure { err ->
                Log.w(TAG, "Unity Ads initialize exception: ${err.message}")
                val cbs = synchronized(lock) {
                    initInProgress = false
                    waiters.toList().also { waiters.clear() }
                }
                postToMain { cbs.forEach { cb -> runCatching { cb(false) } } }
            }
        }
    }
}

private fun findHostActivity(context: Context): Activity? {
    var cur: Context? = context
    while (cur is ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}

/**
 * Lightweight LRU cache for loaded AdMob NativeAds so scrolling inside a LazyColumn
 * preserves already-loaded native ads without blank flicker or repeated network fetches.
 * Automatically purges stale entries when Admin edits Placement IDs dynamically.
 */
private object AdMobNativeAdCache {
    private const val MAX_ENTRIES = 12
    private val lock = Any()
    private val entries = object : LinkedHashMap<String, NativeAd>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, NativeAd>?): Boolean {
            if (size > MAX_ENTRIES) {
                runCatching { eldest?.value?.destroy() }
                return true
            }
            return false
        }
    }

    private fun cacheKey(adUnitId: String, slotKey: String): String = "$adUnitId|$slotKey"

    fun get(adUnitId: String, slotKey: String): NativeAd? = synchronized(lock) {
        entries[cacheKey(adUnitId, slotKey)]
    }

    fun put(adUnitId: String, slotKey: String, ad: NativeAd) = synchronized(lock) {
        val k = cacheKey(adUnitId, slotKey)
        val old = entries.put(k, ad)
        if (old != null && old !== ad) {
            runCatching { old.destroy() }
        }
    }
}

/**
 * Lifecycle-safe Google AdMob Banner Ad (320x50 standard banner, responsive centered container).
 * Wrapped in Compose [key] by [adUnitId] so whenever Admin adds, edits, or swaps a Placement ID,
 * the previous AdView is destroyed immediately and the new Placement ID loads live without restart.
 * Collapses cleanly to 0dp if loading fails or network is offline.
 */
@Composable
fun AdMobBannerAdView(
    adUnitId: String,
    onLoadFailed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val requestedId = adUnitId.trim()
    if (requestedId.isBlank()) {
        LaunchedEffect(Unit) { onLoadFailed() }
        return
    }

    var activeUnitId by remember(requestedId) { mutableStateOf(requestedId) }

    key(activeUnitId) {
        val context = LocalContext.current
        val isDark = LocalIsDarkTheme.current
        var loadFailed by remember(activeUnitId) { mutableStateOf(false) }

        val adView = remember(activeUnitId) {
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                this.adUnitId = activeUnitId
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        loadFailed = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w("AdMobBanner", "Banner failed ($activeUnitId): code=${error.code} ${error.message}")
                        val canFallbackToTest = (BuildConfig.DEBUG || AdMobInitializer.isRunningOnEmulator()) &&
                            activeUnitId != AdMobRemoteConfig.DEFAULT_TEST_BANNER_ID
                        if (canFallbackToTest) {
                            activeUnitId = AdMobRemoteConfig.DEFAULT_TEST_BANNER_ID
                        } else {
                            loadFailed = true
                            onLoadFailed()
                        }
                    }
                }
            }
        }

        LaunchedEffect(activeUnitId, adView) {
            AdMobInitializer.runWhenInitialized(context) {
                runCatching { adView.loadAd(AdRequest.Builder().build()) }
                    .onFailure { err ->
                        Log.w("AdMobBanner", "Banner loadAd exception ($activeUnitId): ${err.message}")
                        loadFailed = true
                        onLoadFailed()
                    }
            }
        }

        DisposableEffect(adView) {
            onDispose {
                runCatching { adView.destroy() }
            }
        }

        if (!loadFailed) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .background(if (isDark) Color(0xFF0A121C) else LightSurfaceWhite)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("admob_banner_ad"),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (adView.parent as? ViewGroup)?.removeView(adView)
                            addView(adView)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                )
            }
        }
    }
}

/**
 * Lifecycle-safe Unity Ads Banner View (e.g. Banner_Android, Game ID 6228509).
 * Collapses cleanly to 0dp and invokes [onLoadFailed] if Unity Banner cannot load.
 */
@Composable
fun UnityBannerAdView(
    gameId: String,
    placementId: String,
    @Suppress("UNUSED_PARAMETER") testMode: Boolean = false,
    widthDp: Int = 320,
    heightDp: Int = 50,
    onLoadFailed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cleanGameId = gameId.trim()
    val cleanPlacementId = placementId.trim()
    val context = LocalContext.current
    val activity = remember(context) { findHostActivity(context) }

    if (cleanGameId.isBlank() || cleanPlacementId.isBlank() || activity == null ||
        AdMobInitializer.isRunningOnEmulator() ||
        UnityAdsInitializer.isPlacementInCooldown(cleanGameId, cleanPlacementId)
    ) {
        LaunchedEffect(cleanGameId, cleanPlacementId) { onLoadFailed() }
        return
    }

    key(cleanGameId, cleanPlacementId, widthDp, heightDp) {
        val isDark = LocalIsDarkTheme.current
        var loadFailed by remember(cleanGameId, cleanPlacementId) { mutableStateOf(false) }
        var isLoaded by remember(cleanGameId, cleanPlacementId) { mutableStateOf(false) }

        val bannerView = remember(activity, cleanPlacementId, widthDp, heightDp) {
            runCatching {
                BannerView(activity, cleanPlacementId, UnityBannerSize(widthDp, heightDp)).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER
                    )
                    listener = object : BannerView.IListener {
                        override fun onBannerLoaded(bannerAdView: BannerView?) {
                            UnityAdsInitializer.clearPlacementCooldown(cleanGameId, cleanPlacementId)
                            loadFailed = false
                            isLoaded = true
                        }

                        override fun onBannerShown(bannerAdView: BannerView?) = Unit

                        override fun onBannerClick(bannerAdView: BannerView?) = Unit

                        override fun onBannerFailedToLoad(bannerAdView: BannerView?, errorInfo: BannerErrorInfo?) {
                            Log.w("UnityBanner", "Unity Banner no-fill/failed ($cleanPlacementId): ${errorInfo?.errorCode} ${errorInfo?.errorMessage}")
                            UnityAdsInitializer.markPlacementFailed(cleanGameId, cleanPlacementId)
                            loadFailed = true
                            isLoaded = false
                            onLoadFailed()
                        }

                        override fun onBannerLeftApplication(bannerAdView: BannerView?) = Unit
                    }
                }
            }.getOrNull()
        }

        if (bannerView == null) {
            LaunchedEffect(Unit) {
                loadFailed = true
                onLoadFailed()
            }
        } else {
            LaunchedEffect(cleanGameId, cleanPlacementId, bannerView) {
                if (UnityAdsInitializer.isPlacementInCooldown(cleanGameId, cleanPlacementId)) {
                    loadFailed = true
                    onLoadFailed()
                    return@LaunchedEffect
                }
                UnityAdsInitializer.ensureInitialized(context, cleanGameId, false) { ready ->
                    if (!ready || !UnityAdsInitializer.tryBeginBannerLoad(cleanGameId, cleanPlacementId)) {
                        loadFailed = true
                        onLoadFailed()
                    } else {
                        runCatching { bannerView.load() }.onFailure { err ->
                            Log.w("UnityBanner", "Unity Banner load exception ($cleanPlacementId): ${err.message}")
                            UnityAdsInitializer.markPlacementFailed(cleanGameId, cleanPlacementId)
                            loadFailed = true
                            onLoadFailed()
                        }
                    }
                }
            }

            DisposableEffect(bannerView) {
                onDispose {
                    UnityAdsInitializer.endBannerLoad(cleanGameId, cleanPlacementId)
                    runCatching { bannerView.destroy() }
                }
            }

            if (isLoaded && !loadFailed) {
                Box(
                    modifier = modifier
                        .fillMaxWidth()
                        .background(if (isDark) Color(0xFF0A121C) else LightSurfaceWhite)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("unity_banner_ad"),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                (bannerView.parent as? ViewGroup)?.removeView(bannerView)
                                addView(bannerView)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((heightDp + 2).dp)
                    )
                }
            }
        }
    }
}

/**
 * In-List Unity Banner Slot Card styled to match the app's Material 3 Native Ad card,
 * using the standard supported UnityBannerSize(320, 50) and hiding cleanly if no fill.
 */
@Composable
fun UnityNativeSlotBannerCard(
    gameId: String,
    placementId: String,
    @Suppress("UNUSED_PARAMETER") testMode: Boolean = false,
    @Suppress("UNUSED_PARAMETER") lang: AppLang,
    slotKey: String = "unity_native",
    onLoadFailed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cleanGameId = gameId.trim()
    val cleanPlacementId = placementId.trim()
    val context = LocalContext.current
    val activity = remember(context) { findHostActivity(context) }

    if (cleanGameId.isBlank() || cleanPlacementId.isBlank() || activity == null ||
        AdMobInitializer.isRunningOnEmulator() ||
        UnityAdsInitializer.isPlacementInCooldown(cleanGameId, cleanPlacementId)
    ) {
        LaunchedEffect(cleanGameId, cleanPlacementId) { onLoadFailed() }
        return
    }

    key(cleanGameId, cleanPlacementId, slotKey) {
        var loadFailed by remember(cleanGameId, cleanPlacementId, slotKey) { mutableStateOf(false) }
        var isLoaded by remember(cleanGameId, cleanPlacementId, slotKey) { mutableStateOf(false) }

        val bannerView = remember(activity, cleanPlacementId, slotKey) {
            runCatching {
                BannerView(activity, cleanPlacementId, UnityBannerSize(320, 50)).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER
                    )
                    listener = object : BannerView.IListener {
                        override fun onBannerLoaded(bannerAdView: BannerView?) {
                            UnityAdsInitializer.clearPlacementCooldown(cleanGameId, cleanPlacementId)
                            loadFailed = false
                            isLoaded = true
                        }

                        override fun onBannerShown(bannerAdView: BannerView?) = Unit

                        override fun onBannerClick(bannerAdView: BannerView?) = Unit

                        override fun onBannerFailedToLoad(bannerAdView: BannerView?, errorInfo: BannerErrorInfo?) {
                            Log.w("UnityNativeSlot", "Unity Native Slot no-fill/failed ($cleanPlacementId): ${errorInfo?.errorCode} ${errorInfo?.errorMessage}")
                            UnityAdsInitializer.markPlacementFailed(cleanGameId, cleanPlacementId)
                            loadFailed = true
                            isLoaded = false
                            onLoadFailed()
                        }

                        override fun onBannerLeftApplication(bannerAdView: BannerView?) = Unit
                    }
                }
            }.getOrNull()
        }

        if (bannerView == null) {
            LaunchedEffect(Unit) {
                loadFailed = true
                onLoadFailed()
            }
        } else {
            LaunchedEffect(cleanGameId, cleanPlacementId, bannerView) {
                if (UnityAdsInitializer.isPlacementInCooldown(cleanGameId, cleanPlacementId)) {
                    loadFailed = true
                    onLoadFailed()
                    return@LaunchedEffect
                }
                UnityAdsInitializer.ensureInitialized(context, cleanGameId, false) { ready ->
                    if (!ready || !UnityAdsInitializer.tryBeginBannerLoad(cleanGameId, cleanPlacementId)) {
                        loadFailed = true
                        onLoadFailed()
                    } else {
                        runCatching { bannerView.load() }.onFailure { err ->
                            Log.w("UnityNativeSlot", "Unity Native Slot load exception ($cleanPlacementId): ${err.message}")
                            UnityAdsInitializer.markPlacementFailed(cleanGameId, cleanPlacementId)
                            loadFailed = true
                            onLoadFailed()
                        }
                    }
                }
            }

            DisposableEffect(bannerView) {
                onDispose {
                    UnityAdsInitializer.endBannerLoad(cleanGameId, cleanPlacementId)
                    runCatching { bannerView.destroy() }
                }
            }

            if (isLoaded && !loadFailed) {
                Box(
                    modifier = modifier
                        .fillMaxWidth()
                        .testTag("unity_native_slot_$slotKey"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, OutlineSoft),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 360.dp)
                            .height(68.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AndroidView(
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        (bannerView.parent as? ViewGroup)?.removeView(bannerView)
                                        addView(bannerView)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lifecycle-safe Google AdMob Native Ad rendered inside an authentic [NativeAdView]
 * styled to match the app's 300x100 Material 3 Native Ad card in both Light and Dark themes.
 * Wrapped in Compose [key] by [adUnitId] + [slotKey] so Admin Placement ID edits reload immediately.
 * Always executes AdLoader on the Android Main Thread with Activity context, caches loaded ads across
 * LazyColumn scrolls, and falls back to Google Official Test Native Ad on Debug/Emulator if a live ID has no fill.
 */
@Composable
fun AdMobNativeAdCard(
    adUnitId: String,
    lang: AppLang,
    slotKey: String = "native",
    onLoadFailed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val requestedId = adUnitId.trim()
    if (requestedId.isBlank()) return

    var activeUnitId by remember(requestedId, slotKey) { mutableStateOf(requestedId) }

    key(activeUnitId, slotKey) {
        val context = LocalContext.current
        val isDark = LocalIsDarkTheme.current
        val surfaceArgb = SurfaceWhite.toArgb()
        val primaryTextArgb = TextPrimary.toArgb()
        val secondaryTextArgb = TextSecondary.toArgb()
        val accentArgb = MedicalBlue.toArgb()
        val badgeBgArgb = if (isDark) 0xFF10B96B.toInt() else MedicalTeal.toArgb()
        val adBadgeText = tr(lang, "বিজ্ঞাপন", "Ad")
        val defaultCtaText = tr(lang, "বিস্তারিত", "Open")
        val mainHandler = remember { Handler(Looper.getMainLooper()) }

        var loadedNativeAd by remember(activeUnitId, slotKey) {
            mutableStateOf(AdMobNativeAdCache.get(activeUnitId, slotKey))
        }
        var loadFailed by remember(activeUnitId, slotKey) { mutableStateOf(false) }
        var retryAttempt by remember(activeUnitId, slotKey) { mutableIntStateOf(0) }

        LaunchedEffect(activeUnitId, slotKey, retryAttempt) {
            val cached = AdMobNativeAdCache.get(activeUnitId, slotKey)
            if (cached != null) {
                loadedNativeAd = cached
                loadFailed = false
                return@LaunchedEffect
            }
            if (retryAttempt > 0) {
                delay(1500L)
            }
            AdMobInitializer.runWhenInitialized(context) {
                runCatching {
                    val loader = AdLoader.Builder(context, activeUnitId)
                        .forNativeAd { nativeAd ->
                            AdMobNativeAdCache.put(activeUnitId, slotKey, nativeAd)
                            mainHandler.post {
                                loadedNativeAd = nativeAd
                                loadFailed = false
                            }
                        }
                        .withAdListener(object : AdListener() {
                            override fun onAdFailedToLoad(error: LoadAdError) {
                                Log.w("AdMobNative", "Native failed ($activeUnitId, attempt=$retryAttempt): code=${error.code} ${error.message}")
                                mainHandler.post {
                                    val canFallbackToTest = (BuildConfig.DEBUG || AdMobInitializer.isRunningOnEmulator()) &&
                                        activeUnitId != AdMobRemoteConfig.DEFAULT_TEST_NATIVE_ID
                                    if (retryAttempt == 0 && (error.code == AdRequest.ERROR_CODE_INTERNAL_ERROR || error.code == AdRequest.ERROR_CODE_NETWORK_ERROR)) {
                                        retryAttempt = 1
                                    } else if (canFallbackToTest) {
                                        Log.i("AdMobNative", "Falling back to Official Google Test Native Ad on debug/emulator")
                                        retryAttempt = 0
                                        activeUnitId = AdMobRemoteConfig.DEFAULT_TEST_NATIVE_ID
                                    } else {
                                        loadFailed = true
                                        onLoadFailed()
                                    }
                                }
                            }
                        })
                        .withNativeAdOptions(
                            NativeAdOptions.Builder()
                                .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                                .build()
                        )
                        .build()

                    loader.loadAd(AdRequest.Builder().build())
                }.onFailure { err ->
                    Log.w("AdMobNative", "AdLoader exception ($activeUnitId): ${err.message}")
                    mainHandler.post {
                        loadFailed = true
                        onLoadFailed()
                    }
                }
            }
        }

        val nativeAd = loadedNativeAd
        if (!loadFailed && nativeAd != null) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("admob_native_ad_$slotKey"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, OutlineSoft),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .height(104.dp)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            buildCompactNativeAdView(ctx)
                        },
                        update = { nativeAdView ->
                            bindCompactNativeAdView(
                                nativeAdView = nativeAdView,
                                nativeAd = nativeAd,
                                surfaceArgb = surfaceArgb,
                                primaryTextArgb = primaryTextArgb,
                                secondaryTextArgb = secondaryTextArgb,
                                accentArgb = accentArgb,
                                badgeBgArgb = badgeBgArgb,
                                adBadgeText = adBadgeText,
                                defaultCtaText = defaultCtaText
                            )
                        }
                    )
                }
            }
        } else if (!loadFailed) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("admob_native_loading_$slotKey"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, OutlineSoft),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .height(104.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MedicalTeal
                        )
                        Text(
                            text = tr(lang, "বিজ্ঞাপন লোড হচ্ছে...", "Loading Sponsored Ad..."),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

private fun dpToPx(context: Context, dp: Int): Int =
    TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp.toFloat(),
        context.resources.displayMetrics
    ).toInt()

private fun buildCompactNativeAdView(context: Context): NativeAdView {
    val adView = NativeAdView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    val rootRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = dpToPx(context, 12)
        val padV = dpToPx(context, 10)
        setPadding(padH, padV, padH, padV)
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    val iconView = ImageView(context).apply {
        val sizePx = dpToPx(context, 52)
        layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
            marginEnd = dpToPx(context, 10)
        }
        scaleType = ImageView.ScaleType.CENTER_CROP
    }

    val textCol = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dpToPx(context, 8)
        }
    }

    val badgeRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    val adBadge = TextView(context).apply {
        tag = "ad_badge"
        textSize = 10f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(android.graphics.Color.WHITE)
        setPadding(dpToPx(context, 6), dpToPx(context, 1), dpToPx(context, 6), dpToPx(context, 1))
    }

    val advertiserView = TextView(context).apply {
        textSize = 11f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dpToPx(context, 6), 0, 0, 0)
    }

    badgeRow.addView(adBadge)
    badgeRow.addView(advertiserView)

    val headlineView = TextView(context).apply {
        textSize = 13.5f
        setTypeface(typeface, Typeface.BOLD)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dpToPx(context, 2), 0, 0)
    }

    val bodyView = TextView(context).apply {
        textSize = 11.5f
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dpToPx(context, 2), 0, 0)
    }

    textCol.addView(badgeRow)
    textCol.addView(headlineView)
    textCol.addView(bodyView)

    val ctaBtn = Button(context).apply {
        isAllCaps = false
        textSize = 11.5f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(android.graphics.Color.WHITE)
        minHeight = dpToPx(context, 36)
        minimumHeight = dpToPx(context, 36)
        minWidth = dpToPx(context, 72)
        minimumWidth = dpToPx(context, 72)
        setPadding(dpToPx(context, 10), dpToPx(context, 4), dpToPx(context, 10), dpToPx(context, 4))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    rootRow.addView(iconView)
    rootRow.addView(textCol)
    rootRow.addView(ctaBtn)
    adView.addView(rootRow)

    adView.iconView = iconView
    adView.headlineView = headlineView
    adView.bodyView = bodyView
    adView.advertiserView = advertiserView
    adView.callToActionView = ctaBtn
    return adView
}

private fun bindCompactNativeAdView(
    nativeAdView: NativeAdView,
    nativeAd: NativeAd,
    surfaceArgb: Int,
    primaryTextArgb: Int,
    secondaryTextArgb: Int,
    accentArgb: Int,
    badgeBgArgb: Int,
    adBadgeText: String,
    defaultCtaText: String
) {
    nativeAdView.setBackgroundColor(surfaceArgb)

    val badgeView = nativeAdView.findViewWithTag<TextView>("ad_badge")
    badgeView?.apply {
        text = adBadgeText
        background = GradientDrawable().apply {
            setColor(badgeBgArgb)
            cornerRadius = dpToPx(context, 6).toFloat()
        }
    }

    (nativeAdView.headlineView as? TextView)?.apply {
        text = nativeAd.headline.orEmpty()
        setTextColor(primaryTextArgb)
    }

    (nativeAdView.bodyView as? TextView)?.apply {
        val b = nativeAd.body.orEmpty()
        text = b
        setTextColor(secondaryTextArgb)
        visibility = if (b.isBlank()) View.GONE else View.VISIBLE
    }

    (nativeAdView.advertiserView as? TextView)?.apply {
        val adv = nativeAd.advertiser.orEmpty()
        text = adv
        setTextColor(secondaryTextArgb)
        visibility = if (adv.isBlank()) View.GONE else View.VISIBLE
    }

    (nativeAdView.iconView as? ImageView)?.apply {
        val drawable = nativeAd.icon?.drawable ?: nativeAd.images.firstOrNull()?.drawable
        if (drawable != null) {
            setImageDrawable(drawable)
            visibility = View.VISIBLE
        } else {
            visibility = View.GONE
        }
    }

    (nativeAdView.callToActionView as? Button)?.apply {
        text = nativeAd.callToAction?.takeIf { it.isNotBlank() } ?: defaultCtaText
        background = GradientDrawable().apply {
            setColor(accentArgb)
            cornerRadius = dpToPx(context, 10).toFloat()
        }
        visibility = View.VISIBLE
    }

    if (nativeAdView.tag !== nativeAd) {
        nativeAdView.tag = nativeAd
        nativeAdView.setNativeAd(nativeAd)
        nativeAdView.requestLayout()
    }
}
