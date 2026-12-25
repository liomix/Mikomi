package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.model.video.VideoStreamPlan

/** 通用出流引擎标识：规则未声明 engine 或显式写 generic 时使用 */
const val GENERIC_ENGINE_ID = "generic"

/**
 * 一个站点（引擎）自己的出流链。
 *
 * 每个引擎把该站的步骤直着写在自己的 resolve 里：拿到 Native(stream) 或 Web(reason, steps)，
 * 出错抛 VideoSourceException；共有工具（PageSession、HtmlCandidates、PlayerConfig、StreamValidator）
 * 只是可用可不用。新增站点 = 新增一个实现并在 StreamResolverModule 注册。
 */
interface StreamResolver {

    /** 规则 JSON 里 `engine` 字段的值；决定这个 resolver 服务哪些源 */
    val engineId: String

    suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan
}
