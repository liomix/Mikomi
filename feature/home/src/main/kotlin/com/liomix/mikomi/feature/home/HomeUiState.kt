package com.liomix.mikomi.feature.home

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Carousel

/** 首页数据：任一列表为空时对应区域保持加载态，不设空状态。 */
data class HomeUiState(
    val carousel: List<Carousel> = emptyList(),
    val trending: List<Anime> = emptyList(),
    /** 轮播图隐藏标题（用户设置，默认开启） */
    val hideCarouselTitle: Boolean = true,
)
