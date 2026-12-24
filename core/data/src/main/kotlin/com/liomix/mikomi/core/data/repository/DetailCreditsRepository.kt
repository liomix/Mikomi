package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.AnimeCredits
import com.liomix.mikomi.core.model.Comment
import com.liomix.mikomi.core.model.CreditDetail
import com.liomix.mikomi.core.model.CreditKind
import kotlinx.coroutines.flow.Flow

/**
 * 详情页「角色 & 主创」的数据接口。
 *
 * 与摘要一样本地库是单一事实源：页面只订阅 [observeCredits]，网络结果由 [refreshCredits]
 * 回写 Room；已有缓存时先显示旧值，刷新失败保留旧值不清空。
 */
interface DetailCreditsRepository {

    /** 订阅某部番剧的角色与主创；本地还没有缓存时两段都是空列表 */
    fun observeCredits(animeId: String): Flow<AnimeCredits>

    /**
     * 拉远程角色与制作人员并回写本地；[animeId] 是领域 id（Bangumi 数字 id 字符串）。
     *
     * 两个来源各自成败：任意一边成功就回写那一边并返回成功，另一边保留原缓存；
     * 只有两边都失败才返回 [DataResult.Failure]，交给页面决定是否提示重试。
     */
    suspend fun refreshCredits(animeId: String): DataResult<Unit>

    /**
     * 主创详情弹层用：按类别取某个角色 / 制作人员的资料。
     *
     * 点开弹层时取的一次性资料，不参与页面首屏与离线阅读，因此不走 Room 缓存，
     * 直接返回远端结果；失败由弹层就地重试。
     */
    suspend fun getCreditDetail(creditId: String, kind: CreditKind): DataResult<CreditDetail>

    /** 主创详情弹层用：取某个角色 / 制作人员的吐槽（含楼中楼），失败由弹层就地重试 */
    suspend fun getCreditComments(creditId: String, kind: CreditKind): DataResult<List<Comment>>
}
