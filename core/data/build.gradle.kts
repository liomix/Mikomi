plugins {
    id("mikomi.android.library")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.data" }

dependencies {
    add("api", project(":core:model"))
    // DanmakuFeed 对外暴露 DanmakuTimeline，时间轴类型随数据层 API 一起可见
    add("api", project(":core:danmaku"))
    add("implementation", project(":core:common"))
    add("implementation", project(":core:network"))
    add("implementation", project(":core:database"))
    add("implementation", project(":core:datastore"))
    // 缓存刷新时间直接存独立 DataStore（数据源在 core/data/cache）
    add("implementation", libs.androidx.datastore.preferences)
    add("implementation", libs.kotlinx.coroutines.android)
    add("implementation", libs.okhttp)
    add("implementation", libs.jsoup)
}
