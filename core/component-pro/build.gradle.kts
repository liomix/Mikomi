plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.componentpro" }

// 业务通用组件：认识 Anime / Episode，但不知道任何具体页面。
dependencies {
    add("api", project(":core:component"))
    add("api", project(":core:model"))
    // 弹幕层直接消费引擎的时间轴 / 场景模型，对外也暴露弹幕设置组件
    add("api", project(":core:danmaku"))
}
