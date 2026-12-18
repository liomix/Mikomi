package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime

/**
 * 首页动漫区的数据接口：页面只依赖这个抽象，不知道背后是 Bangumi、缓存还是别家。
 *
 * 返回 `DataResult` 而不是 Flow：首页动漫区只有「取一页列表」一个动作，
 * 刷新/加载态由 ViewModel 的 `isRefreshing` 表达；等接入本地库缓存时再在这里加订阅式读取。
 */
interface HomeAniSectionRepository {

    /** 获取首页动漫区的动画列表 */
    suspend fun getHomeAnime(): DataResult<List<Anime>>
}
