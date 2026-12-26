plugins {
    id("mikomi.android.application")
}

android {
    namespace = "com.liomix.mikomi"

    defaultConfig {
        applicationId = "com.liomix.mikomi"
        // 本地安装验证由 dev-tools/package.sh 传入递增的 versionCode，避免同版本覆盖被系统拦截
        versionCode = providers.gradleProperty("mikomi.versionCode").orNull?.toIntOrNull() ?: 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    // 组装层：只依赖 feature 的导航契约，不触碰 feature 内部实现
    add("implementation", project(":feature:home"))
    add("implementation", project(":feature:search"))
    add("implementation", project(":feature:map"))
    add("implementation", project(":feature:detail"))
    add("implementation", project(":feature:player"))
    add("implementation", project(":feature:profile"))
    add("implementation", project(":feature:settings"))

    add("implementation", project(":core:theme"))
    // 底栏、顶栏这类外壳在 layout/shell 里，组装层直接画，所以直接依赖 ④⑤ 层
    add("implementation", project(":core:layout"))
    // 底栏由组装层自己画，所以直接用到 ② 层的图标渲染组件
    add("implementation", project(":core:component"))
    // 日夜切换的圆形擦除在 ②-pro：它是需要取景（抓背景帧）的通用组件
    add("implementation", project(":core:component-pro"))
    add("implementation", project(":core:data"))
    add("implementation", project(":core:datastore"))
    add("implementation", project(":core:media"))

    add("implementation", libs.androidx.core.ktx)
    add("implementation", libs.androidx.activity.compose)
    add("implementation", libs.androidx.lifecycle.runtime.ktx)
    add("implementation", libs.androidx.lifecycle.viewmodel.compose)
    add("implementation", libs.androidx.navigation.compose)
    add("implementation", libs.coil.compose)
    add("implementation", libs.androidx.hilt.navigation.compose)

    add("androidTestImplementation", platform(libs.androidx.compose.bom))
    add("androidTestImplementation", libs.androidx.compose.ui.test.junit4)
    add("androidTestImplementation", libs.androidx.espresso.core)
    add("androidTestImplementation", libs.androidx.junit)
    add("debugImplementation", libs.androidx.compose.ui.test.manifest)
}
