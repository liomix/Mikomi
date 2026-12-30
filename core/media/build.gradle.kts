plugins {
    // PlayerSurface 是 Compose 组件；media3 只在模块内用，不泄漏给 feature
    id("mikomi.android.library.compose")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.media" }

dependencies {
    add("implementation", project(":core:network"))
    add("implementation", libs.coil.compose)
    add("implementation", libs.coil.network.okhttp)
    add("implementation", libs.okhttp)

    // 播放器：ExoPlayer + HLS 模块（m3u8 必需）+ PlayerView 用的 ui
    add("implementation", libs.androidx.media3.exoplayer)
    add("implementation", libs.androidx.media3.database)
    add("implementation", libs.androidx.media3.exoplayer.hls)
    add("implementation", libs.androidx.media3.ui)
    add("implementation", libs.kotlinx.coroutines.android)
}
