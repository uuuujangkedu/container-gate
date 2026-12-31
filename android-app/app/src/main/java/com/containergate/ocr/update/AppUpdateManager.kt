package com.containergate.ocr.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.containergate.ocr.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val isUpdateAvailable: Boolean
)

enum class InstallLaunchResult {
    INSTALLER_OPENED,
    NEEDS_UNKNOWN_SOURCES_PERMISSION
}

class AppUpdateManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val noRedirectClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile
    private var cachedEtag: String? = null

    @Volatile
    private var cachedRelease: AppReleaseInfo? = null

    suspend fun checkLatestRelease(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): Result<AppReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            // Primary: GitHub web redirect (/releases/latest) — immune to api.github.com 60 req/hr 403 rate limit
            val viaRedirect = runCatching { checkViaLatestRedirect(currentVersionName) }.getOrNull()
            if (viaRedirect != null) {
                return@runCatching viaRedirect
            }
            // Fallback: GitHub REST API (ETag-cached)
            checkViaGitHubApi(currentVersionName)
        }
    }

    private fun checkViaLatestRedirect(currentVersionName: String): AppReleaseInfo? {
        val headReq = Request.Builder()
            .url(LATEST_RELEASE_WEB_URL)
            .header("User-Agent", "ContainerGateOCR-Android/$currentVersionName")
            .head()
            .build()

        val tag = noRedirectClient.newCall(headReq).execute().use { response ->
            val location = response.header("Location")
            extractTagFromReleaseLocation(location)
        } ?: return null

        val apkName = "containergate-ocr-$tag.apk"
        val apkUrl = "$RELEASE_DOWNLOAD_BASE/$tag/$apkName"

        val apkHeadReq = Request.Builder()
            .url(apkUrl)
            .header("User-Agent", "ContainerGateOCR-Android/$currentVersionName")
            .head()
            .build()

        val apkSize = client.newCall(apkHeadReq).execute().use { res ->
            if (!res.isSuccessful) return null
            res.header("Content-Length")?.toLongOrNull() ?: 0L
        }

        return AppReleaseInfo(
            tagName = tag,
            title = "ContainerGate OCR $tag",
            notes = "Pembaruan $tag tersedia untuk dipasang.",
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            isUpdateAvailable = isRemoteNewer(currentVersionName, tag)
        )
    }

    private fun checkViaGitHubApi(currentVersionName: String): AppReleaseInfo? {
        val reqBuilder = Request.Builder()
            .url(RELEASES_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ContainerGateOCR-Android/$currentVersionName")
            .get()

        cachedEtag?.takeIf { it.isNotBlank() }?.let { etag ->
            reqBuilder.header("If-None-Match", etag)
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (response.code == 304) {
                val cached = cachedRelease ?: return null
                return cached.copy(
                    isUpdateAvailable = isRemoteNewer(currentVersionName, cached.tagName)
                )
            }

            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Gagal memeriksa rilis (HTTP ${response.code})")
            }
            val etag = response.header("ETag")
            val releases = JSONArray(body)
            for (i in 0 until releases.length()) {
                val release = releases.getJSONObject(i)
                if (release.optBoolean("draft", false)) continue

                val assets = release.optJSONArray("assets") ?: continue
                var apkUrl = ""
                var apkName = ""
                var apkSize = 0L
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isBlank()) continue

                val tag = release.optString("tag_name", "").trim()
                val title = release.optString("name", tag).ifBlank { tag }
                val notes = release.optString("body", "").trim()

                val info = AppReleaseInfo(
                    tagName = tag,
                    title = title,
                    notes = notes,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize,
                    isUpdateAvailable = isRemoteNewer(currentVersionName, tag)
                )
                if (!etag.isNullOrBlank()) {
                    cachedEtag = etag
                    cachedRelease = info
                }
                return info
            }
            return null
        }
    }

    suspend fun downloadApk(
        release: AppReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val updatesDir = File(baseDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "containergate-update.apk")
            if (outFile.exists()) outFile.delete()

            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "ContainerGateOCR-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Gagal mengunduh APK (HTTP ${response.code})")
                }
                val body = response.body ?: throw IllegalStateException("File APK kosong")
                val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                        output.flush()
                    }
                }
            }

            withContext(Dispatchers.Main) { onProgress(1f) }
            outFile
        }
    }

    fun installApk(apkFile: File): InstallLaunchResult {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return InstallLaunchResult.INSTALLER_OPENED
    }

    companion object {
        private const val LATEST_RELEASE_WEB_URL =
            "https://github.com/uuuujangkedu/container-gate/releases/latest"
        private const val RELEASE_DOWNLOAD_BASE =
            "https://github.com/uuuujangkedu/container-gate/releases/download"
        private const val RELEASES_API_URL =
            "https://api.github.com/repos/uuuujangkedu/container-gate/releases?per_page=5"

        fun extractTagFromReleaseLocation(location: String?): String? {
            if (location.isNullOrBlank()) return null
            val marker = "/releases/tag/"
            val idx = location.indexOf(marker)
            if (idx < 0) return null
            val tag = location.substring(idx + marker.length)
                .substringBefore("?")
                .substringBefore("#")
                .trim()
                .trimEnd('/')
            return tag.takeIf { it.isNotBlank() }
        }

        fun isRemoteNewer(currentVersion: String, remoteTag: String): Boolean {
            val cur = parseSemVer(currentVersion)
            val rem = parseSemVer(remoteTag)

            if (rem.major != cur.major) return rem.major > cur.major
            if (rem.minor != cur.minor) return rem.minor > cur.minor
            if (rem.patch != cur.patch) return rem.patch > cur.patch

            // Same major.minor.patch: stable release (no prerelease) is newer than prerelease
            if (cur.preRelease.isNotEmpty() && rem.preRelease.isEmpty()) return true
            if (cur.preRelease.isEmpty() && rem.preRelease.isNotEmpty()) return false
            return rem.preRelease > cur.preRelease
        }

        private data class SemVer(
            val major: Int,
            val minor: Int,
            val patch: Int,
            val preRelease: String
        )

        private fun parseSemVer(raw: String): SemVer {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            val parts = cleaned.split("-", limit = 2)
            val nums = parts[0].split(".")
            val major = nums.getOrNull(0)?.toIntOrNull() ?: 0
            val minor = nums.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = nums.getOrNull(2)?.toIntOrNull() ?: 0
            val pre = parts.getOrNull(1)?.trim().orEmpty()
            return SemVer(major, minor, patch, pre)
        }
    }
}
