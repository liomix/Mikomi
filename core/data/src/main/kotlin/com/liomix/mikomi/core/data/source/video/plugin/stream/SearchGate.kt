package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument

/**
 * 站点人机验证门（反爬挑战页）：搜索页抓到挑战页、或引擎 / [PageSession] 抓页收到 403 时，
 * 交给声明了本接口的站点 resolver 解锁一次再重抓。
 *
 * 解锁与后续请求共用同一个 [PageClient] 的会话 Cookie，解锁成功后通行证自然带上；
 * 不实现本接口的站点按原样抓页，不做任何猜测。
 */
interface SearchGate {

    /** 这份页面原文是不是站点的验证挑战页（403 挑战页可直接调 [unlock]，不必先拿到正文） */
    fun isChallenge(html: String): Boolean

    /** 完成站点验证；失败返回 false（调用方按未解锁处理，不把验证失败当异常） */
    suspend fun unlock(rule: VideoRuleDocument, pageUrl: String): Boolean
}
