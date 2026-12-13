plugins {
    id("mikomi.android.library.compose")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.media" }

dependencies {
    add("api", project(":core:model"))
    add("api", libs.androidx.media3.exoplayer)
    add("api", libs.androidx.media3.ui.compose.material3)
    add("implementation", libs.androidx.media3.ui)
    add("implementation", libs.kotlinx.coroutines.android)
}
