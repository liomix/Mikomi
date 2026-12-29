package com.liomix.mikomi.feature.detail

import com.liomix.mikomi.core.componentpro.PlaybackPickerState
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.model.AnimeCredits
import com.liomix.mikomi.core.model.Comment
import com.liomix.mikomi.core.model.CoverCrop
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.CreditDetail
import com.liomix.mikomi.core.model.Episode

data class DetailUiState(
    val anime: Anime? = null,
    val episodes: List<Episode> = emptyList(),
    /** 播放选择抽屉（详情页点播放 / 选源 / 选线路） */
    val playbackPicker: PlaybackPickerState = PlaybackPickerState(),
    val isLoading: Boolean = true,
    /** 基础数据（首播/排名/评分、简介/标签、收藏）还在等；封面与标题已由入场信息或旧缓存撑住 */
    val isFactsLoading: Boolean = false,
    /**
     * 入场封面在原入口的形态（路由入场素材声明）：
     * 共享封面转场据此选「竖版海报整块缩放」或「宽幅运营图边界共享元素转场」。
     */
    val previewCoverShape: CoverShape = CoverShape.Poster,
    /** 入场素材的共享元素转场归属 key；没有入场预览时为 null（不登记共享元素转场） */
    val previewSharedElementKey: String? = null,
    /** 入场封面的横向取景中心（各入口按自己图片尺寸声明）；无预览时居中 */
    val previewCrop: CoverCrop = CoverCrop.Center,
    /** 角色 & 主创；本地还没有缓存时两段都是空列表 */
    val credits: AnimeCredits = AnimeCredits(),
    /** 角色 & 主创还在等首批数据（有旧缓存时为 false，直接展示旧值） */
    val isCreditsLoading: Boolean = true,
    /** 角色 & 主创首次加载失败的原因；有旧缓存时为 null */
    val creditsError: String? = null,
    /** 主创详情抽屉状态 */
    val creditDrawer: CreditDrawerUiState = CreditDrawerUiState(),
    /** 评论标签页状态 */
    val comments: DetailCommentsUiState = DetailCommentsUiState.Idle,
    /**
     * 基础数据刷新失败的原因：只表示**没有本地缓存**时的失败。
     * 有缓存时旧数据本身就是兜底，不在这里报错；
     * 仅带入场预览数据（[anime] 非空但没有缓存）时也会给出，页面保留头部并在概览区显示重试。
     */
    val errorMessage: String? = null,
)

/** 详情页「评论」标签的加载状态：首屏一页，滚到底按页追加 */
sealed interface DetailCommentsUiState {
    /** 还没进入过评论标签 */
    data object Idle : DetailCommentsUiState

    /** 首屏加载中 */
    data object Loading : DetailCommentsUiState

    data class Loaded(
        val comments: List<Comment>,
        val hasMore: Boolean,
        /** 正在追加下一页 */
        val appending: Boolean = false,
        /** 追加下一页失败（底部显示重试，不动已加载内容） */
        val appendFailed: Boolean = false,
    ) : DetailCommentsUiState

    data class Error(val message: String) : DetailCommentsUiState
}

/**
 * 主创详情抽屉：点击角色 / 主创卡片后从底边弹出，资料与吐槽各自加载、互不阻塞。
 *
 * 关闭时不立刻清空数据：抽屉退场动画期间还要继续绘制上一次的内容，下次打开直接整体覆盖。
 *
 * @param visible 是否显示抽屉
 * @param credit 被点击卡片上的已知信息：资料回来前先用它撑住头像与名字
 * @param detail 人物资料（基本信息 / 简介）
 * @param comments 吐槽
 */
data class CreditDrawerUiState(
    val visible: Boolean = false,
    val credit: AnimeCredit? = null,
    val detail: CreditDetailUiState = CreditDetailUiState.Hidden,
    val comments: CreditCommentsUiState = CreditCommentsUiState.Hidden,
)

/** 主创资料的加载状态 */
sealed interface CreditDetailUiState {
    data object Hidden : CreditDetailUiState

    data object Loading : CreditDetailUiState

    data class Loaded(val detail: CreditDetail) : CreditDetailUiState

    data class Error(val message: String?) : CreditDetailUiState
}

/** 主创吐槽的加载状态 */
sealed interface CreditCommentsUiState {
    data object Hidden : CreditCommentsUiState

    data object Loading : CreditCommentsUiState

    data class Loaded(val comments: List<Comment>) : CreditCommentsUiState

    data class Error(val message: String?) : CreditCommentsUiState
}
