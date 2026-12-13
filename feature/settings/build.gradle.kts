plugins { id("mikomi.android.feature") }

android { namespace = "com.liomix.mikomi.feature.settings" }

dependencies {
    // 设置读写走 DataStore，属于本 feature 的直接依赖
    add("implementation", project(":core:datastore"))
}
