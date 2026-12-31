plugins { id("mikomi.android.library") }

android { namespace = "com.liomix.mikomi.core.danmaku" }

// 纯弹幕领域与排版引擎：只认领域模型，不碰 IO、播放器或 Compose。
dependencies {
    add("api", project(":core:model"))
}
