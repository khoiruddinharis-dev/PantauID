package com.pantau.cctv.core

/**
 * Structured domain error model so failures are never swallowed silently.
 */
sealed interface AppError {
    val message: String
    val cause: Throwable?

    data class Network(
        override val message: String,
        val httpCode: Int? = null,
        override val cause: Throwable? = null
    ) : AppError

    data class Parse(
        override val message: String,
        override val cause: Throwable? = null
    ) : AppError

    data class Validation(
        override val message: String,
        override val cause: Throwable? = null
    ) : AppError

    data class Database(
        override val message: String,
        override val cause: Throwable? = null
    ) : AppError
}

/**
 * Explicit outcome wrapper for repository and network calls.
 */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}
