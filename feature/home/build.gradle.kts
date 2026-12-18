plugins { id("mikomi.android.feature") }

android { namespace = "com.liomix.mikomi.feature.home" }

dependencies {
    add("implementation", project(":core:datastore"))
}
