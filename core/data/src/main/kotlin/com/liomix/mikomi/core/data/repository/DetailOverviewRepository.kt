package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime
import kotlinx.coroutines.flow.Flow

/**
 * 详情页动漫基础数据接口：一部番剧在详情页用到的基础字段都由这一个仓库收口。
 *
 * 覆盖三块，统一挂在同一条 Room 记录（[Anime]）上、走同一条观察流：
 * 1. **首播 / 排名 / 评分** —— 头部三项事实；
 * 2. **动漫简介 / 动漫标签** —— 概览内容；
 * 3. **收藏状态**（只读） —— 右下角收藏按钮的当前状态；写入归 [ProfileCollectRepository] 统一负责。
 *
 * 本地库是单一事实源：页面只订阅 [observeAnime]（同一条记录同时带齐三块字段）；
 * 网络结果由 [refreshAnime] 回写 Room；已有缓存时先显示旧值，刷新失败保留缓存不清空。
 */
interface DetailOverviewRepository {

    /** 订阅某部番剧的基础数据（首播/排名/评分、简介/标签、收藏）；本地还没有缓存时先发 null */
    fun observeAnime(animeId: String): Flow<Anime?>

    /**
     * 拉远程基础数据并回写本地；[animeId] 是领域 id（当前为 Bangumi 数字 id 字符串）。
     * 失败时保持原缓存不变，错误翻成 [DataResult.Failure] 交给页面决定是否提示。
     */
    suspend fun refreshAnime(animeId: String): DataResult<Unit>
}
