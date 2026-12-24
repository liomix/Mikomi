package com.liomix.mikomi.core.model

/**
 * 评论展示模型：主创吐槽、番剧短评等评论区共用这一份结构。
 *
 * 没有评分，但有 [replies]：Bangumi 的吐槽是楼中楼结构，回复的回复也存在，所以递归引用自己。
 * 注释、时间格式这些展示差异交给评论区组件，模型只带展示必需的最小字段。
 *
 * @param createdAtSeconds 发表时间，Unix 秒（Bangumi 接口原样返回的单位）
 */
data class Comment(
    val id: String,
    val authorName: String,
    val authorAvatarUrl: String? = null,
    val content: String,
    val createdAtSeconds: Long = 0L,
    val replies: List<Comment> = emptyList(),
)
