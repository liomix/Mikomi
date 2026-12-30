package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.model.video.VideoSearchHit

/**
 * 搜索走站点 JSON 接口的插件源：搜索页被图片验证码挡住、但站点自带的 suggest 接口免验证时，
 * 由声明了本接口的站点 resolver 直接返回搜索结果，引擎不再抓搜索页、也不跑 XPath。
 *
 * 详情页与选集仍按规则里的 XPath 走，出流仍由同一个 resolver 负责。
 */
interface SearchApi {
    suspend fun search(rule: VideoRuleDocument, keyword: String): List<VideoSearchHit>
}
