package com.liomix.mikomi.core.data.source.danmaku

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import com.liomix.mikomi.core.model.Danmaku
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 弹幕源注册表：按优先级排列所有注入的源，负责「挑源匹配」与「按匹配结果找源取弹幕」。
 *
 * - 匹配：跳过不可用源，按优先级从高到低依次尝试，首个命中的源即返回；
 *   全部源都明确未命中返回 `Success(null)`，所有源都失败时返回最后一次失败；
 * - 取弹幕：按 [DanmakuMatch.sourceId] 路由回对应源，找不到源视为 NotFound。
 */
@Singleton
class DanmakuSourceRegistry @Inject constructor(
    sources: Set<@JvmSuppressWildcards DanmakuSource>,
) {

    private val orderedSources: List<DanmakuSource> = sources.sortedBy { it.priority }

    suspend fun match(query: DanmakuQuery): DataResult<DanmakuMatch?> {
        var failure: AppError? = null
        for (source in orderedSources) {
            if (!source.isAvailable) continue
            when (val result = source.match(query)) {
                is DataResult.Success -> result.value?.let { return DataResult.Success(it) }
                is DataResult.Failure -> failure = result.error
            }
        }
        return failure?.let { DataResult.Failure(it) } ?: DataResult.Success(null)
    }

    suspend fun fetch(match: DanmakuMatch): DataResult<List<Danmaku>> {
        val source = orderedSources.firstOrNull { it.id == match.sourceId }
            ?: return DataResult.Failure(
                AppError(ErrorKind.NotFound, "未找到弹幕源：${match.sourceId}"),
            )
        return source.fetch(match)
    }
}
