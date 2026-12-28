package com.liomix.mikomi.core.network.bangumi.client

import com.liomix.mikomi.core.network.bangumi.dto.CalendarDto
import com.liomix.mikomi.core.network.bangumi.dto.EpisodeDto
import com.liomix.mikomi.core.network.bangumi.dto.LegacySearchDto
import com.liomix.mikomi.core.network.bangumi.dto.PagedEpisodeDto
import com.liomix.mikomi.core.network.bangumi.dto.PagedSubjectDto
import com.liomix.mikomi.core.network.bangumi.dto.SubjectCharacterDto
import com.liomix.mikomi.core.network.bangumi.dto.SubjectDto
import com.liomix.mikomi.core.network.bangumi.dto.SubjectSearchDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Bangumi 公开 API v0 的 Retrofit 接口（`https://api.bgm.tv/`）。
 *
 * 只做传输：方法都是 `suspend`，返回值就是 DTO；错误与 DTO→Domain 映射都不在这一层。
 * 所有方法由 `BangumiNetworkModule` 装配的 `BangumiApi` 提供，页面与仓库不直接 new Retrofit。
 */
interface BangumiApi {

    /** 获取条目详情 `GET /v0/subjects/{subject_id}` */
    @GET("v0/subjects/{subjectId}")
    suspend fun getSubject(@Path("subjectId") subjectId: Int): SubjectDto

    /**
     * 浏览条目 `GET /v0/subjects`。
     *
     * @param type 条目类型（必填）：2 = 动画
     * @param sort 排序：`date` / `rank`
     * @param year 放送/发售年份
     * @param month 放送/发售月份（1~12）
     * @param limit 每页条数，默认 30，最大 50
     * @param offset 偏移量，默认 0
     */
    @GET("v0/subjects")
    suspend fun getSubjects(
        @Query("type") type: Int,
        @Query("sort") sort: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
    ): PagedSubjectDto

    /** 搜索条目 `POST /v0/search/subjects`（实验性接口） */
    @POST("v0/search/subjects")
    suspend fun searchSubjects(
        @Body body: SubjectSearchDto,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
    ): PagedSubjectDto

    /**
     * 旧版搜索 `GET /search/subject/{keyword}`：按标题包含关系召回全部候选。
     *
     * v0 搜索只做整词匹配，搜半截词（如「锯人」）召回不全；输入建议改用这个接口拿候选。
     *
     * @param keyword 搜索词（路径段，Retrofit 负责编码）
     * @param type 条目类型：2 = 动画
     * @param responseGroup 返回字段档位：`small` 即可
     * @param maxResults 最多返回条数
     * @param start 偏移量，默认 0
     */
    @GET("search/subject/{keyword}")
    suspend fun searchSubjectsLegacy(
        @Path("keyword") keyword: String,
        @Query("type") type: Int,
        @Query("responseGroup") responseGroup: String,
        @Query("max_results") maxResults: Int,
        @Query("start") start: Int = 0,
    ): LegacySearchDto

    /**
     * 获取条目下的章节 `GET /v0/episodes`。
     *
     * @param subjectId 条目 ID（必填）
     * @param type 章节类型：0 本篇 / 1 特别篇 / 2 OP / 3 ED / 4 预告 / 5 MAD / 6 其他
     * @param limit 每页条数，1~200，默认 100
     * @param offset 偏移量，默认 0
     */
    @GET("v0/episodes")
    suspend fun getEpisodes(
        @Query("subject_id") subjectId: Int,
        @Query("type") type: Int? = null,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
    ): PagedEpisodeDto

    /** 获取条目角色与配音 `GET /v0/subjects/{subject_id}/characters` */
    @GET("v0/subjects/{subjectId}/characters")
    suspend fun getSubjectCharacters(@Path("subjectId") subjectId: Int): List<SubjectCharacterDto>

    /** 获取单个章节详情 `GET /v0/episodes/{episode_id}` */
    @GET("v0/episodes/{episodeId}")
    suspend fun getEpisode(@Path("episodeId") episodeId: Int): EpisodeDto

    /** 每日放送 `GET /calendar`：按星期几分组的当季动画 */
    @GET("calendar")
    suspend fun getCalendar(): List<CalendarDto>
}
