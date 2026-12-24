package com.liomix.mikomi.core.network.bangumi.client

import com.liomix.mikomi.core.network.bangumi.dto.SubjectStaffListDto
import com.liomix.mikomi.core.network.bangumi.dto.TrendingSubjectsDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Bangumi Next API（`https://next.bgm.tv/`）的趋势榜接口。
 *
 * 与 v0 `api.bgm.tv` 分开一个 Retrofit：域名、字段命名（`nameCN` / `metaTags`）与响应结构
 * （条目外包一层 `subject + count`）都不同；只有在内容区公开的「趋势 / 热门」这一类读接口放这里。
 *
 * 趋势榜返回顺序就是服务端算好的热度顺序，调用方直接信任它，不再本地重排。
 */
interface BangumiTrendApi {

    /**
     * 趋势榜 `GET p1/trending/subjects`。
     *
     * @param type 条目类型（必填）：2 = 动画
     * @param limit 每页条数
     * @param offset 偏移量，默认 0
     */
    @GET("p1/trending/subjects")
    suspend fun getTrendingSubjects(
        @Query("type") type: Int,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int = 0,
    ): TrendingSubjectsDto

    /**
     * 条目的制作人员 `GET p1/subjects/{subject_id}/staffs/persons`。
     *
     * 与角色（v0）分开两个接口：这个来自 Next 域名，响应外包一层 `data`。
     */
    @GET("p1/subjects/{subjectId}/staffs/persons")
    suspend fun getSubjectStaff(@Path("subjectId") subjectId: Int): SubjectStaffListDto
}
