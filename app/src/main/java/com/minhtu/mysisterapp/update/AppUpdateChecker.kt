package com.minhtu.mysisterapp.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val versionName: String,
    val downloadUrl: String,
    val assetName: String,
    val htmlUrl: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data object NoReleasesYet : UpdateCheckResult()
}

/**
 * Checks, downloads, and installs APK updates from GitHub Releases without using
 * `api.github.com` (avoids the 60 req/hr unauthenticated GitHub REST API rate limit).
 *
 * How it works:
 * `HEAD https://github.com/<owner>/<repo>/releases/latest` (with `instanceFollowRedirects = false`)
 * returns HTTP 302 with `Location: .../releases/tag/v<version>`.
 * We extract `<version>` from that header and build the deterministic APK download URL:
 * `https://github.com/<owner>/<repo>/releases/download/v<version>/my-sister-app-v<version>.apk`.
 */
object AppUpdateChecker {

    private const val REPO_OWNER = "MinhTuLeHoang"
    private const val REPO_NAME = "my-sister-app"
    private const val LATEST_RELEASE_REDIRECT_URL =
        "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_PAGE_URL =
        "https://github.com/$REPO_OWNER/$REPO_NAME/releases"

    private const val USER_AGENT = "my-sister-app-android"

    /**
     * Checks the latest release in a single lightweight `HEAD` request (no REST API, no rate limit).
     */
    fun checkLatestRelease(currentVersionName: String): Result<UpdateCheckResult> = runCatching {
        val conn = (URL(LATEST_RELEASE_REDIRECT_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            instanceFollowRedirects = false
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = conn.responseCode
            // When no releases exist yet, GitHub redirects to /releases or returns 404.
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@runCatching UpdateCheckResult.NoReleasesYet
            }
            if (code !in 300..399) {
                throw IllegalStateException("GitHub trả về HTTP $code")
            }

            val location = conn.getHeaderField("Location").orEmpty()
            val tag = extractTagFromLocation(location)
                ?: return@runCatching UpdateCheckResult.NoReleasesYet
            val remoteVersion = tag.removePrefix("v")

            if (remoteVersion.isBlank()) {
                return@runCatching UpdateCheckResult.NoReleasesYet
            }
            if (!isNewerVersion(remoteVersion, currentVersionName)) {
                return@runCatching UpdateCheckResult.UpToDate
            }

            val assetName = buildApkFileName(remoteVersion)
            val downloadUrl = buildApkDownloadUrl(tag, assetName)
            val htmlUrl = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/tag/$tag"

            UpdateCheckResult.UpdateAvailable(
                AppReleaseInfo(
                    versionName = remoteVersion,
                    downloadUrl = downloadUrl,
                    assetName = assetName,
                    htmlUrl = htmlUrl
                )
            )
        } finally {
            conn.disconnect()
        }
    }

    fun getCachedApk(context: Context, fileName: String): File? {
        val file = File(File(context.cacheDir, "updates"), fileName)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    fun downloadApk(
        context: Context,
        downloadUrl: String,
        fileName: String,
        onProgress: (Int) -> Unit
    ): Result<File> = runCatching {
        cleanupOldApksSync(context, keepFileName = fileName)
        val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
        val outFile = File(updatesDir, fileName)
        val partFile = File(updatesDir, "$fileName.part")
        if (partFile.exists()) partFile.delete()

        val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Tải APK thất bại (HTTP $code)")
            }
            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            var lastPct = -1

            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(partFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var n: Int
                    while (input.read(buf).also { n = it } > 0) {
                        output.write(buf, 0, n)
                        downloaded += n
                        if (totalBytes > 0) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }

            if (outFile.exists()) outFile.delete()
            if (!partFile.renameTo(outFile)) {
                partFile.copyTo(outFile, overwrite = true)
                partFile.delete()
            }

            onProgress(100)
            outFile
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            throw t
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Opens the system APK installer. Returns `true` if launched, or `false` if the user
     * was sent to Settings to grant "Install unknown apps" permission.
     */
    fun installApk(context: Context, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return false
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
        return true
    }

    fun cleanupOldApksSync(context: Context, keepFileName: String? = null) {
        val updatesDir = File(context.cacheDir, "updates")
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { file ->
            if (keepFileName == null || file.name != keepFileName) {
                runCatching { file.delete() }
            }
        }
    }

    internal fun extractTagFromLocation(location: String): String? {
        val marker = "/releases/tag/"
        val idx = location.indexOf(marker)
        if (idx == -1) return null
        val raw = location.substring(idx + marker.length)
            .substringBefore("?")
            .substringBefore("#")
            .trim('/')
        return raw.takeIf { it.isNotBlank() }
    }

    internal fun buildApkFileName(version: String): String = "my-sister-app-v$version.apk"

    internal fun buildApkDownloadUrl(tag: String, fileName: String): String =
        "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/$tag/$fileName"

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val cParts = current.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
