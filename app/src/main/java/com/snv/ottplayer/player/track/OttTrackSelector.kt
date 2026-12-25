package com.snv.ottplayer.player.track

import android.content.Context
import android.media.MediaCodec
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.snv.ottplayer.domain.model.BitratePreference
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.player.config.DeviceProfile
import com.snv.ottplayer.player.config.DeviceTier

/**
 * Custom [DefaultTrackSelector] reconstructed from `Lrq1` (`extends Lbc1`):
 * - Relaxes viewport/audio/capability restrictions for resilient IPTV playback
 * - Allows mixed MIME types, mixed sample rates, non-seamless video adaptiveness, multiple adaptive selections
 * - Uses calm ABR thresholds (15s up-switch, 5s down-switch, 0.70 bandwidth fraction) to avoid stalling on slow connections
 * - Supports hardware tunneling (`setTunnelingEnabled`), bitrate preference, subtitle disable
 * - Blacklists broken DRM formats on `MediaCodec.CryptoException(ERROR_NO_KEY)` using the exact key format:
 *   `"${id}|${codecs}|${width}x${height}|${bitrate}|${sampleMimeType}"`
 */
@OptIn(UnstableApi::class)
class OttTrackSelector(private val appContext: Context) : DefaultTrackSelector(
    appContext.applicationContext,
    AdaptiveTrackSelection.Factory(
        /* minDurationForQualityIncreaseMs = */ 15_000,
        /* maxDurationForQualityDecreaseMs = */ 5_000,
        /* minDurationToRetainAfterDiscardMs = */ 15_000,
        /* bandwidthFraction = */ 0.70f,
    ),
) {

    private val blacklistedFormatKeys = LinkedHashSet<String>()

    fun applyConfig(config: PlayerConfig, deviceProfile: DeviceProfile? = null) {
        val builder = buildUponParameters()
            .setExceedVideoConstraintsIfNecessary(true)
            .setExceedAudioConstraintsIfNecessary(true)
            .setExceedRendererCapabilitiesIfNecessary(true)
            .setAllowVideoMixedMimeTypeAdaptiveness(true)
            .setAllowVideoNonSeamlessAdaptiveness(true)
            .setAllowAudioMixedMimeTypeAdaptiveness(true)
            .setAllowAudioMixedSampleRateAdaptiveness(true)
            .setAllowMultipleAdaptiveSelections(true)
            .setTunnelingEnabled(config.tunnelingEnabled)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !config.subtitlesEnabled)

        if (config.autoAdaptDevice && deviceProfile != null && config.bitratePreference == BitratePreference.AUTO) {
            builder.setViewportSizeToPhysicalDisplaySize(appContext.applicationContext, true)
            if (deviceProfile.tier == DeviceTier.LOW_END_PHONE || deviceProfile.isLowRam) {
                builder.setMaxVideoSize(
                    deviceProfile.maxRecommendedVideoWidth,
                    deviceProfile.maxRecommendedVideoHeight,
                )
            }
        }

        when (config.bitratePreference) {
            BitratePreference.AUTO -> {
                builder.setForceLowestBitrate(false)
                builder.setForceHighestSupportedBitrate(false)
            }

            BitratePreference.LOWEST -> {
                builder.setForceHighestSupportedBitrate(false)
                builder.setForceLowestBitrate(true)
            }

            BitratePreference.HIGHEST -> {
                builder.setForceLowestBitrate(false)
                builder.setForceHighestSupportedBitrate(true)
            }
        }

        if (config.preferredAudioLanguages.isNotEmpty()) {
            builder.setPreferredAudioLanguages(*config.preferredAudioLanguages.toTypedArray())
        }
        if (config.preferredSubtitleLanguages.isNotEmpty()) {
            builder.setPreferredTextLanguages(*config.preferredSubtitleLanguages.toTypedArray())
        }

        setParameters(builder)
    }

    fun formatBlacklistKey(format: Format): String {
        return "${format.id}|${format.codecs}|${format.width}x${format.height}|${format.bitrate}|${format.sampleMimeType}"
    }

    fun recordCryptoNoKeyFailure(cause: Throwable?, currentVideoFormat: Format?): Boolean {
        val cryptoEx = generateSequence(cause) { it.cause }
            .filterIsInstance<MediaCodec.CryptoException>()
            .firstOrNull()

        val isNoKey = (cryptoEx != null && cryptoEx.errorCode == MediaCodec.CryptoException.ERROR_NO_KEY) ||
            (cause?.message?.contains("no key found", ignoreCase = true) == true)

        if (!isNoKey || currentVideoFormat == null) return false

        val key = formatBlacklistKey(currentVideoFormat)
        return blacklistedFormatKeys.add(key)
    }

    fun isBlacklisted(format: Format): Boolean = formatBlacklistKey(format) in blacklistedFormatKeys

    fun getBlacklistedFormats(): Set<String> = blacklistedFormatKeys.toSet()

    fun clearBlacklist() {
        blacklistedFormatKeys.clear()
    }
}
