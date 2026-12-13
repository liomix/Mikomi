package com.liomix.mikomi.core.media

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.liomix.mikomi.core.model.Episode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 全局唯一的播放器持有者。
 *
 * 让 ExoPlayer 活过单个 Composable 的生命周期，切集、旋屏、退到后台都不必重建解码器。
 */
@Singleton
class PlaybackController @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    private var engine: ExoPlayer? = null

    val player: ExoPlayer
        get() = engine ?: ExoPlayer.Builder(context).build().also { engine = it }

    fun prepare(episode: Episode, startPositionMs: Long = 0L) {
        player.apply {
            setMediaItem(MediaItem.fromUri(episode.streamUrl), startPositionMs)
            prepare()
            playWhenReady = true
        }
    }

    fun release() {
        engine?.release()
        engine = null
    }
}
