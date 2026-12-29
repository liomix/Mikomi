package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument

/**
 * 搜索页前置验证（反爬挑战页）：引擎抓到挑战页时，交给声明了本接口的站点 resolver 解锁一次再重抓。
 *
 * 解锁与搜索共用同一个 [PageClient] 的会话 Cookie，解锁成功后后续抓页自然带上通行证；
 * 不实现本接口的站点按原样抓页，不做任何猜测。
 */
interface SearchGate {

    /** 这份页面原文是不是站点的验证挑战页 */
    fun isChallenge(html: String): Boolean

    /** 完成站点验证；失败返回 false（引擎按未解锁处理，不把验证失败当异常） */
    suspend fun unlock(rule: VideoRuleDocument, pageUrl: String): Boolean
}
