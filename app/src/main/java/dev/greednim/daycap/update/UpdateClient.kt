package dev.greednim.daycap.update

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Thin GitHub Releases client: fetch the latest release, download its APK asset. */
class UpdateClient(
    repoOwner: String,
    repoName: String,
) {
    private val releasesUrl = "https://api.github.com/repos/$repoOwner/$repoName/releases/latest"

    /** Returns the latest non-prerelease release with an APK asset, or null when there is none. */
    suspend fun fetchLatestRelease(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val connection = open(releasesUrl, READ_TIMEOUT_MS)
        try {
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return@withContext null
            if (code !in 200..299) throw UpdateException("GitHub responded with $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseRelease(JSONObject(body))
        } finally {
            connection.disconnect()
        }
    }

    /** Streams [url] to [destination], reporting a 0..1 progress fraction while the size is known. */
    suspend fun download(url: String, destination: File, onProgress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            val connection = open(url, DOWNLOAD_TIMEOUT_MS)
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw UpdateException("Download responded with $code")
                val total = connection.contentLengthLong
                destination.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var read = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            read += count
                            if (total > 0) onProgress((read.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        }

    private fun open(url: String, timeoutMs: Int): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Daycap")
        }

    private fun parseRelease(json: JSONObject): ReleaseInfo? {
        val tagName = json.optString("tag_name").ifBlank { return null }
        val assets = json.optJSONArray("assets") ?: return null
        var apk: JSONObject? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                apk = asset
                break
            }
        }
        val apkAsset = apk ?: return null
        return ReleaseInfo(
            versionName = tagName.removePrefix("v").removePrefix("V"),
            tagName = tagName,
            apkUrl = apkAsset.optString("browser_download_url"),
            apkFileName = apkAsset.optString("name"),
            sizeBytes = apkAsset.optLong("size"),
            changelog = json.optString("body").ifBlank { null },
            pageUrl = json.optString("html_url"),
        )
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val DOWNLOAD_TIMEOUT_MS = 5 * 60_000
    }
}

class UpdateException(message: String) : Exception(message)
