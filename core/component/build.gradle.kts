plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.component" }

// 基础通用组件：无业务语义，换一个 App 也能直接用。
dependencies {
    add("api", project(":core:theme"))
    add("implementation", libs.coil.compose)
    add("implementation", libs.coil.network.okhttp)
    // 图标库只在这里出现一次：对外暴露的是 ImageVector 与 IconSource，不是 Tabler 的类型
    add("implementation", libs.tabler.icons)
    // 矢量动画同理：资源在 src/main/res/raw，对外只暴露资源 id 与 LottieIcon
    add("implementation", libs.lottie.compose)
    // 底部抽屉可见时消费系统返回键
    add("implementation", libs.androidx.activity.compose)
}
