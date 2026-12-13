import com.liomix.mikomi.buildlogic.MikomiConfig
import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

/**
 * 预编译脚本里拿不到 `libs` 类型安全访问器，因此显式按别名查目录。
 * 好处是：坐标只有 libs.versions.toml 一份，脚本里写错别名会立刻抛异常。
 */
val libs = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")

android {
    compileSdk {
        version = release(MikomiConfig.COMPILE_SDK) {
            minorApiLevel = MikomiConfig.COMPILE_SDK_MINOR
        }
    }

    defaultConfig {
        minSdk = MikomiConfig.MIN_SDK
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    add("testImplementation", libs.findLibrary("junit").get())
    add("testImplementation", libs.findLibrary("kotlinx-coroutines-test").get())
}
