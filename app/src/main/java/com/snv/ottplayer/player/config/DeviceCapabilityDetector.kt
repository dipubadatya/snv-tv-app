package com.snv.ottplayer.player.config

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build

enum class DeviceTier {
    LOW_END_PHONE,
    MID_PHONE,
    HIGH_END_PHONE,
    TABLET,
    TV,
}

enum class NetworkSpeedClass {
    OFFLINE,
    SLOW_CELLULAR,
    FAST_CELLULAR,
    WIFI_ETHERNET,
}

data class DeviceProfile(
    val tier: DeviceTier,
    val isTv: Boolean,
    val isLowRam: Boolean,
    val totalRamMb: Long,
    val cpuCores: Int,
    val supportsHardwareH264: Boolean,
    val supportsHardwareHevc: Boolean,
    val maxRecommendedVideoWidth: Int,
    val maxRecommendedVideoHeight: Int,
    val recommendedVlcCachingMs: Int,
    val recommendedInitialBitrateBps: Long,
    val preferHardwareDecoder: Boolean,
    val recommendedLiveTierIndex: Int,
    val vlcAvcodecThreads: Int,
)

/**
 * Detects device tier (low-end/mid/high phone, tablet, Android TV), hardware codec support,
 * and live network transport quality to auto-tune ExoPlayer ABR, track constraints, and LibVLC
 * caching/decoding flags for zero-stutter playback.
 */
object DeviceCapabilityDetector {

    fun detect(context: Context): DeviceProfile {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalRamMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 4096L
        val isLowRamFlag = am?.isLowRamDevice == true
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val config = appCtx.resources.configuration
        val uiModeType = config.uiMode and Configuration.UI_MODE_TYPE_MASK
        val isTv = uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            appCtx.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val isTablet = !isTv && config.smallestScreenWidthDp >= 600

        val (hwH264, hwHevc) = detectHardwareVideoCodecs()
        val netClass = detectNetworkSpeed(appCtx)

        return classify(
            isTv = isTv,
            isTablet = isTablet,
            isLowRamFlag = isLowRamFlag,
            totalRamMb = totalRamMb,
            cpuCores = cpuCores,
            supportsHardwareH264 = hwH264,
            supportsHardwareHevc = hwHevc,
            networkSpeed = netClass,
        )
    }

