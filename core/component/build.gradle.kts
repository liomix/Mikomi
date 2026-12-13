plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.component" }

// 基础通用组件：无业务语义，换一个 App 也能直接用。
dependencies {
    add("api", project(":core:designsystem"))
    add("implementation", libs.coil.compose)
    add("implementation", libs.coil.network.okhttp)
}
