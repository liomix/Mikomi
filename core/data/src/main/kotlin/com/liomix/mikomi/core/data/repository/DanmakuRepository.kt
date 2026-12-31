package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import kotlinx.coroutines.flow.Flow

/**
 * 弹幕仓库：弹幕数据的唯一入口。
 *
 * 页面只订阅 [observe]，缓存读写、匹配源、刷新时机与失败降级全部在数据层内部完成。
 * 传出的时间轴未做屏蔽词 / 类型过滤：那些是播放器的实时设置，由页面用同一份时间轴按当前设置过滤。
 */
interface DanmakuRepository {

    /**
     * 订阅某一集的弹幕：缓存优先、过期刷新、失败降级。
     *
     * 冷流每次订阅先读本地缓存：
     * - 有未过期缓存：发一次 `Ready` 即结束，不联网；
     * - 有过期缓存：先发 `Ready`（旧内容），再联网刷新；成功发新内容，失败保留旧内容静默降级；
     * - 无缓存：先发 `Loading`，成功发 `Ready`（未匹配 / 0 条时为空时间轴），失败发 `Failed`。
     *
     * @param animeId 番剧 id（缓存主键之一）
     * @param title 番剧标题（数据源按标题 + 集号匹配）
     * @param episode 集号（从 1 起，缓存主键之一与匹配共用）
     */
    fun observe(animeId: String, title: String, episode: Int): Flow<DanmakuFeed>
}

/**
 * 某一集弹幕的订阅快照。
 *
 * @property timeline 当前可用弹幕时间轴；`Loading` / `Failed` 时为空
 * @property status 加载阶段
 */
data class DanmakuFeed(
    val timeline: DanmakuTimeline = DanmakuTimeline.Empty,
    val status: DanmakuStatus = DanmakuStatus.Loading,
)

/** 弹幕订阅状态 */
enum class DanmakuStatus {
    /** 本地无可用缓存，等首个网络结果 */
    Loading,

    /** 有结果（可能为空）：命中缓存、刷新成功，或刷新失败但有旧缓存降级 */
    Ready,

    /** 刷新失败且没有旧缓存可降级 */
    Failed,
}
