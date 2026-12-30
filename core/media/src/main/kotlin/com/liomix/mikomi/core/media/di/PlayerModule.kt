package com.liomix.mikomi.core.media.di

import android.content.Context
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.PlaybackMediaCache
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 播放器的 DI：全应用只持有一个 [PlaybackController]（前台单实例），
 * 生命周期跟着进程走，切页不重建播放器。
 *
 * ExoPlayer 必须在主线程创建；单例在首次注入时构造，也就是播放页 ViewModel 创建的那一刻（主线程）。
 * 不要把它挪到后台作用域里取。
 */
@Module
@InstallIn(SingletonComponent::class)
object PlayerModule {

    @Provides
    @Singleton
    fun providePlaybackController(
        @ApplicationContext context: Context,
        mediaCache: PlaybackMediaCache,
    ): PlaybackController = PlaybackController(context, mediaCache)
}
