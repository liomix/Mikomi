plugins {
    id("mikomi.android.library")
    id("mikomi.android.hilt")
}

android { namespace = "com.liomix.mikomi.core.database" }

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    add("implementation", project(":core:common"))
    add("implementation", project(":core:model"))

    add("api", libs.androidx.room.runtime)
    add("implementation", libs.androidx.room.ktx)
    add("ksp", libs.androidx.room.compiler)
    add("implementation", libs.kotlinx.coroutines.android)
}
