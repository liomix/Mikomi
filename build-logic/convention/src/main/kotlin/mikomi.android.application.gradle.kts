import com.liomix.mikomi.buildlogic.MikomiConfig
import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

val libs = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")

android {
    compileSdk {
        version = release(MikomiConfig.COMPILE_SDK) {
            minorApiLevel = MikomiConfig.COMPILE_SDK_MINOR
        }
    }

    defaultConfig {
        minSdk = MikomiConfig.MIN_SDK
        targetSdk = MikomiConfig.TARGET_SDK
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    add("implementation", libs.findLibrary("hilt-android").get())
    add("ksp", libs.findLibrary("hilt-compiler").get())
    add("implementation", platform(libs.findLibrary("androidx-compose-bom").get()))
    add("implementation", libs.findLibrary("androidx-compose-material3").get())
    add("implementation", libs.findLibrary("androidx-compose-ui").get())
    add("implementation", libs.findLibrary("androidx-compose-ui-tooling-preview").get())
    add("implementation", libs.findLibrary("androidx-activity-compose").get())
    add("debugImplementation", libs.findLibrary("androidx-compose-ui-tooling").get())
}
