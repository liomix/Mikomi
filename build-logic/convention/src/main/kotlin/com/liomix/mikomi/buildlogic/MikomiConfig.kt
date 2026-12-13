package com.liomix.mikomi.buildlogic

/**
 * 所有模块共享的 Android 编译约束。
 *
 * 只在这里维护一次版本号，避免 15 个模块各自写 compileSdk 漂移。
 */
object MikomiConfig {
    const val COMPILE_SDK = 37
    const val COMPILE_SDK_MINOR = 2
    const val MIN_SDK = 24
    const val TARGET_SDK = 37

    /** 与 AGP 9 内置 Kotlin 的 JVM 目标保持一致，避免 KGP 与 javac 目标错位。 */
    const val JVM_TARGET = 17
}
