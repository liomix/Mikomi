package com.liomix.mikomi.core.data.source.danmaku

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Danmaku

/**
 * 弹幕匹配查询：番剧标题 + 集号（从 1 起）。
 *
 * 不依赖播放器的视频地址：弹幕库按番剧标题与集号匹配，换视频源 / 换线路不影响已匹配的弹幕。
 */
data class DanmakuQuery(
    val animeTitle: String,
    val episodeNumber: Int,
)

/**
 * 匹配结果：在某个弹幕源里定位到的一集弹幕。
 *
 * @param sourceId 源标识（与 [DanmakuSource.id] 一致，同时写入缓存行的 source 字段）
 * @param entryId 源内条目 id：只对该源有意义，对上层不透明
 */
data class DanmakuMatch(
    val sourceId: String,
    val entryId: String,
)

/**
 * 弹幕源插件接口：一个源只需回答两件事——有没有这一集的弹幕（[match]）、把它取回来（[fetch]）。
 *
 * 实现内部自己处理网络、解析与错误翻译（统一吐 [DataResult]），
 * 仓库与页面只认 `core:model` 的 [Danmaku]，不接触任何源私有类型。
 */
interface DanmakuSource {

    /** 源标识：稳定不变，写入缓存行用于追溯正文来源 */
    val id: String

    /** 优先级：数值越小越先尝试 */
    val priority: Int

    /** 当前是否可用（缺配置或被停用时为 false，注册表直接跳过） */
    val isAvailable: Boolean

    /**
     * 按番剧标题与集号匹配弹幕条目：
     * 匹配到返回 `Success(match)`，该源确实没有对应条目返回 `Success(null)`（不是错误），
     * 网络 / 解析失败返回 `Failure`。
     */
    suspend fun match(query: DanmakuQuery): DataResult<DanmakuMatch?>

    /** 取匹配条目的全部弹幕；失败返回 `Failure` */
    suspend fun fetch(match: DanmakuMatch): DataResult<List<Danmaku>>
}
