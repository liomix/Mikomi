package com.liomix.mikomi.core.layout.shell

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.MikomiTheme

/**
 * 一个 tab 只描述「长什么样」，不描述「去哪里」。
 * 放 route 进来，等于把导航策略塞进基础组件，别的 App 就没法复用了。
 */
@Immutable
data class BottomNavigationItem(
    val icon: ImageVector,
    val label: String,
)

/**
 * 底部导航：固定 3~5 个同级目的地，选中态与跳转全由调用方持有。
 *
 * 不在这里做 popUpTo / saveState 这类返回栈策略 —— 那取决于调用方的导航图，
 * 基础组件不该猜。
 */
@Composable
fun BottomNavigationBar(
    items: List<BottomNavigationItem>,
    selectedIndex: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 底栏盖在内容上方，所以用玻璃材质：底色让出来，圆角在屏幕边缘没有意义，取直角
    Glass(
        alpha = MikomiTheme.glass.barAlpha,
        modifier = modifier.fillMaxWidth(),
        shape = RectangleShape,
    ) {
        NavigationBar(
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
        ) {
            items.forEachIndexed { index, item ->
                NavigationBarItem(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    // label 已经给了可读文字，图标的 contentDescription 留给 null，避免读屏念两遍
                    icon = {
                        MikomiIcon(
                            source = item.icon,
                            contentDescription = null,
                            size = IconSize.Large,
                        )
                    },
                    label = { Text(text = item.label) },
                )
            }
        }
    }
}
