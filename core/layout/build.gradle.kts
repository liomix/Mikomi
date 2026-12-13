plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.layout" }

// 页面骨架（shell）与版面编排（layout）：只负责「怎么摆」，不负责「摆什么」。
dependencies {
    add("api", project(":core:component-pro"))
}
