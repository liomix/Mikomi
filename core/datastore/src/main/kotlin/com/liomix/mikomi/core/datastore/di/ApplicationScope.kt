package com.liomix.mikomi.core.datastore.di

import javax.inject.Qualifier

/** 进程级协程作用域：只给需要「活到整个应用」的共享状态流用（如设置仓库） */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
