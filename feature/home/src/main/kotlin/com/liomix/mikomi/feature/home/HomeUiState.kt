package com.liomix.mikomi.feature.home

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Carousel

/** 首页数据：任一列表为空时对应区域保持加载态，不设空状态。 */
data class HomeUiState(
    val carousel: List<Carousel> = emptyList(),
    val trending: List<Anime> = emptyList(),
    /** 轮播图隐藏标题（用户设置，默认开启） */
    val hideCarouselTitle: Boolean = true,
    /** 上划显示顶栏控件：开启时头像与搜索框随顶栏模糊一起显现（用户设置，默认开启） */
    val showTopBarControlsOnScroll: Boolean = true,
    /** 用户下拉触发的刷新是否正在进行：只控制下拉指示器，自动首载不点亮 */
    val isRefreshing: Boolean = false,
    /** 数据源已经到末页：不再触发加载更多 */
    val endReached: Boolean = false,
    /** 正在加载下一页（触底预取） */
    val isLoadingMore: Boolean = false,
)
