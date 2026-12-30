package com.liomix.mikomi.feature.player

import com.liomix.mikomi.core.data.repository.ProfileWatchHistoryRepository
import com.liomix.mikomi.core.media.player.PlaybackState
import com.liomix.mikomi.core.model.WatchHistory
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 观看历史回写器：把「什么时候该写、写哪一条、按顺序落库」从播放页状态机里独立出来。
 *
 * 节流规则：
 * - 平时按 [SAVE_INTERVAL_MILLIS] 节流：进度轮询 200ms 一次，不能每次都落库；
 * - 暂停、拖动进度（位置跳变）立刻回写，不等节流；
 * - 同一部番一条记录，主键覆盖为最近观看的那一集。
 *
 * 写入走单并发串行作用域：先发起的旧进度不会被后发起的覆盖顺序打乱；
 * 不随 viewModelScope 取消 —— 退出播放页时最后一笔强制回写仍要落盘。
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PlaybackHistoryRecorder(
    private val repository: ProfileWatchHistoryRepository,
) {

    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var lastSavedAtMs = 0L
    private var lastPositionMs = 0L
    private var wasPlaying = false

    /** 订阅进度时调用：按节流 / 暂停 / 拖动跳变决定是否回写；[buildEntry] 返回 null 表示当前无可写快照 */
    fun onState(
        state: PlaybackState,
        buildEntry: (positionMs: Long, durationMs: Long, updatedAtEpochMs: Long) -> WatchHistory?,
    ) {
        val position = state.positionMs
        val paused = wasPlaying && !state.isPlaying
        val jumped = abs(position - lastPositionMs) >= SEEK_JUMP_THRESHOLD_MS
        wasPlaying = state.isPlaying
        lastPositionMs = position
        val now = System.currentTimeMillis()
        if (position > 0L && (now - lastSavedAtMs >= SAVE_INTERVAL_MILLIS || paused || jumped)) {
            persist(position, state.durationMs, now, buildEntry)
        }
    }

    /** 立即回写当前进度（暂停 / 退后台 / 离开页面 / 切集 / 换源 / 小标题变化） */
    fun flush(
        state: PlaybackState,
        buildEntry: (positionMs: Long, durationMs: Long, updatedAtEpochMs: Long) -> WatchHistory?,
    ) {
        persist(state.positionMs, state.durationMs, System.currentTimeMillis(), buildEntry)
    }

    private fun persist(
        positionMs: Long,
        durationMs: Long,
        updatedAtEpochMs: Long,
        buildEntry: (positionMs: Long, durationMs: Long, updatedAtEpochMs: Long) -> WatchHistory?,
    ) {
        if (positionMs <= 0L) return
        val entry = buildEntry(positionMs, durationMs, updatedAtEpochMs) ?: return
        lastSavedAtMs = updatedAtEpochMs
        writeScope.launch { repository.record(entry) }
    }

    private companion object {
        const val SAVE_INTERVAL_MILLIS = 5_000L
        const val SEEK_JUMP_THRESHOLD_MS = 2_000L
    }
}
