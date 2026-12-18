plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.componentpro" }

// 业务通用组件：认识 Anime / Episode，但不知道任何具体页面。
dependencies {
    add("api", project(":core:component"))
    add("api", project(":core:model"))
    // Image 统一走 Coil，页面不再直接依赖 Coil
    add("implementation", libs.coil.compose)
}
