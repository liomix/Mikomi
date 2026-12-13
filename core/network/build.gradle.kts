plugins {
    id("mikomi.android.library")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.network" }

dependencies {
    add("implementation", project(":core:common"))

    add("implementation", libs.retrofit)
    add("implementation", libs.retrofit.converter.kotlinx.serialization)
    add("implementation", libs.okhttp)
    add("implementation", libs.okhttp.logging.interceptor)
    add("implementation", libs.kotlinx.serialization.json)
    add("implementation", libs.kotlinx.coroutines.android)
}
