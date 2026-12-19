package com.snv.ottplayer.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import com.snv.ottplayer.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface OtaDownloadState {
    data object Idle : OtaDownloadState
    data class Downloading(
        val progress: Float,
        val percentage: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val statusText: String,
        val error: String? = null,
    ) : OtaDownloadState

    data class NeedsInstallPermission(val apkFile: File) : OtaDownloadState
    data class Installing(val apkFile: File) : OtaDownloadState
    data class Error(val message: String) : OtaDownloadState
}

/**
 * 100% in-app background OTA APK downloader & Android Package Installer bridge:
 * - Zero browser / HTTP Intent.ACTION_VIEW involvement on any device (Phone, Android TV, Firestick, PC/LDPlayer).
 * - Streams on `Dispatchers.IO` via OkHttp with an 8 KB (`ByteArray(8192)`) buffer to prevent OOM on Firestick.
 * - Saves APK to `cacheDir/snv_tv_update_<timestamp>.apk` and throttles UI state emits to <= 4/sec (250ms).
 * - Verifies complete length + APK ZIP header (`PK`) before opening Android's PackageInstaller via FileProvider.
 */
class OtaUpdateManager(
    context: Context,
    baseHttpClient: OkHttpClient,
) {
    companion object {
        private const val PROGRESS_EMIT_INTERVAL_MS = 250L
        private const val BUFFER_SIZE = 8192
        private const val APK_PREFIX = "snv_tv_update_"
        private const val ERROR_DOWNLOAD_FAILED = "Download failed. Check connection."
    }

    private val appContext = context.applicationContext
    private val downloadClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(15_000L, TimeUnit.MILLISECONDS)
        .readTimeout(45_000L, TimeUnit.MILLISECONDS)
        .writeTimeout(15_000L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() <= 1_024L || !hasZipMagicHeader(apkFile)) return false
        val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
        val contentUri = runCatching {
            FileProvider.getUriForFile(appContext, authority, apkFile)
        }.getOrNull() ?: return false

        // Local FileProvider content:// URI + APK MIME type launches Android's system PackageInstaller (never a browser).
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }

    fun cleanupUpdateFiles() {
        appContext.cacheDir.listFiles()?.forEach { file ->
            if (file.name.startsWith(APK_PREFIX)) {
                runCatching { file.delete() }
            }
        }
        val legacyDir = File(appContext.filesDir, "ota_updates")
        if (legacyDir.exists()) {
            legacyDir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    suspend fun downloadAndInstall(
        update: AppUpdateInfo,
        stateFlow: MutableStateFlow<OtaDownloadState>,
    ) {
        val url = update.downloadUrl.trim()
        if (url.isBlank() || (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true))) {
            stateFlow.value = OtaDownloadState.Error(ERROR_DOWNLOAD_FAILED)
            return
        }

        stateFlow.value = OtaDownloadState.Downloading(
            progress = 0f,
            percentage = 0,
            downloadedBytes = 0L,
            totalBytes = -1L,
            statusText = "Connecting to server...",
            error = null,
        )

        val timestamp = System.currentTimeMillis()
        val tempPart = File(appContext.cacheDir, "${APK_PREFIX}${timestamp}.apk.part")
        val targetApk = File(appContext.cacheDir, "${APK_PREFIX}${timestamp}.apk")

        try {
            withContext(Dispatchers.IO) {
                cleanupUpdateFiles()
                downloadToTempFile(url, tempPart, stateFlow)
            }

            if (!tempPart.exists() || tempPart.length() <= 1_024L || !hasZipMagicHeader(tempPart)) {
                runCatching { tempPart.delete() }
                stateFlow.value = OtaDownloadState.Error(ERROR_DOWNLOAD_FAILED)
                return
            }

            if (targetApk.exists()) runCatching { targetApk.delete() }
            if (!tempPart.renameTo(targetApk)) {
                withContext(Dispatchers.IO) {
                    tempPart.copyTo(targetApk, overwrite = true)
                    runCatching { tempPart.delete() }
                }
            }

            // State 4: Brief "Opening installer..." feedback before system installer or permission screen launches
            stateFlow.value = OtaDownloadState.Installing(targetApk)
            delay(300L)

            if (!canRequestPackageInstalls()) {
                openUnknownSourcesSettings()
                stateFlow.value = OtaDownloadState.NeedsInstallPermission(targetApk)
                return
            }

            if (!launchApkInstaller(targetApk)) {
                stateFlow.value = OtaDownloadState.Error("Unable to start installer. Please try again.")
            }
        } catch (ce: CancellationException) {
            runCatching { tempPart.delete() }
            throw ce
        } catch (_: Throwable) {
            runCatching { tempPart.delete() }
            runCatching { targetApk.delete() }
            stateFlow.value = OtaDownloadState.Error(ERROR_DOWNLOAD_FAILED)
        }
    }

    private suspend fun downloadToTempFile(
        url: String,
        destFile: File,
        stateFlow: MutableStateFlow<OtaDownloadState>,
    ) = suspendCancellableCoroutine { cont ->
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*")
            .get()
            .build()

        val call = downloadClient.newCall(req)
        cont.invokeOnCancellation {
            runCatching { call.cancel() }
        }

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        if (cont.isActive) cont.resumeWithException(IOException("HTTP ${resp.code}"))
                        return
                    }
                    val body = resp.body ?: run {
                        if (cont.isActive) cont.resumeWithException(IOException("Empty body"))
                        return
                    }
                    val contentType = body.contentType()?.toString()?.lowercase(Locale.US).orEmpty()
                    if ("text/html" in contentType) {
                        if (cont.isActive) cont.resumeWithException(IOException("Unexpected HTML response"))
                        return
                    }

                    val totalBytes = body.contentLength()
                    var downloaded = 0L
                    var lastEmitMs = 0L
                    val buffer = ByteArray(BUFFER_SIZE)

                    try {
                        body.byteStream().use { input ->
                            FileOutputStream(destFile).use { output ->
                                while (cont.isActive) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read

                                    val nowMs = SystemClock.elapsedRealtime()
                                    if (nowMs - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                        lastEmitMs = nowMs
                                        val pct = if (totalBytes > 0L) {
                                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                        } else {
                                            0
                                        }
                                        val frac = if (totalBytes > 0L) {
                                            (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                                        } else {
                                            -1f
                                        }
                                        val next = OtaDownloadState.Downloading(
                                            progress = frac,
                                            percentage = pct,
                                            downloadedBytes = downloaded,
                                            totalBytes = totalBytes,
                                            statusText = formatDownloadStatus(downloaded, totalBytes),
                                            error = null,
                                        )
                                        if (stateFlow.value != next) {
                                            stateFlow.value = next
                                        }
                                    }
                                }
                                output.flush()
                            }
                        }

                        if (!cont.isActive) {
                            runCatching { destFile.delete() }
                            return
                        }
                        if (totalBytes > 0L && downloaded != totalBytes) {
                            if (cont.isActive) cont.resumeWithException(IOException("Incomplete APK download"))
                            return
                        }

                        val resolvedTotal = if (totalBytes > 0L) totalBytes else downloaded
                        stateFlow.value = OtaDownloadState.Downloading(
                            progress = 1f,
                            percentage = 100,
                            downloadedBytes = downloaded,
                            totalBytes = resolvedTotal,
                            statusText = formatDownloadStatus(downloaded, resolvedTotal),
                            error = null,
                        )
                        if (cont.isActive) cont.resume(Unit)
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWithException(t)
                    }
                }
            }
        })
    }

    private fun formatDownloadStatus(downloadedBytes: Long, totalBytes: Long): String {
        val dlMb = downloadedBytes / (1024.0 * 1024.0)
        return if (totalBytes > 0L) {
            val totalMb = totalBytes / (1024.0 * 1024.0)
            String.format(Locale.US, "Downloading... %.1f MB / %.1f MB", dlMb, totalMb)
        } else {
            String.format(Locale.US, "Downloading... %.1f MB", dlMb)
        }
    }

    private fun hasZipMagicHeader(file: File): Boolean {
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(2)
                input.read(header) == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }
}
