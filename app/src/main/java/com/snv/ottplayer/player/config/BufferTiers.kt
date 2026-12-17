package com.snv.ottplayer.player.config

import android.app.ActivityManager
import android.content.Context
import com.snv.ottplayer.domain.model.MediaKind
import kotlin.math.max
import kotlin.math.min

/**
 * Exact 5-tier buffer configuration extracted from `Lod3.<clinit>` and `Lhe3.a/b/c`.
 *
 * Tiers:
 *  - 0 (Default / Normal): min=max=15_000 ms, playback=rebuffer=1_250 ms
 *  - 1 (Large):            min=max=30_000 ms, playback=rebuffer=5_000 ms
 *  - 2 (Very Large):       min=max=60_000 ms, playback=rebuffer=10_000 ms
 *  - 3 (Maximum / Slow):   min=max=250_000 ms, playback=rebuffer=45_000 ms
 *  - 4 (Minimum / Fast):   min=max=1_500 ms, playback=rebuffer=1_000 ms
 */
object BufferTiers {
    val MIN_MAX_BUFFER_MS: IntArray = intArrayOf(15_000, 30_000, 60_000, 250_000, 1_500)
    val PLAYBACK_REBUFFER_MS: IntArray = intArrayOf(1_250, 5_000, 10_000, 45_000, 1_000)

    const val DEFAULT_ALLOCATION_SIZE_BYTES: Int = 65_536 // DefaultAllocator 64 KiB
    const val MAX_HEAP_BUDGET_BYTES: Long = 150_994_944L // 144 MiB cap
    const val STANDARD_TARGET_CAP_BYTES: Long = 33_554_432L // 32 MiB standard LoadControl cap
    const val SOFT_BUFFERED_GUARD_US: Long = 2_000_000L // 2_000_000 us minimum buffered safety

    data class Spec(
        val tierIndex: Int,
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
    )

    fun resolveTierIndex(kind: MediaKind, liveTierIndex: Int, vodTierIndex: Int): Int {
        val raw = if (kind != MediaKind.LIVE && vodTierIndex >= 0) vodTierIndex else liveTierIndex
        return raw.coerceIn(0, MIN_MAX_BUFFER_MS.lastIndex)
    }

    fun getSpec(tierIndex: Int): Spec {
        val clamped = tierIndex.coerceIn(0, MIN_MAX_BUFFER_MS.lastIndex)
        val minMax = MIN_MAX_BUFFER_MS[clamped]
        val playRebuf = PLAYBACK_REBUFFER_MS[clamped]
        return Spec(
            tierIndex = clamped,
            minBufferMs = minMax,
            maxBufferMs = minMax,
            bufferForPlaybackMs = playRebuf,
            bufferForPlaybackAfterRebufferMs = playRebuf,
        )
    }

    /**
     * Exact formula from `Lod3.b(J)`:
     * `max(1500L, min(tierMs, (bitrateBps * 8000L) / 8_000_000L))`
     */
    fun computeBitrateCappedBufferMs(tierIndex: Int, bitrateBps: Long): Long {
        val tierMs = MIN_MAX_BUFFER_MS[tierIndex.coerceIn(0, MIN_MAX_BUFFER_MS.lastIndex)].toLong()
        val scaled = (bitrateBps * 8_000L) / 8_000_000L
        return max(1_500L, min(tierMs, scaled))
    }

    /**
     * Exact dynamic heap budget calculation from `Lhe3.a()`:
     * `budget = min(largeMemoryClassMiB / 3, totalMem / 16)`, clamped to 144 MiB,
     * halved on low-RAM devices.
     */
    fun computeHeapBufferBudgetBytes(
        totalMemBytes: Long,
        largeMemoryClassMb: Int,
        isLowRamDevice: Boolean,
    ): Int {
        val largeHeapBytes = largeMemoryClassMb.toLong().coerceAtLeast(16L) * 1_048_576L
        val thirdLargeHeap = largeHeapBytes / 3L
        val sixteenthSystemRam = (totalMemBytes / 16L).coerceAtLeast(16L * 1_048_576L)
        var budget = min(MAX_HEAP_BUDGET_BYTES, min(thirdLargeHeap, sixteenthSystemRam))
        if (isLowRamDevice) {
            budget /= 2L
        }
        return budget.coerceIn(4L * 1_048_576L, Int.MAX_VALUE.toLong()).toInt()
    }

    fun computeHeapBufferBudgetBytes(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return STANDARD_TARGET_CAP_BYTES.toInt()
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return computeHeapBufferBudgetBytes(
            totalMemBytes = memInfo.totalMem,
            largeMemoryClassMb = am.largeMemoryClass,
            isLowRamDevice = am.isLowRamDevice,
        )
    }
}
