package com.liomix.mikomi.core.network

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import java.io.IOException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

/**
 * 把网络异常翻译成领域错误。
 * 只会在这里出现对 Retrofit / OkHttp 的异常依赖，上层拿到的永远是 DataResult。
 */
suspend fun <T> safeApiCall(block: suspend () -> T): DataResult<T> = try {
    DataResult.Success(block())
} catch (e: HttpException) {
    DataResult.Failure(
        AppError(
            kind = when (e.code()) {
                401, 403 -> ErrorKind.Unauthorized
                404 -> ErrorKind.NotFound
                else -> ErrorKind.Unknown
            },
            message = "HTTP ${e.code()}",
            cause = e,
        ),
    )
} catch (e: IOException) {
    DataResult.Failure(AppError(ErrorKind.Network, "网络不可用", e))
} catch (e: SerializationException) {
    DataResult.Failure(AppError(ErrorKind.Unknown, "响应解析失败", e))
}
