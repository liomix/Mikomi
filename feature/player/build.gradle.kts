plugins { id("mikomi.android.feature") }

android { namespace = "com.liomix.mikomi.feature.player" }

dependencies {
    // 播放器控制器与画面本体住在 core:media；media3 只在那里面出现，不在这里直接用
    add("implementation", project(":core:media"))
    // 弹幕开关与设置直接读写同一份用户设置
    add("implementation", project(":core:datastore"))
}
