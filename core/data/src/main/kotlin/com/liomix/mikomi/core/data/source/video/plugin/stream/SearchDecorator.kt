package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument

/**
 * 搜索地址装饰：抓搜索页之前，由声明了本接口的站点 resolver 给搜索地址补上站点要求的会话参数
 * （如 keke 首页表单里的隐藏令牌 `t`）。不实现则引擎直接使用规则生成的搜索地址。
 */
interface SearchDecorator {
    suspend fun decorate(rule: VideoRuleDocument, searchUrl: String): String
}
