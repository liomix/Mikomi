package com.liomix.mikomi.core.common

/**
 * 数据层统一的返回信封：要么拿到数据，要么拿到一个可展示的错误。
 * 刻意不用 Kotlin 的 Result，因为它会把异常信息包成不可控的 Throwable。
 */
sealed interface DataResult<out T> {
    data class Success<T>(val value: T) : DataResult<T>

    data class Failure(val error: AppError) : DataResult<Nothing>
}

data class AppError(
    val kind: ErrorKind,
    val message: String? = null,
    val cause: Throwable? = null,
)

enum class ErrorKind {
    Network,
    NotFound,
    Unauthorized,
    Unknown,
}

inline fun <T, R> DataResult<T>.map(transform: (T) -> R): DataResult<R> = when (this) {
    is DataResult.Success -> DataResult.Success(transform(value))
    is DataResult.Failure -> this
}

inline fun <T> DataResult<T>.onSuccess(action: (T) -> Unit): DataResult<T> {
    if (this is DataResult.Success) action(value)
    return this
}

inline fun <T> DataResult<T>.onFailure(action: (AppError) -> Unit): DataResult<T> {
    if (this is DataResult.Failure) action(error)
    return this
}

fun <T> DataResult<T>.getOrNull(): T? = (this as? DataResult.Success)?.value
