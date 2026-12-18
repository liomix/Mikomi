plugins {
    id("mikomi.android.library")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.media" }

dependencies {
    add("implementation", project(":core:network"))
    add("implementation", libs.coil.compose)
    add("implementation", libs.coil.network.okhttp)
    add("implementation", libs.okhttp)
}
