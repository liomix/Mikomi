package com.liomix.mikomi.core.network.danmaku.client

import com.liomix.mikomi.core.network.danmaku.dto.CommentResponseDto
import com.liomix.mikomi.core.network.danmaku.dto.MatchRequestDto
import com.liomix.mikomi.core.network.danmaku.dto.MatchResponseDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 弹弹play 开放弹幕网络 API 的 Retrofit 接口（`https://api.dandanplay.net/`）。
 *
 * 只做传输：鉴权头（`X-AppId` / `X-Timestamp` / `X-Signature`）由
 * `DanmakuNetworkModule` 的拦截器统一补，方法返回值就是 DTO，不做错误翻译与领域映射。
 */
interface DanDanPlayApi {

    /** 视频文件匹配弹幕库 `POST /api/v2/match`：hash 精确匹配优先，未命中回退文件名模糊搜索 */
    @POST("api/v2/match")
    suspend fun match(@Body request: MatchRequestDto): MatchResponseDto

    /**
     * 获取某弹幕库的弹幕 `GET /api/v2/comment/{episodeId}`。
     *
     * @param episodeId 弹幕库编号（来自匹配结果的 `episodeId`）
     * @param withRelated 是否一并取关联的第三方弹幕源
     * @param chConvert 简繁转换：0 不转换 / 1 转简体 / 2 转繁体
     */
    @GET("api/v2/comment/{episodeId}")
    suspend fun getComments(
        @Path("episodeId") episodeId: Long,
        @Query("withRelated") withRelated: Boolean = true,
        @Query("chConvert") chConvert: Int = 0,
    ): CommentResponseDto
}
