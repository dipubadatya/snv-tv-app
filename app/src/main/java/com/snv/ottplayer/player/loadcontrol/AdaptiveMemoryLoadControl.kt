package com.snv.ottplayer.player.loadcontrol

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import com.snv.ottplayer.player.config.BufferTiers
import kotlin.math.max
import kotlin.math.min

/**
 * Memory-pressure hysteresis guard modeled on `Lux2.a(boolean)`:
 * - Tracks JVM free headroom against `max(64 MiB, maxMemory / 4)` with +24 MiB clear hysteresis.
 * - Throttles system `ActivityManager.getMemoryInfo` polls to every 3000 ms with +32 MiB clear hysteresis.
 */
class MemoryPressureMonitor(private val context: Context) {
    private var lastSystemCheckElapsedMs: Long = 0L
    private var jvmPressured: Boolean = false
    private var systemPressured: Boolean = false

    fun isUnderMemoryPressure(checkSystem: Boolean = true): Boolean {
        val rt = Runtime.getRuntime()
        val used = rt.totalMemory() - rt.freeMemory()
        val freeHeadroom = rt.maxMemory() - used
        val threshold = max(64L * 1_048_576L, rt.maxMemory() / 4L)
        val clearMargin = threshold + (24L * 1_048_576L)

        jvmPressured = if (jvmPressured) {
            freeHeadroom < clearMargin
        } else {
            freeHeadroom < threshold
        }

        if (checkSystem) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastSystemCheckElapsedMs >= 3_000L) {
                lastSystemCheckElapsedMs = now
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                if (am != null) {
                    val info = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(info)
                    val sysHeadroom = info.availMem - info.threshold
                    systemPressured = info.lowMemory || if (systemPressured) {
                        sysHeadroom < (32L * 1_048_576L)
                    } else {
                        sysHeadroom < 0L
                    }
                }
            }
        }
        return jvmPressured || systemPressured
    }
}

/**
 * Custom Media3 [DefaultLoadControl] subclass matching `Lhe3$a` / `Lhe3$c`:
 * Extending [DefaultLoadControl] directly inherits Media3 1.5.1's [LoadControl] contract
 * (`onPrepared`, `onTracksSelected(Parameters, ...)`, `shouldStartPlayback(Parameters, ...)`,
 * `shouldContinuePreloading`, `onStopped`, `onReleased`, `getAllocator`) while adding the
 * extracted 5-tier buffers (`Lod3`), 64 KiB `DefaultAllocator(trimOnReset = true)`, zero
 * back-buffer, and JVM/system memory-pressure allocator trimming (`Lux2`).
 */
@OptIn(UnstableApi::class)
class AdaptiveMemoryLoadControl private constructor(
    context: Context,
    val tierSpec: BufferTiers.Spec,
    private val internalAllocator: DefaultAllocator,
    val targetBufferBytes: Int,
) : DefaultLoadControl(
    internalAllocator,
    tierSpec.minBufferMs,
    tierSpec.maxBufferMs,
    tierSpec.bufferForPlaybackMs,
    tierSpec.bufferForPlaybackAfterRebufferMs,
    targetBufferBytes,
    true,  // prioritize time thresholds so live HLS segments do not stall under tight byte caps
    10_000, // cap back-buffer at 10s so watched RAM is freed automatically without re-fetch stalls
    false, // retainBackBufferFromKeyframe = false (`Leb1`)
) {

    constructor(
        context: Context,
        tierSpec: BufferTiers.Spec,
        useFullHeapBudget: Boolean,
    ) : this(
        context = context,
        tierSpec = tierSpec,
        internalAllocator = DefaultAllocator(true, BufferTiers.DEFAULT_ALLOCATION_SIZE_BYTES),
        targetBufferBytes = computeTargetBytes(context, useFullHeapBudget),
    )

    private val pressureMonitor = MemoryPressureMonitor(context.applicationContext)
    private var throttledByPressure = false

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val bufferedUs = parameters.bufferedDurationUs
        val minKeepUs = min(BufferTiers.SOFT_BUFFERED_GUARD_US, tierSpec.minBufferMs * 1_000L)
        if (bufferedUs >= minKeepUs && pressureMonitor.isUnderMemoryPressure(checkSystem = true)) {
            throttledByPressure = true
            internalAllocator.setTargetBufferSize(0)
            internalAllocator.trim()
            return false
        }
        if (throttledByPressure) {
            throttledByPressure = false
            internalAllocator.setTargetBufferSize(targetBufferBytes)
        }
        return super.shouldContinueLoading(parameters)
    }

    companion object {
        private fun computeTargetBytes(context: Context, useFullHeapBudget: Boolean): Int {
            val heapBudgetBytes = BufferTiers.computeHeapBufferBudgetBytes(context)
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = am?.isLowRamDevice == true
            return if (useFullHeapBudget) {
                heapBudgetBytes
            } else if (isLowRam) {
                min(heapBudgetBytes / 4, 16 * 1024 * 1024).coerceAtLeast(6 * 1024 * 1024)
            } else {
                min(heapBudgetBytes / 4, BufferTiers.STANDARD_TARGET_CAP_BYTES.toInt())
                    .coerceAtLeast(16 * 1024 * 1024)
            }
        }
    }
}