    fun detectNetworkSpeed(context: Context): NetworkSpeedClass {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkSpeedClass.FAST_CELLULAR
        val network = cm.activeNetwork ?: return NetworkSpeedClass.OFFLINE
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkSpeedClass.OFFLINE
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkSpeedClass.OFFLINE
        }
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkSpeedClass.WIFI_ETHERNET

            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                val downKbps = caps.linkDownstreamBandwidthKbps
                if (downKbps in 1..4_000) {
                    NetworkSpeedClass.SLOW_CELLULAR
                } else {
                    NetworkSpeedClass.FAST_CELLULAR
                }
            }

            else -> NetworkSpeedClass.FAST_CELLULAR
        }
    }

    fun classify(
        isTv: Boolean,
        isTablet: Boolean,
        isLowRamFlag: Boolean,
        totalRamMb: Long,
        cpuCores: Int,
        supportsHardwareH264: Boolean,
        supportsHardwareHevc: Boolean,
        networkSpeed: NetworkSpeedClass,
    ): DeviceProfile {
        val effectiveLowRam = isLowRamFlag || totalRamMb <= 3072L || cpuCores <= 4
        val tier = when {
            isTv -> DeviceTier.TV
            isTablet -> DeviceTier.TABLET
            effectiveLowRam -> DeviceTier.LOW_END_PHONE
            totalRamMb >= 6144L && cpuCores >= 8 -> DeviceTier.HIGH_END_PHONE
            else -> DeviceTier.MID_PHONE
        }

        val (maxW, maxH) = when (tier) {
            DeviceTier.LOW_END_PHONE -> 1280 to 720
            DeviceTier.MID_PHONE -> 1920 to 1080
            DeviceTier.TABLET, DeviceTier.HIGH_END_PHONE -> 1920 to 1080
            DeviceTier.TV -> if (supportsHardwareHevc && totalRamMb >= 2048L) 3840 to 2160 else 1920 to 1080
        }

        // Strict 1500..2500 ms LibVLC network caching window tuned to device & network speed
        val vlcCachingMs = when (networkSpeed) {
            NetworkSpeedClass.WIFI_ETHERNET -> when (tier) {
                DeviceTier.TV, DeviceTier.HIGH_END_PHONE, DeviceTier.TABLET -> 1500
                DeviceTier.MID_PHONE -> 1800
                DeviceTier.LOW_END_PHONE -> 2000
            }
            NetworkSpeedClass.FAST_CELLULAR -> 2000
            NetworkSpeedClass.SLOW_CELLULAR, NetworkSpeedClass.OFFLINE -> 2500
        }.coerceIn(1500, 2500)

        // Conservative startup ABR bitrate starts first video frame immediately without 5Mbps buffer stalls, then ramps up cleanly
        val initialBitrateBps = when (networkSpeed) {
            NetworkSpeedClass.OFFLINE, NetworkSpeedClass.SLOW_CELLULAR -> 800_000L
            NetworkSpeedClass.FAST_CELLULAR -> if (tier == DeviceTier.LOW_END_PHONE) 1_000_000L else 1_400_000L
            NetworkSpeedClass.WIFI_ETHERNET -> when (tier) {
                DeviceTier.LOW_END_PHONE -> 1_100_000L
                DeviceTier.MID_PHONE -> 1_400_000L
                DeviceTier.HIGH_END_PHONE, DeviceTier.TABLET, DeviceTier.TV -> 1_800_000L
            }
        }

        val liveTier = when {
            networkSpeed == NetworkSpeedClass.SLOW_CELLULAR -> 1
            tier == DeviceTier.LOW_END_PHONE -> 0
            else -> 0
        }

        val threads = when (tier) {
            DeviceTier.LOW_END_PHONE -> cpuCores.coerceIn(1, 2)
            else -> cpuCores.coerceIn(2, 4)
        }

        return DeviceProfile(
            tier = tier,
            isTv = isTv,
            isLowRam = effectiveLowRam,
            totalRamMb = totalRamMb,
            cpuCores = cpuCores,
            supportsHardwareH264 = supportsHardwareH264,
            supportsHardwareHevc = supportsHardwareHevc,
            maxRecommendedVideoWidth = maxW,
            maxRecommendedVideoHeight = maxH,
            recommendedVlcCachingMs = vlcCachingMs,
            recommendedInitialBitrateBps = initialBitrateBps,
            preferHardwareDecoder = supportsHardwareH264,
            recommendedLiveTierIndex = liveTier,
            vlcAvcodecThreads = threads,
        )
    }

    @Volatile
    private var cachedHardwareCodecs: Pair<Boolean, Boolean>? = null

    private fun detectHardwareVideoCodecs(): Pair<Boolean, Boolean> {
        cachedHardwareCodecs?.let { return it }
        return runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            var h264Hw = false
            var hevcHw = false
            for (info in list.codecInfos) {
                if (info.isEncoder) continue
                val isSoftware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isSoftwareOnly
                } else {
                    val lower = info.name.lowercase()
                    lower.startsWith("omx.google.") || lower.startsWith("c2.android.") || lower.contains("sw")
                }
                if (isSoftware) continue
                for (type in info.supportedTypes) {
                    if (type.equals("video/avc", ignoreCase = true)) h264Hw = true
                    if (type.equals("video/hevc", ignoreCase = true)) hevcHw = true
                }
            }
            (h264Hw to hevcHw).also { cachedHardwareCodecs = it }
        }.getOrDefault(true to false)
    }
}
