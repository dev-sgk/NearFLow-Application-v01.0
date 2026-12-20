package com.nascraft.neerflow.ui.state

/**
 * Shared screen state contract enforcing loading, empty, error, and offline states
 * across every screen from Phase 2 onward (PRD 12.2).
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Content<T>(val data: T) : UiState<T>
    data class Empty(val message: String? = null) : UiState<Nothing>
    data class Error(val message: String? = null) : UiState<Nothing>
    data class Offline<T>(val cachedData: T? = null) : UiState<T>
}
