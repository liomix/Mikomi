plugins { id("mikomi.android.library.compose") }

android { namespace = "com.liomix.mikomi.core.common" }

dependencies {
    add("api", project(":core:model"))
    add("implementation", libs.kotlinx.coroutines.android)
}
