plugins {
    id("mikomi.android.library")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.data" }

dependencies {
    add("api", project(":core:model"))
    add("implementation", project(":core:common"))
    add("implementation", project(":core:network"))
    add("implementation", project(":core:database"))
    add("implementation", project(":core:datastore"))
    add("implementation", libs.kotlinx.coroutines.android)
}
