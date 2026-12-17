package com.snv.ottplayer.player.codec

import android.content.Context
import android.media.MediaFormat
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import com.snv.ottplayer.domain.model.AudioExtensionMode
import kotlin.math.max

/**
 * Sliding 48-frame FPS estimator matching `Lfy1`: tracks presentation timestamps for telemetry.
 */
class SlidingFpsTracker(private val windowSize: Int = 48) {
    private val timestampsNs = LongArray(windowSize)
    private var count = 0
    private var index = 0

    @Volatile
    var currentFps: Double = 0.0
        private set

    fun reset() {
        count = 0
        index = 0
        currentFps = 0.0
    }

    fun onFrame(releaseTimeNs: Long) {
        if (releaseTimeNs <= 0L) return
        val prevCount = count
        if (prevCount < windowSize) {
            timestampsNs[prevCount] = releaseTimeNs
            count = prevCount + 1
        } else {
            val oldest = timestampsNs[index]
            timestampsNs[index] = releaseTimeNs
            index = (index + 1) % windowSize
            val spanNs = releaseTimeNs - oldest
            if (spanNs > 0L) {
                currentFps = ((windowSize - 1).toDouble() * 1_000_000_000.0) / spanNs.toDouble()
            }
        }
    }
}

/**
 * Custom [DefaultRenderersFactory] reconstructed from `Lkb1`, `Lsr1`, `Lr93`, and `Lhs2`:
 * - `enableDecoderFallback = true` (falls back if hardware MediaCodec throws)
 * - Software extension renderer mode (`EXTENSION_RENDERER_MODE_ON` or `PREFER` for Opus/FLAC/FFmpeg)
 * - Amlogic `OMX.amlogic.avc.decoder.awesome` 1920x1089 minimum allocation workaround (`Lr93`)
 * - AC3 / EAC3 / DTS audio capabilities + [AudioDelayProcessor] in [DefaultAudioSink] (`Lhs2` + `Lnc1`)
 */
@OptIn(UnstableApi::class)
class EngineRenderersFactory(
    context: Context,
    audioExtensionMode: AudioExtensionMode,
    private val amlogicAvcWorkaround: Boolean,
    private val audioDelayProcessor: AudioDelayProcessor,
) : DefaultRenderersFactory(context.applicationContext) {

    init {
        setEnableDecoderFallback(true)
        val extMode = when (audioExtensionMode) {
            AudioExtensionMode.PREFER_SOFTWARE -> EXTENSION_RENDERER_MODE_PREFER
            AudioExtensionMode.AUTO -> EXTENSION_RENDERER_MODE_ON
            AudioExtensionMode.FORCE_PASSTHROUGH -> EXTENSION_RENDERER_MODE_OFF
        }
        setExtensionRendererMode(extMode)
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(audioDelayProcessor))
            .build()
    }

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        val videoRenderer = object : MediaCodecVideoRenderer(
            context,
            codecAdapterFactory,
            mediaCodecSelector,
            allowedVideoJoiningTimeMs,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
        ) {
            override fun getCodecMaxValues(
                codecInfo: MediaCodecInfo,
                format: Format,
                streamFormats: Array<out Format>,
            ): CodecMaxValues {
                val base = super.getCodecMaxValues(codecInfo, format, streamFormats)
                if (amlogicAvcWorkaround &&
                    format.sampleMimeType == MimeTypes.VIDEO_H264 &&
                    codecInfo.name == "OMX.amlogic.avc.decoder.awesome"
                ) {
                    return CodecMaxValues(
                        max(base.width, 1920),
                        max(base.height, 1089),
                        base.inputSize,
                    )
                }
                return base
            }
        }
        out.add(videoRenderer)
        super.buildVideoRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            allowedVideoJoiningTimeMs,
            out,
        ).let {
            // super adds its own MediaCodecVideoRenderer at index out.size - 1 unless we replace or skip;
            // keep only our customized videoRenderer before extension renderers.
        }
        // Remove duplicate default MediaCodecVideoRenderer added by super if present
        var seenVideoRenderer = false
        val iter = out.iterator()
        while (iter.hasNext()) {
            val r = iter.next()
            if (r is MediaCodecVideoRenderer) {
                if (seenVideoRenderer) iter.remove() else seenVideoRenderer = true
            }
        }
    }
}
