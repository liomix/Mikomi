package com.liomix.mikomi.core.data.source.bangumi

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.model.Comment
import com.liomix.mikomi.core.model.CreditDetail
import com.liomix.mikomi.core.model.CreditKind
import com.liomix.mikomi.core.model.EpisodeTitle
import com.liomix.mikomi.core.network.bangumi.dto.EpisodeDto
import com.liomix.mikomi.core.network.bangumi.dto.StaffAssignmentDto
import com.liomix.mikomi.core.network.bangumi.dto.SearchSort
import com.liomix.mikomi.core.network.bangumi.dto.SubjectFilterDto
import com.liomix.mikomi.core.network.bangumi.dto.SubjectSearchDto
import com.liomix.mikomi.core.network.bangumi.client.BangumiApi
import com.liomix.mikomi.core.network.bangumi.client.BangumiTrendApi
import com.liomix.mikomi.core.network.safeApiCall
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

/** 一页番剧评论：已映射的评论 + 下一页偏移 + 是否到底 */
data class AnimeCommentPage(
    val comments: List<Comment>,
    val nextOffset: Int,
    val endReached: Boolean,
)

/** 一页动漫搜索结果：已映射条目 + 命中总数 + 下一页偏移 + 是否到底 */
data class BangumiSearchPage(
    val items: List<Anime>,
    val total: Int,
    val nextOffset: Int,
    val endReached: Boolean,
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
    suspend fun getAnimeDetail(subjectId: Int): DataResult<Anime> =
        safeApiCall { api.getSubject(subjectId) }
            .map { it.toAnime() }

    /**
     * 剧集小标题：Bangumi 本篇章节 `GET /v0/episodes`（type = 0，翻完全部页）。
     *
     * 只收能对齐到整数集号的条目，按集号升序去重；单集小标题中文优先。
     */
    suspend fun getAnimeEpisodeTitles(subjectId: Int): DataResult<List<EpisodeTitle>> =
        safeApiCall { fetchAllEpisodes(subjectId) }.map { episodes ->
            episodes.mapNotNull { it.toEpisodeTitle() }
                .distinctBy { it.number }
                .sortedBy { it.number }
        }

    /**
     * 条目主创：角色（v0）与制作人员（Next）并行取，各自成功各自落库，
     * 一面失败不影响另一面照常返回。
     *
     * 制作人员接口按「任职记录」分页返回（默认 20 条），这里翻完全部页后按人 id 去重保留首次出现的职位。
     */
    suspend fun getAnimeCredits(subjectId: Int): FetchedCredits = coroutineScope {
        val characters = async {
            safeApiCall { api.getSubjectCharacters(subjectId) }
                .map { list -> list.map { it.toCredit() } }
        }
        val staff = async {
            safeApiCall { fetchAllStaff(subjectId) }
                .map { records ->
                    records.mapNotNull { it.toCredit() }.distinctBy { it.id }
                }
        }
        FetchedCredits(
            characters = characters.await(),
            staff = staff.await(),
        )
    }

    /**
     * 搜索动漫：Bangumi v0 `POST /v0/search/subjects`，固定只查动画（type = 2）并排除 R18。
     *
     * 服务端按匹配度返回，顺序完全信任服务端；[total] 是命中总数，供结果页显示「共 X 部」。
     * 分页游标按本页原始条数推进，重复条目不影响游标。
     */
    suspend fun searchAnime(
        keyword: String,
        offset: Int = 0,
        limit: Int = SEARCH_PAGE_SIZE,
    ): DataResult<BangumiSearchPage> =
        safeApiCall {
            api.searchSubjects(
                body = SubjectSearchDto(
                    keyword = keyword,
                    sort = SearchSort.Match,
                    filter = SubjectFilterDto(type = listOf(SUBJECT_TYPE_ANIME), nsfw = false),
                ),
                limit = limit,
                offset = offset,
            )
        }.map { response ->
            val items = response.data.map { it.toAnime() }
            val nextOffset = offset + response.data.size
            BangumiSearchPage(
                items = items,
                total = response.total,
                nextOffset = nextOffset,
                endReached = response.data.isEmpty() ||
                    response.data.size < limit ||
                    (response.total > 0 && nextOffset >= response.total),
            )
        }

    /**
     * 搜索建议：走旧版搜索按标题包含关系召回候选（v0 只做整词匹配，半截词召回不全），
     * 本地只留标题里真有相邻关键词片段的条目，抽展示标题（中文优先、去重保序）。
     * 只为输入时的候选而非最终结果，不推进分页游标。
     */
    suspend fun getSearchSuggestions(
        keyword: String,
        limit: Int = SEARCH_SUGGESTION_LIMIT,
    ): DataResult<List<String>> =
        safeApiCall {
            api.searchSubjectsLegacy(
                keyword = keyword,
                type = SUBJECT_TYPE_ANIME,
                responseGroup = "small",
                maxResults = SEARCH_SUGGESTION_CANDIDATES,
            )
        }.map { response ->
            response.list
                .filter { dto -> SearchMatch.contains(keyword, dto.nameCn, dto.name) }
                .mapNotNull { dto ->
                    dto.nameCn.ifBlank { dto.name }.trim().takeIf { it.isNotBlank() }
                }
                .distinct()
                .take(limit)
        }

    /** 翻完某部番剧的全部本篇章节；接口单页上限 100，按实际返回条数推进游标 */
    private suspend fun fetchAllEpisodes(subjectId: Int): List<EpisodeDto> {
        val episodes = ArrayList<EpisodeDto>()
        var offset = 0
        while (true) {
            val page = api.getEpisodes(
                subjectId = subjectId,
                type = MAIN_EPISODE_TYPE,
                limit = EPISODE_PAGE_SIZE,
                offset = offset,
            )
            episodes += page.data
            offset += page.data.size
            val reachedTotal = page.total > 0 && offset >= page.total
            if (page.data.isEmpty() || page.data.size < EPISODE_PAGE_SIZE || reachedTotal) break
        }
        return episodes
    }

    /**
     * 拉某个条目的全部制作人员任职记录：先取第一页拿到 `total`，
     * 剩下的页并行取（单页上限 [STAFF_PAGE_SIZE]），最后按自洽顺序拼回。
     */
    private suspend fun fetchAllStaff(subjectId: Int): List<StaffAssignmentDto> {
        val first = trendApi.getSubjectStaff(subjectId, STAFF_PAGE_SIZE, 0)
        val restOffsets = (STAFF_PAGE_SIZE until first.total step STAFF_PAGE_SIZE).toList()
        val rest = coroutineScope {
            restOffsets.map { offset ->
                async { trendApi.getSubjectStaff(subjectId, STAFF_PAGE_SIZE, offset) }
            }.awaitAll()
        }
        return (listOf(first) + rest).flatMap { it.data }
    }

    /**
     * 主创详情：角色走 `/p1/characters/{id}`，制作人员走 `/p1/persons/{id}`，
     * 两个接口返回同一种形状，映射成同一个 [CreditDetail]。
     */
    suspend fun getCreditDetail(creatorId: Int, kind: CreditKind): DataResult<CreditDetail> =
        safeApiCall {
            when (kind) {
                CreditKind.Character -> trendApi.getCharacterDetail(creatorId)
                CreditKind.Staff -> trendApi.getPersonDetail(creatorId)
            }
        }.map { it.toCreditDetail() }

    /** 主创吐槽：角色与人物各一个接口，返回同一种楼中楼结构 */
    suspend fun getCreditComments(
        creatorId: Int,
        kind: CreditKind,
    ): DataResult<List<Comment>> =
        safeApiCall {
            when (kind) {
                CreditKind.Character -> trendApi.getCharacterComments(creatorId)
                CreditKind.Staff -> trendApi.getPersonComments(creatorId)
            }
        }.map { list -> list.mapNotNull { it.toComment() } }

    /**
     * 番剧评论一页：Next `GET p1/subjects/{id}/comments`（分页）。
     *
     * 单页条数由调用方控制（上限 100）；`nextOffset` 按服务端原始条数推进，
     * 过滤掉的空正文评论不影响游标。
     */
    suspend fun getAnimeComments(
        subjectId: Int,
        offset: Int,
        limit: Int,
    ): DataResult<AnimeCommentPage> =
        safeApiCall { trendApi.getSubjectComments(subjectId, limit, offset) }
            .map { response ->
                val comments = response.data.mapNotNull { it.toComment() }
                val nextOffset = offset + response.data.size
                AnimeCommentPage(
                    comments = comments,
                    nextOffset = nextOffset,
                    endReached = response.data.size < limit ||
                        (response.total > 0 && nextOffset >= response.total),
                )
            }

    private companion object {
        const val SUBJECT_TYPE_ANIME = 2

        /** 制作人员接口单页上限：实测 limit 最大 100，再大返回 400 */
        const val STAFF_PAGE_SIZE = 100

        /** 章节类型：0 = 本篇（特别篇 / OP / ED 等不参与播放源集号对齐） */
        const val MAIN_EPISODE_TYPE = 0

        /** 章节接口单页条数：取默认档 100，翻页按实际返回条数推进 */
        const val EPISODE_PAGE_SIZE = 100

        /**
         * Next 趋势榜单页条数。
         *
         * 接口上限 50，这里取 48：同时被 2 / 3 / 4 / 6 整除 —— 手机竖屏 3 列、平板 4 列下，
         * 每追加一页都正好补满整行，页尾的加载项不会紧接一排只剩一两张卡的空位。
         */
        const val HOME_ANIME_PAGE_SIZE = 48

        /** 搜索结果单页条数：手机 3 列正好 10 行，末尾不会只剩一两张卡 */
        const val SEARCH_PAGE_SIZE = 30

        /** 搜索建议条数：一屏候选不盖过结果，够填满输入时的提示列表 */
        const val SEARCH_SUGGESTION_LIMIT = 8

        /** 建议召回候选条数：旧版搜索一次拉够，再按相邻子串过滤后取前若干条 */
        const val SEARCH_SUGGESTION_CANDIDATES = 30
    }
}
