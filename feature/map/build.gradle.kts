plugins { id("mikomi.android.feature") }

android { namespace = "com.liomix.mikomi.feature.map" }

dependencies {
    // BackHandler：搜索态优先吃掉系统返回键
    add("implementation", libs.androidx.activity.compose)
    // 搜索建议的封面
    add("implementation", libs.coil.compose)
    // WindowCompat：地图页把状态栏图标临时转深色（浅色地图上浅图标看不见）
    add("implementation", libs.androidx.core.ktx)
}
