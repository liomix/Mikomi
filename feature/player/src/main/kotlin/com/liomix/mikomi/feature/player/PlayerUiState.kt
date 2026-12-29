package com.liomix.mikomi.feature.player

import com.liomix.mikomi.core.componentpro.PlaybackPickerState
import com.liomix.mikomi.feature.player.shared.PlayerTab

/**
 * 播放页状态：版面用到的都收在这里。
 *
 * 视频源层还没接入，选集列表先由页面状态持有（默认空）；
 * 其余项：顶栏标题、当前标签、弹幕开关、当前视频源名（源名未知时为空，标签栏不显示源标签）、
 * 选集排序方向与当前播放集。
 */
data class PlayerUiState(
    val animeTitle: String = "",
    val selectedTab: PlayerTab = PlayerTab.Episodes,
    val danmakuEnabled: Boolean = true,
    val sourceName: String = "",
    /** 当前线路名（线路1、线路2…）：与源名一起显示在数据源标签上 */
    val lineName: String = "",
    val commentCount: Int? = null,
    val isEpisodesLoading: Boolean = false,
    val episodes: List<EpisodeItem> = emptyList(),
    val selectedEpisodeId: String? = null,
    val order: EpisodeOrder = EpisodeOrder.Ascending,
    /** 当前正在播 / 选中的集号（1 起）：换源后仍用它定位同一集 */
    val currentEpisodeNumber: Int = 1,
    /** 网页换源抽屉（与详情页共用同一份 PlaybackPickerState / 组件） */
    val playbackPicker: PlaybackPickerState = PlaybackPickerState(),
    /** 正在出流 / 探测播放地址（用于禁用重复点击与提示） */
    val isResolving: Boolean = false,
    /** 一次性的播放失败提示；页面展示后调 onPlaybackErrorShown 清掉 */
    val playbackError: String? = null,
    /** 播放阶段：决定是否挂隐藏 WebView 与解析遮罩 */
    val phase: PlayerPhase = PlayerPhase.Idle,
)

/** 播放阶段：嗅探中、等首帧、播放中分开，遮罩只在 Resolving / Starting 期间显示 */
sealed interface PlayerPhase {

    data object Idle : PlayerPhase

    /** 隐藏 WebView 加载播放页，等站点播放器自己发流请求 */
    data class Resolving(val pageUrl: String, val userAgent: String) : PlayerPhase

    /** 已接手流并交给 Media3，等第一帧真的画出来再撤遮罩 */
    data object Starting : PlayerPhase

    data object Playing : PlayerPhase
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
