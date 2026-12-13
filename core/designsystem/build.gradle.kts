plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.designsystem" }

// 只有设计令牌：颜色、字体、形状、图标。这里不出现任何 @Composable 组件。
dependencies {
    add("api", project(":core:model"))
    add("api", libs.tabler.icons)
}
