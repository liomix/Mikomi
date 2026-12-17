package com.liomix.mikomi.feature.profile.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.component.EmptyState

/**
 * 个人页「历史」标签的内容区：观看记录。
 *
 * 当前没有数据源，先以空态占位；后续接上列表后，条目点击通过页面回传给 app 层跳详情。
 */
@Composable
internal fun HistoryContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            title = "还没有动态",
            description = "发布照片和视频，展示在你的个人主页上",
        )
    }
}
