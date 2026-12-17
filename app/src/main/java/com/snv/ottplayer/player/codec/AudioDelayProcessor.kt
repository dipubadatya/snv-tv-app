package com.snv.ottplayer.player.codec

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

/**
 * Circular ring-buffer PCM AudioProcessor reconstructed from `Lnc1` (`implements Lcm`)
 * extended with smooth soft-knee Audio Boost (`100%..300%` gain without digital clipping):
 * - Extends [BaseAudioProcessor] for safe Media3 1.5.1 pipeline lifecycle handling.
 * - Supports live A/V sync offset (`delayMs` in 0..5000 ms) AND live volume boost (`boostPercent` in 100..300).
 */
@OptIn(UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {

    @Volatile
    var delayMs: Long = 0L
        set(value) {
            field = value.coerceIn(0L, 5_000L)
        }

    @Volatile
    var boostPercent: Int = 100
        set(value) {
            val clamped = value.coerceIn(100, 300)
            field = clamped
            gainFactor = when {
                clamped <= 100 -> 1.0f
                clamped <= 150 -> 1.0f + ((clamped - 100) / 50f) * 0.65f
                clamped <= 200 -> 1.65f + ((clamped - 150) / 50f) * 0.80f
                else -> 2.45f + ((clamped - 200) / 100f) * 1.15f
            }
        }

    @Volatile
    private var gainFactor: Float = 1.0f

    private var bytesPerFrame: Int = 0
    private var ringBuffer: ByteArray = ByteArray(0)
    private var readPos: Int = 0
    private var bufferedBytes: Int = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (!Util.isEncodingLinearPcm(inputAudioFormat.encoding) ||
            inputAudioFormat.bytesPerFrame == C.LENGTH_UNSET ||
            inputAudioFormat.bytesPerFrame <= 0
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        bytesPerFrame = inputAudioFormat.bytesPerFrame
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val targetDelayBytes = computeTargetDelayBytes()
        if (targetDelayBytes == 0 && bufferedBytes == 0) {
            val out = replaceOutputBuffer(remaining)
            writeByteBufferWithGain(inputBuffer, out, remaining)
            out.flip()
            return
        }

        ensureRingCapacity(bufferedBytes + remaining)
        appendToRing(inputBuffer, remaining)

        val excess = bufferedBytes - targetDelayBytes
        if (excess > 0) {
            val alignedDrain = (excess / bytesPerFrame) * bytesPerFrame
            if (alignedDrain > 0) {
                drainFromRing(alignedDrain)
            }
        }
    }

    private fun writeByteBufferWithGain(src: ByteBuffer, dst: ByteBuffer, byteCount: Int) {
        val gain = gainFactor
        if (gain <= 1.01f) {
            dst.put(src)
            return
        }
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                val sampleCount = byteCount / 2
                val startPos = src.position()
                src.order(ByteOrder.LITTLE_ENDIAN)
                dst.order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sampleCount) {
                    val sample = src.getShort(startPos + i * 2)
                    dst.putShort(softLimit16Bit(sample * gain))
                }
                val remBytes = byteCount - sampleCount * 2
                src.position(startPos + sampleCount * 2)
                for (i in 0 until remBytes) {
                    dst.put(src.get())
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val sampleCount = byteCount / 4
                val startPos = src.position()
                src.order(ByteOrder.LITTLE_ENDIAN)
                dst.order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sampleCount) {
                    val sample = src.getFloat(startPos + i * 4)
                    dst.putFloat(softLimitFloat(sample * gain))
                }
                val remBytes = byteCount - sampleCount * 4
                src.position(startPos + sampleCount * 4)
                for (i in 0 until remBytes) {
                    dst.put(src.get())
                }
            }
            else -> dst.put(src)
        }
    }

    private fun writeBytesWithGain(src: ByteArray, offset: Int, count: Int, dst: ByteBuffer) {
        val gain = gainFactor
        if (gain <= 1.01f) {
            dst.put(src, offset, count)
            return
        }
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                var idx = offset
                val end = offset + (count and 0x7FFFFFFE)
                while (idx < end) {
                    val lo = src[idx].toInt() and 0xFF
                    val hi = src[idx + 1].toInt() shl 8
                    val sample = (hi or lo).toShort().toFloat()
                    val boosted = softLimit16Bit(sample * gain).toInt()
                    dst.put((boosted and 0xFF).toByte())
                    dst.put(((boosted ushr 8) and 0xFF).toByte())
                    idx += 2
                }
                if (idx < offset + count) {
                    dst.put(src[idx])
                }
            }
            else -> dst.put(src, offset, count)
        }
    }

    private fun softLimit16Bit(amplified: Float): Short {
        val sign = if (amplified < 0f) -1f else 1f
        val mag = abs(amplified)
        val knee = 22_000f
        val limited = if (mag <= knee) {
            mag
        } else {
            val headroom = 32_767f - knee
            knee + headroom * tanh(((mag - knee) / 14_000f).toDouble()).toFloat()
        }
        return (sign * limited).toInt().coerceIn(-32_768, 32_767).toShort()
    }

    private fun softLimitFloat(amplified: Float): Float {
        val sign = if (amplified < 0f) -1f else 1f
        val mag = abs(amplified)
        val knee = 0.68f
        val limited = if (mag <= knee) {
            mag
        } else {
            val headroom = 0.99f - knee
            knee + headroom * tanh(((mag - knee) / 0.45f).toDouble()).toFloat()
        }
        return (sign * limited).coerceIn(-0.995f, 0.995f)
    }

    override fun onQueueEndOfStream() {
        if (bufferedBytes > 0) {
            drainFromRing(bufferedBytes)
        }
    }

    override fun onFlush() {
        readPos = 0
        bufferedBytes = 0
    }

    override fun onReset() {
        readPos = 0
        bufferedBytes = 0
        bytesPerFrame = 0
        ringBuffer = ByteArray(0)
    }

    private fun computeTargetDelayBytes(): Int {
        if (delayMs <= 0L || bytesPerFrame <= 0 || inputAudioFormat.sampleRate <= 0) return 0
        val frames = (inputAudioFormat.sampleRate.toLong() * delayMs) / 1_000L
        return (frames * bytesPerFrame.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun ensureRingCapacity(needed: Int) {
        if (needed <= ringBuffer.size) return
        val fiveSecBytes = (inputAudioFormat.sampleRate.toLong() * 5_000L / 1_000L) * bytesPerFrame.toLong()
        val newCap = max(needed.toLong(), fiveSecBytes + needed.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val next = ByteArray(newCap)
        var copied = 0
        while (copied < bufferedBytes) {
            val srcPos = (readPos + copied) % ringBuffer.size
            val chunk = min(bufferedBytes - copied, ringBuffer.size - srcPos)
            System.arraycopy(ringBuffer, srcPos, next, copied, chunk)
            copied += chunk
        }
        ringBuffer = next
        readPos = 0
    }

    private fun appendToRing(inputBuffer: ByteBuffer, count: Int) {
        var written = 0
        while (written < count) {
            val writePos = (readPos + bufferedBytes) % ringBuffer.size
            val chunk = min(count - written, ringBuffer.size - writePos)
            inputBuffer.get(ringBuffer, writePos, chunk)
            bufferedBytes += chunk
            written += chunk
        }
    }

    private fun drainFromRing(count: Int) {
        val toRead = min(count, bufferedBytes)
        if (toRead <= 0) return
        val out = replaceOutputBuffer(toRead)
        var drained = 0
        while (drained < toRead) {
            val srcPos = (readPos + drained) % ringBuffer.size
            val chunk = min(toRead - drained, ringBuffer.size - srcPos)
            writeBytesWithGain(ringBuffer, srcPos, chunk, out)
            drained += chunk
        }
        out.flip()
        readPos = if (ringBuffer.isNotEmpty()) (readPos + toRead) % ringBuffer.size else 0
        bufferedBytes -= toRead
    }
}
