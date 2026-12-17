package com.liomix.mikomi.feature.profile.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.component.EmptyState

/**
 * 个人页「收藏」标签的内容区：收藏的作品。
 *
 * 当前没有数据源，先以空态占位；后续接上列表后，条目点击通过页面回传给 app 层跳详情。
 */
@Composable
internal fun CollectContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            title = "暂无已归档的动态",
            description = "只有你能看到已归档的动态，除非你选择将它们保留在个人主页上。",
        )
    }
}
