package com.moneytask.app.core.common

/** Typed operation outcome for domain use cases and repositories. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Error(val message: String, val cause: Throwable? = null) : AppResult<Nothing>
}
