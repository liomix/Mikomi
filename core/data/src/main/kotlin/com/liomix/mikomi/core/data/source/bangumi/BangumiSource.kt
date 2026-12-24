package com.liomix.mikomi.core.data.source.bangumi

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.network.bangumi.client.BangumiApi
import com.liomix.mikomi.core.network.bangumi.client.BangumiTrendApi
import com.liomix.mikomi.core.network.safeApiCall
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 首页动漫区的一页数据。
 *
 * @param items 本页映射后的领域条目（未去重，展示顺序沿用趋势榜返回顺序）
 * @param nextOffset 下一页请求用的偏移量；按本页原始返回条数推进，重复项不影响游标
 * @param endReached 本页不足一页（或已达接口 total），没有下一页
 */
data class HomeAnimePage(
    val items: List<Anime>,
    val nextOffset: Int,
    val endReached: Boolean,
)

/**
 * 条目主创的两段请求结果：角色来自 v0、制作人员来自 Next，两边各自成败。
 *
 * 不合成一个结果：制作人员接口（Next 域名）挂了不该让已经拿到的角色一起丢掉。
 */
data class FetchedCredits(
    val characters: DataResult<List<AnimeCredit>>,
    val staff: DataResult<List<AnimeCredit>>,
)

/**
 * Bangumi 数据源的统一出口：对外一律吐 `core:model` 的领域模型，不泄漏 DTO 与 Retrofit 类型。
 *
 * 错误在本层被 [safeApiCall] 翻成 [DataResult]；仓库只做策略（缓存、去重、合并、兜底），
 * 不碰网络调用与字段映射。
 */
class BangumiSource @Inject constructor(
    private val trendApi: BangumiTrendApi,
    private val api: BangumiApi,
) {

    /**
     * 首页动漫区：Next 趋势榜 `GET p1/trending/subjects`。
     *
     * `type = 2` 是动画；**顺序完全信任服务端**（趋势榜已按热度排好），这里不排序、不猜质量；
     * 每页最多取 [HOME_ANIME_PAGE_SIZE] 条，翻页由调用方用 [HomeAnimePage.nextOffset] 推进。
     */
    suspend fun getHomeAnime(
        offset: Int = 0,
        limit: Int = HOME_ANIME_PAGE_SIZE,
    ): DataResult<HomeAnimePage> =
        safeApiCall {
            trendApi.getTrendingSubjects(
                type = SUBJECT_TYPE_ANIME,
                limit = limit,
                offset = offset,
            )
        }.map { response ->
            val items = response.data.map { it.subject.toAnime() }
            val nextOffset = offset + response.data.size
            HomeAnimePage(
                items = items,
                nextOffset = nextOffset,
                endReached = response.data.size < limit ||
                    (response.total > 0 && nextOffset >= response.total),
            )
        }

    /**
     * 详情摘要：Bangumi v0 `GET /v0/subjects/{subject_id}`。
     *
     * 只取页面头部要展示的字段（由 [toAnime] 统一投影），条目不存在等错误由 [safeApiCall] 翻成 Failure。
     */
    suspend fun getAnimeSummary(subjectId: Int): DataResult<Anime> =
        safeApiCall { api.getSubject(subjectId) }
            .map { it.toAnime() }

    /**
     * 条目主创：角色（v0）与制作人员（Next）并行取，各自成功各自落库，
     * 一面失败不影响另一面照常返回。
     */
    suspend fun getAnimeCredits(subjectId: Int): FetchedCredits = coroutineScope {
        val characters = async {
            safeApiCall { api.getSubjectCharacters(subjectId) }
                .map { list -> list.map { it.toCredit() } }
        }
        val staff = async {
            safeApiCall { trendApi.getSubjectStaff(subjectId) }
                .map { response -> response.data.map { it.toCredit() } }
        }
        FetchedCredits(
            characters = characters.await(),
            staff = staff.await(),
        )
    }

    private companion object {
        const val SUBJECT_TYPE_ANIME = 2

        /**
         * Next 趋势榜单页条数。
         *
         * 接口上限 50，这里取 48：同时被 2 / 3 / 4 / 6 整除 —— 手机竖屏 3 列、平板 4 列下，
         * 每追加一页都正好补满整行，页尾的加载项不会紧接一排只剩一两张卡的空位。
         */
        const val HOME_ANIME_PAGE_SIZE = 48
    }
}
