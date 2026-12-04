package com.aftertrace.app.core.common

/** Small, explicit UI state envelope used by every ViewModel. */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Ready<T>(val data: T) : UiState<T>
    data class Empty(val title: String, val body: String) : UiState<Nothing>
    data class Error(val message: String, val retryable: Boolean = true) : UiState<Nothing>
}

/** One-shot messages (snackbars, share confirmations). */
sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class OpenMemory(val memoryId: String) : UiEvent
    data object Captured : UiEvent
}

/** User-facing failure types, mapped from exceptions in the data layer. */
sealed class AppFailure(val userMessage: String) : Exception(userMessage) {
    class Network : AppFailure("You are offline. This will sync when you reconnect.")
    class Unauthorised : AppFailure("Please sign in again.")
    class Duplicate(val existingId: String) : AppFailure("This memory is already saved.")
    class InvalidInput(reason: String) : AppFailure(reason)
    class Server(val status: Int) : AppFailure("The server returned an error ($status).")
    class Unknown : AppFailure("Something went wrong. Please try again.")
}
