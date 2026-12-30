package com.liomix.mikomi.core.data.source.video.api

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoStreamPlan

/**
 * 一个 API / 聚合服务的内置适配器（编译期内置，一个服务一份实现）。
 *
 * 失败统一抛 VideoSourceException（或由上层网关映射）；DTO 只在 network 层，实现里用 Mapper 转领域模型。
 * 返回 [VideoStreamPlan.Web] 表示该服务只给页面地址，由上层直接进显式网页播放，不走嗅探。
 */
interface ApiSource {

    /** 与已安装源 id 一致：注册表按它路由（不用 engineId 或显示名） */
    val sourceId: String

    /** 展示名：播种内置源时落进已安装列表 */
    val name: String

    /** 服务接口根地址：展示与健康检查用 */
    val baseUrl: String

    suspend fun search(keyword: String): List<VideoSearchHit>

    suspend fun episodes(detailUrl: String): List<VideoLine>

    suspend fun resolve(request: StreamRequest): VideoStreamPlan
}
