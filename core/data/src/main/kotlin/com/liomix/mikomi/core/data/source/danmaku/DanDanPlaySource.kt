package com.liomix.mikomi.core.data.source.danmaku

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.model.Danmaku
import com.liomix.mikomi.core.network.BuildConfig
import com.liomix.mikomi.core.network.danmaku.client.DanDanPlayApi
import com.liomix.mikomi.core.network.danmaku.dto.MatchRequestDto
import com.liomix.mikomi.core.network.safeApiCall
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 弹弹play 弹幕源适配：把「标题 + 集号」拼成文件名走弹幕匹配，再用匹配到的剧集 id 取弹幕。
 *
 * 只用公开接口的标题匹配，不计算文件 hash（播放流不在本地成文件）；
 * 匹配结果按服务端可能性从高到低排序，取第一条作为这一集的弹幕。
 * 网络与解析错误由 [safeApiCall] 翻成 [DataResult]，DTO → 领域模型映射归 [toDanmaku]。
 */
@Singleton
class DanDanPlaySource @Inject constructor(
    private val api: DanDanPlayApi,
) : DanmakuSource {

    override val id: String = SOURCE_ID

    override val priority: Int = 0

    /** 开放平台强制应用认证：没配凭证时直接跳过，省得白发一次注定 403 的请求 */
    override val isAvailable: Boolean =
        BuildConfig.DANDANPLAY_APP_ID.isNotBlank() && BuildConfig.DANDANPLAY_APP_SECRET.isNotBlank()

    override suspend fun match(query: DanmakuQuery): DataResult<DanmakuMatch?> =
        safeApiCall {
            api.match(MatchRequestDto(fileName = query.toSearchFileName()))
        }.map { response ->
            response.matches.firstOrNull()?.let { match ->
                DanmakuMatch(sourceId = SOURCE_ID, entryId = match.episodeId.toString())
            }
        }

    override suspend fun fetch(match: DanmakuMatch): DataResult<List<Danmaku>> {
        val episodeId = match.entryId.toLongOrNull()
            ?: return DataResult.Failure(
                AppError(ErrorKind.NotFound, "无效的弹幕条目：${match.entryId}"),
            )
        return safeApiCall { api.getComments(episodeId) }
            .map { response -> response.comments.mapNotNull { it.toDanmaku() } }
    }

    private companion object {
        const val SOURCE_ID = "dandanplay"
    }
}

/** 匹配查询拼成文件名：弹弹play 的文件名匹配认「标题 + 第 n 集」这种写法 */
private fun DanmakuQuery.toSearchFileName(): String = "$animeTitle 第${episodeNumber}集"
