pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Mikomi"

include(":app")

// 共享内核：单向依赖，永不反向依赖 feature
include(":core:common")
include(":core:model")
include(":core:network")
include(":core:database")
include(":core:datastore")
include(":core:media")
include(":core:danmaku")
include(":core:data")

// UI 链路：设计系统 → 基础组件 → 业务组件 → 页面骨架/版面
include(":core:theme")
include(":core:component")
include(":core:component-pro")
include(":core:layout")

// 业务特性：彼此隔离，只经由导航契约通信
include(":feature:home")
include(":feature:search")
include(":feature:map")
include(":feature:detail")
include(":feature:player")
include(":feature:profile")
include(":feature:settings")
