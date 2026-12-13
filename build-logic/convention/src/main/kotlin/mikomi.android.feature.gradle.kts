import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    id("mikomi.android.library.compose")
    id("mikomi.android.hilt")
}

val libs = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")

dependencies {
    add("implementation", project(":core:common"))
    add("implementation", project(":core:model"))
    // 一条依赖拿到整条 UI 链路：layout -> component-pro -> component -> designsystem
    add("implementation", project(":core:layout"))
    add("implementation", project(":core:data"))

    add("implementation", libs.findLibrary("androidx-navigation-compose").get())
    add("implementation", libs.findLibrary("androidx-lifecycle-viewmodel-compose").get())
    add("implementation", libs.findLibrary("androidx-lifecycle-runtime-compose").get())
    add("implementation", libs.findLibrary("androidx-hilt-navigation-compose").get())
    add("implementation", libs.findLibrary("kotlinx-serialization-json").get())
}
