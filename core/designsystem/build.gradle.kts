plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.designsystem" }

// 只有设计令牌：颜色、字体、形状、间距、图标尺寸。这里不出现任何 @Composable 组件，
// 也不依赖图标库 —— 图标资源与渲染都在 core:component。
dependencies {
    add("api", project(":core:model"))
}
