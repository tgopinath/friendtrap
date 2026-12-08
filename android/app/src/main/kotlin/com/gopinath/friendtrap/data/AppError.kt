package com.gopinath.friendtrap.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctionsException

/** Errors the UI knows how to explain. */
sealed class AppError(override val message: String) : Exception(message) {
    class Offline : AppError("You're offline. Check your connection and try again.")
    class NotFound(msg: String = "We couldn't find that.") : AppError(msg)
    class Denied(msg: String = "You don't have access to this.") : AppError(msg)
    class AlreadyExists(msg: String = "That already exists.") : AppError(msg)
    class Limit(msg: String = "Slow down a little and try again soon.") : AppError(msg)
    class Precondition(msg: String) : AppError(msg)
    class Invalid(msg: String) : AppError(msg)
    class SignInRequired : AppError("Sign in to continue.")
    class Unknown(msg: String = "Something went wrong. Please try again.") : AppError(msg)
}

fun Throwable.toAppError(): AppError = when (this) {
    is AppError -> this
    is FirebaseNetworkException -> AppError.Offline()
    is FirebaseFunctionsException -> {
        val msg = message?.takeIf { it.isNotBlank() && it != code.name }
        when (code) {
            FirebaseFunctionsException.Code.UNAVAILABLE, FirebaseFunctionsException.Code.DEADLINE_EXCEEDED -> AppError.Offline()
            FirebaseFunctionsException.Code.NOT_FOUND -> AppError.NotFound(msg ?: "We couldn't find that quiz.")
            FirebaseFunctionsException.Code.PERMISSION_DENIED -> AppError.Denied(msg ?: "You don't have access to this.")
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> AppError.SignInRequired()
            FirebaseFunctionsException.Code.ALREADY_EXISTS -> AppError.AlreadyExists(msg ?: "Already done.")
            FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED -> AppError.Limit(msg ?: "Slow down a little and try again soon.")
            FirebaseFunctionsException.Code.FAILED_PRECONDITION -> AppError.Precondition(msg ?: "That isn't possible right now.")
            FirebaseFunctionsException.Code.INVALID_ARGUMENT -> AppError.Invalid(msg ?: "Please check what you entered.")
            else -> AppError.Unknown(msg ?: "Something went wrong. Please try again.")
        }
    }
    is FirebaseFirestoreException -> when (code) {
        FirebaseFirestoreException.Code.UNAVAILABLE -> AppError.Offline()
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> AppError.Denied()
        FirebaseFirestoreException.Code.NOT_FOUND -> AppError.NotFound()
        else -> AppError.Unknown()
    }
    is FirebaseAuthException -> AppError.Invalid(message ?: "Sign-in failed.")
    is java.io.IOException -> AppError.Offline()
    else -> AppError.Unknown(message ?: "Something went wrong. Please try again.")
}

suspend fun <T> appCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (c: kotlinx.coroutines.CancellationException) {
    throw c
} catch (t: Throwable) {
    Result.failure(t.toAppError())
}
