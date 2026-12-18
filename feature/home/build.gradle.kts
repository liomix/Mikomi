plugins { id("mikomi.android.feature") }

android { namespace = "com.liomix.mikomi.feature.home" }

dependencies {
    // 轮播的封面图
    add("implementation", libs.coil.compose)
}
