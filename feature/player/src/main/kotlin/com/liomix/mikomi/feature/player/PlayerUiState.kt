package com.liomix.mikomi.feature.player

import com.liomix.mikomi.core.componentpro.PlaybackPickerState
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import com.liomix.mikomi.core.data.repository.DanmakuStatus
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.feature.player.shared.PlayerTab

/**
 * 播放页状态：版面用到的都收在这里。
 *
 * 各项：顶栏标题、当前标签、弹幕设置 / 时间轴 / 加载态、当前视频源名与线路名（源名未知时为空）、
 * 选集加载 / 失败态、选集排序方向与当前播放集、换源抽屉、一次性失败提示、播放阶段。
 */
data class PlayerUiState(
    val animeTitle: String = "",
    val selectedTab: PlayerTab = PlayerTab.Episodes,
    /** 弹幕全局设置：开关、样式与屏蔽词都由它提供，页面只读不改副本 */
    val danmakuSettings: DanmakuSettings = DanmakuSettings(),
    /** 当前集弹幕时间轴（未过滤；显示类型与屏蔽词在弹幕层按实时设置过滤） */
    val danmakuTimeline: DanmakuTimeline = DanmakuTimeline.Empty,
    /** 当前集弹幕加载阶段 */
    val danmakuStatus: DanmakuStatus = DanmakuStatus.Loading,
    val sourceName: String = "",
    /** 当前线路名（线路1、线路2…）：与源名一起显示在数据源标签上 */
    val lineName: String = "",
    val commentCount: Int? = null,
    val isEpisodesLoading: Boolean = false,
    val episodes: List<EpisodeItem> = emptyList(),
    /** 探源失败原因：选集区据此显示空态与重试入口；重新探测或选中线路时清空 */
    val episodesError: String? = null,
    val selectedEpisodeId: String? = null,
    val order: EpisodeOrder = EpisodeOrder.Ascending,
    /** 当前正在播 / 选中的集号（1 起）：换源后仍用它定位同一集 */
    val currentEpisodeNumber: Int = 1,
    /** 网页换源抽屉（与详情页共用同一份 PlaybackPickerState / 组件） */
    val playbackPicker: PlaybackPickerState = PlaybackPickerState(),
    /** 一次性的播放失败提示；页面展示后调 onPlaybackErrorShown 清掉 */
    val playbackError: String? = null,
    /** 播放阶段：决定画面状态层与隐藏 WebView 的挂载，是“是否在解析”的唯一事实来源 */
    val phase: PlayerPhase = PlayerPhase.Idle,
)

/** 播放阶段：要流、嗅探、等首帧、播放中分开，遮罩只在 [isResolving] 期间显示 */
sealed interface PlayerPhase {

    data object Idle : PlayerPhase

    /** 正在探测视频源、定位线路与选集，尚未决定哪一集出流 */
    data object Searching : PlayerPhase

    /** 正在向视频源要流（解析地址），尚未决定走原生还是网页 */
    data object Preparing : PlayerPhase

    /** 隐藏 WebView 加载播放页，等站点播放器自己发流请求 */
    data class Sniffing(val pageUrl: String, val userAgent: String) : PlayerPhase

    /** 已接手流并交给 Media3，等第一帧真的画出来再撤遮罩 */
    data object Starting : PlayerPhase

    data object Playing : PlayerPhase
}

/** 画面区是否处于“查找 / 解析 / 起播中”：这些阶段显示黑底状态层 */
val PlayerPhase.isResolving: Boolean
    get() = resolvingText != null

/** 黑底状态层上的阶段文案：查找片源 / 解析地址，非解析阶段为 null */
val PlayerPhase.resolvingText: String?
    get() = when (this) {
        PlayerPhase.Searching -> "正在查找片源..."
        PlayerPhase.Preparing, is PlayerPhase.Sniffing, PlayerPhase.Starting -> "正在解析..."
        PlayerPhase.Idle, PlayerPhase.Playing -> null
    }

/** 黑底状态层上的加载动画：查找片源用 1，解析地址用 2，非解析阶段为 null */
val PlayerPhase.resolvingAnimation: Int?
    get() = when (this) {
        PlayerPhase.Searching -> ComponentR.raw.loading_player_1
        PlayerPhase.Preparing, is PlayerPhase.Sniffing, PlayerPhase.Starting ->
            ComponentR.raw.loading_player_2
        PlayerPhase.Idle, PlayerPhase.Playing -> null
    }

/** 选集排序方向：正序（集号小在前）或倒序 */
enum class EpisodeOrder {
    Ascending,
    Descending,
}

/**
 * 选集网格里的一集（页面模型，不是站点原始数据）。
 *
 * @param id 稳定标识（站点该集地址或本地行 id）：用于选中判断、点击回传与列表 key
 * @param number 集号：卡片主行显示「第 N 集」，也是排序依据
 * @param title 这一集的小标题（Bangumi 优先，缺失时回退站点集名；可空，空时卡片只显示集号）
 */
data class EpisodeItem(
    val id: String,
    val number: Int,
    val title: String? = null,
)
