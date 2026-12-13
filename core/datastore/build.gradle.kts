plugins {
    id("mikomi.android.library")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.datastore" }

dependencies {
    add("implementation", project(":core:common"))
    add("implementation", libs.androidx.datastore.preferences)
    add("implementation", libs.kotlinx.coroutines.android)
}
