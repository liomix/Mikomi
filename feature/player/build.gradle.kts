plugins { id("mikomi.android.feature") }

android { namespace = "com.liomix.mikomi.feature.player" }

dependencies {
    add("implementation", project(":core:media"))
    add("implementation", libs.androidx.media3.ui)
}
