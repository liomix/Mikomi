package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Comment

/** 详情页动漫评论分页的固定规格 */
object DetailCommentDefaults {
    /** 单页条数：评论区首屏一屏多一点，滚到底再取下一页 */
    const val PageSize = 20
}

/** 一页番剧评论 */
data class CommentPage(
    val comments: List<Comment>,
    /** 下一页请求用的偏移量；按服务端原始条数推进 */
    val nextOffset: Int,
    val endReached: Boolean,
)

/**
 * 详情页动漫评论接口：提供「评论」标签按页拉取番剧评论的能力。
 *
 * 评论是持续变化的动态数据，不进 Room 离线库：按页直接返回远端结果，
 * 页面自己累积、保留已加载页并处理滚动追加；失败由评论区就地重试。
 */
interface DetailCommentRepository {

    /**
     * 拉一页番剧评论；[animeId] 是领域 id（Bangumi 数字 id 字符串），
     * [offset] 从 0 开始按 [CommentPage.nextOffset] 推进。
     */
    suspend fun getComments(
        animeId: String,
        offset: Int = 0,
        limit: Int = DetailCommentDefaults.PageSize,
    ): DataResult<CommentPage>
}
