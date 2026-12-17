package com.liomix.mikomi.feature.profile.shared

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState

/**
 * 个人页「收藏」标签的内容区：收藏的作品。
 *
 * 当前没有数据源，先在一张圆角卡片里放空态占位；后续接上动漫卡片网格后，
 * 条目点击通过页面回传给 app 层跳详情。
 */
@Composable
internal fun CollectContent(modifier: Modifier = Modifier) {
    Container(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(),
    ) {
        EmptyState(
            title = "暂无收藏",
            description = "收藏的作品会显示在这里",
            modifier = Modifier.fillMaxSize(),
        )
    }
}
