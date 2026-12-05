package com.cooperwaters.driver

import android.content.Context
import androidx.core.content.ContextCompat
import com.cooperwaters.core.android.AndroidConnectivityMonitor
import com.cooperwaters.core.android.EncryptedTokenStore
import com.cooperwaters.core.android.LogcatCrashReporter
import com.cooperwaters.core.android.PushSupport
import com.cooperwaters.core.cache.JsonCache
import com.cooperwaters.core.net.ApiClient
import com.cooperwaters.core.net.ApiConfig
import com.cooperwaters.core.net.AuthResponse
import com.cooperwaters.core.net.ConnectivityMonitor
import com.cooperwaters.core.net.PushTokenRequest
import com.cooperwaters.core.net.RefreshRequest
import com.cooperwaters.core.net.TokenPair
import com.cooperwaters.core.net.Uploader
import com.cooperwaters.core.net.apiCall
import com.cooperwaters.core.net.apiResponse
import com.cooperwaters.core.queue.FilePendingActionStore
import com.cooperwaters.core.queue.IdempotentRequestQueue
import com.cooperwaters.core.realtime.RealtimeClient
import com.cooperwaters.core.util.CrashReporter
import com.cooperwaters.driver.data.DriverRepository
import com.cooperwaters.driver.data.DriverState
import com.cooperwaters.driver.location.LocationTrackingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Manual DI for the driver app; one instance per process (see [DriverApp]). */
class AppContainer(private val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // TODO(sentry): replace with a Sentry-backed CrashReporter once a DSN is provisioned.
    val crashReporter: CrashReporter = LogcatCrashReporter("CW-Driver")

    val baseUrl: String = BuildConfig.API_BASE_URL

    val tokenStore = EncryptedTokenStore(context, "cw_driver_session", crashReporter)

    private val _loggedIn = MutableStateFlow(tokenStore.refreshToken() != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    val foreground = MutableStateFlow(false)

    val api = ApiClient(
        config = ApiConfig(baseUrl, "CooperWatersDriver/${BuildConfig.VERSION_NAME} (Android)", debugLogging = BuildConfig.DEBUG),
        tokenStore = tokenStore,
        crashReporter = crashReporter,
        onSessionExpired = { onSessionEnded() },
    )

    init {
        // Profile pictures load from the API host (the avatar link redirects to the stored image).
        com.cooperwaters.core.android.ui.AvatarLoader.init(baseUrl, api.plainHttp)
    }

    val connectivity: ConnectivityMonitor = AndroidConnectivityMonitor(context)
    val queue = IdempotentRequestQueue(FilePendingActionStore(File(context.filesDir, "pending_actions.json")))
    val cache = JsonCache(File(context.filesDir, "cache"))
    val uploader = Uploader(api.driverApi, api.plainHttp)

    val realtime = RealtimeClient(
        url = api.realtimeUrl,
        accessToken = { tokenStore.accessToken() },
        refreshToken = { failed -> api.tokenRefresher.refresh(failed) },
        scope = appScope,
        crashReporter = crashReporter,
    )

    val repository = DriverRepository(api.driverApi, cache, queue, api.json)
    val state = DriverState(repository, realtime.events, appScope)

    private val _pushEvents = MutableSharedFlow<Map<String, String>>(extraBufferCapacity = 8)
    val pushEvents: SharedFlow<Map<String, String>> = _pushEvents.asSharedFlow()

    fun onPush(data: Map<String, String>) {
        _pushEvents.tryEmit(data)
        appScope.launch { state.refreshAll() }
    }

    fun onSignedIn(auth: AuthResponse) {
        tokenStore.saveTokens(TokenPair(auth.accessToken, auth.refreshToken, auth.expiresIn))
        tokenStore.saveUser(auth.user)
        crashReporter.setUser(auth.user.id)
        _loggedIn.value = true
        registerPushToken()
    }

    fun registerPushToken(token: String? = null) {
        if (!_loggedIn.value) return
        if (token != null) {
            appScope.launch { apiResponse { api.driverApi.setPushToken(PushTokenRequest(token)) } }
        } else {
            PushSupport.fetchToken(context) { t -> registerPushToken(t) }
        }
    }

    /** Location sharing runs exactly while the driver is online. */
    fun setTracking(online: Boolean) {
        val intent = LocationTrackingService.intent(context)
        if (online) {
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                // Android 12+ forbids starting from the background; the UI restarts it on next resume.
                crashReporter.recordException(e, mapOf("where" to "start_tracking"))
            }
        } else {
            context.stopService(intent)
        }
    }

    fun signOut() {
        val refresh = tokenStore.refreshToken()
        appScope.launch {
            apiCall { api.driverApi.goOffline() }
            apiResponse { api.driverApi.setPushToken(PushTokenRequest(null)) }
            if (refresh != null) apiCall { api.authApi.logout(RefreshRequest(refresh)) }
            PushSupport.deleteToken(context)
            onSessionEnded()
        }
    }

    private fun onSessionEnded() {
        tokenStore.clear()
        crashReporter.setUser(null)
        realtime.disconnect()
        setTracking(false)
        _loggedIn.value = false
        appScope.launch { cache.clear() }
    }
}
