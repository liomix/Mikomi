plugins {
    id("mikomi.android.library")
    id("mikomi.android.hilt")
}

// 弹弹play 开放平台凭证由本机 Gradle 属性注入（~/.gradle/gradle.properties 或 -P 传入），不入库；
// 未配置时留空，弹幕接口按匿名请求发出。
val danDanPlayAppId = providers.gradleProperty("MIKOMI_DANDANPLAY_APP_ID").orElse("")
val danDanPlayAppSecret = providers.gradleProperty("MIKOMI_DANDANPLAY_APP_SECRET").orElse("")

android {
    namespace = "com.liomix.mikomi.core.network"

    defaultConfig {
        buildConfigField("String", "DANDANPLAY_APP_ID", "\"${danDanPlayAppId.get()}\"")
        buildConfigField("String", "DANDANPLAY_APP_SECRET", "\"${danDanPlayAppSecret.get()}\"")
    }
}

dependencies {
    add("implementation", project(":core:common"))

    add("implementation", libs.retrofit)
    add("implementation", libs.retrofit.converter.kotlinx.serialization)
    add("implementation", libs.okhttp)
    add("implementation", libs.okhttp.logging.interceptor)
    add("implementation", libs.kotlinx.serialization.json)
    add("implementation", libs.kotlinx.coroutines.android)
}
