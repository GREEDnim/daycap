package dev.greednim.daycap.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import dev.greednim.daycap.BuildConfig
import dev.greednim.daycap.data.prefs.DaycapSettingsStore
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns the update workflow. Detection never triggers a download on its own —
 * the user only downloads after tapping the update action.
 */
class UpdateManager(
    context: Context,
    private val settingsStore: DaycapSettingsStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val client = UpdateClient(repoOwner = "GREEDnim", repoName = "daycap")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    @Volatile
    private var latestRelease: ReleaseInfo? = null

    @Volatile
    private var downloadedApk: File? = null

    /** Throttled check used on launch; a manual tap uses [checkForUpdate]. */
    fun maybeCheckForUpdates() {
        scope.launch {
            val last = settingsStore.settings.first().lastUpdateCheckEpochMs ?: 0L
            if (clock() - last < CHECK_THROTTLE_MS) return@launch
            checkForUpdate()
        }
    }

    /** Runs an uncached check against GitHub Releases; results only in an [UpdateState.Available] state. */
    fun checkForUpdate() {
        scope.launch {
            mutex.withLock {
                when (_state.value) {
                    is UpdateState.Checking, is UpdateState.Downloading -> return@withLock
                    else -> Unit
                }
                _state.value = UpdateState.Checking
                val release = try {
                    client.fetchLatestRelease()
                } catch (e: Exception) {
                    _state.value = UpdateState.Failed(friendlyError(e))
                    return@withLock
                }
                settingsStore.setLastUpdateCheckEpochMs(clock())
                if (release == null || !isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
                    latestRelease = null
                    _state.value = UpdateState.UpToDate
                    return@withLock
                }
                latestRelease = release
                _state.value = UpdateState.Available(release)
            }
        }
    }

    /** Downloads the currently detected update; a no-op unless one was found. */
    fun downloadLatest() {
        val release = latestRelease ?: return
        scope.launch {
            mutex.withLock {
                when (_state.value) {
                    is UpdateState.Downloading, is UpdateState.ReadyToInstall -> return@withLock
                    else -> downloadInternal(release)
                }
            }
        }
    }

    private suspend fun downloadInternal(release: ReleaseInfo) {
        val destination = apkFileFor(release)
        if (destination.exists()) {
            downloadedApk = destination
            _state.value = UpdateState.ReadyToInstall(release)
            return
        }
        _state.value = UpdateState.Downloading(release, 0f)
        try {
            client.download(release.apkUrl, destination) { progress ->
                _state.value = UpdateState.Downloading(release, progress)
            }
            downloadedApk = destination
            _state.value = UpdateState.ReadyToInstall(release)
        } catch (e: Exception) {
            destination.delete()
            _state.value = UpdateState.Failed(friendlyError(e), release)
        }
    }

    private fun apkFileFor(release: ReleaseInfo): File {
        val name = release.apkFileName.ifBlank { "daycap-${release.tagName}.apk" }
        return File(File(appContext.cacheDir, "updates"), name)
    }

    /** Builds the package-installer intent for the downloaded APK, or null when nothing is ready. */
    fun installIntent(): Intent? {
        val file = downloadedApk ?: return null
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri(null, uri)
        }
    }

    fun canRequestInstall(): Boolean = appContext.packageManager.canRequestPackageInstalls()

    fun unknownSourcesIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        "package:${appContext.packageName}".toUri(),
    )

    private fun friendlyError(e: Exception): String = when (e) {
        is UnknownHostException -> "No network connection."
        is SocketTimeoutException -> "The update server timed out."
        is UpdateException -> e.message ?: "Update check failed."
        else -> "Couldn't check for updates."
    }

    companion object {
        const val CHECK_THROTTLE_MS = 6 * 60 * 60 * 1000L
    }
}
