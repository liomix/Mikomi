package com.liomix.mikomi.core.danmaku.timeline

import com.liomix.mikomi.core.model.Danmaku

/**
 * 不可变弹幕时间轴：按出现时刻排序，并按固定时间桶建立索引。
 *
 * 播放时每帧只关心「上一帧到这一帧」之间要入场的弹幕，不需要扫全表：
 * 桶内条目沿用全局时间顺序，跨越到某桶时边界用二分定位范围，被完整覆盖的中间桶直接整段取用。
 */
class DanmakuTimeline private constructor(
    private val entries: List<Danmaku>,
    private val bucketStart: IntArray,
    private val bucketEnd: IntArray,
) {

    val size: Int get() = entries.size

    val isEmpty: Boolean get() = entries.isEmpty()

    /**
     * 取出现时刻落在闭区间 `[fromMs, toMs]` 内的弹幕，按时间升序返回。
     *
     * @param fromMs 起始时刻（含）
     * @param toMs 结束时刻（含）
     */
    fun window(fromMs: Long, toMs: Long): List<Danmaku> {
        if (entries.isEmpty() || fromMs > toMs || toMs < 0L) return emptyList()
        val from = fromMs.coerceAtLeast(0L)
        val firstBucket = (from / BucketMs).toInt()
        val lastBucket = (toMs / BucketMs).toInt()
        if (firstBucket >= bucketStart.size) return emptyList()
        val last = lastBucket.coerceAtMost(bucketStart.size - 1)
        val result = ArrayList<Danmaku>()
        for (bucket in firstBucket..last) {
            val start = bucketStart[bucket]
            if (start < 0) continue
            val end = bucketEnd[bucket]
            val lower = if (bucket == firstBucket) lowerBound(start, end, from) else start
            val upper = if (bucket == last) upperBound(lower, end, toMs) else end
            for (index in lower until upper) result.add(entries[index])
        }
        return result
    }

    /** 该桶内第一条出现时刻 ≥ [timeMs] 的下标 */
    private fun lowerBound(start: Int, end: Int, timeMs: Long): Int {
        var low = start
        var high = end
        while (low < high) {
            val mid = (low + high) ushr 1
            if (entries[mid].timeMs < timeMs) low = mid + 1 else high = mid
        }
        return low
    }

    /** 该桶内第一条出现时刻 > [timeMs] 的下标 */
    private fun upperBound(start: Int, end: Int, timeMs: Long): Int {
        var low = start
        var high = end
        while (low < high) {
            val mid = (low + high) ushr 1
            if (entries[mid].timeMs <= timeMs) low = mid + 1 else high = mid
        }
        return low
    }

    companion object {
        /** 每个时间桶覆盖的时长（毫秒） */
        private const val BucketMs = 1_000L

        val Empty: DanmakuTimeline = DanmakuTimeline(emptyList(), IntArray(0), IntArray(0))

        /**
         * 由弹幕列表构建时间轴：丢弃空文本与负时间，其余按时间升序（同刻保持原顺序）后分桶。
         */
        fun of(danmaku: List<Danmaku>): DanmakuTimeline {
            val sorted = danmaku
                .filter { it.timeMs >= 0L && it.text.isNotBlank() }
                .sortedBy { it.timeMs }
            if (sorted.isEmpty()) return Empty
            val bucketCount = (sorted.last().timeMs / BucketMs).toInt() + 1
            val starts = IntArray(bucketCount) { -1 }
            val ends = IntArray(bucketCount) { -1 }
            sorted.forEachIndexed { index, item ->
                val bucket = (item.timeMs / BucketMs).toInt()
                if (starts[bucket] < 0) starts[bucket] = index
                ends[bucket] = index + 1
            }
            return DanmakuTimeline(sorted, starts, ends)
        }
    }
}
