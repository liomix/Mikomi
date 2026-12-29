package com.liomix.mikomi.feature.profile

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.WatchHistory

/**
 * 个人页状态。
 *
 * 两个列表为 `null` 表示本地数据流尚未首次发射（刚进页面、还在读库），
 * 与“已加载但为空”（空列表）区分开：页面据此不显示空态，避免进页 / 转场瞬间闪一下「暂无…」。
 */
data class ProfileUiState(
    val collections: List<Anime>? = null,
    val history: List<WatchHistory>? = null,
)
