package com.nordix.chekly.challenge

import androidx.compose.runtime.Immutable

@Immutable
sealed interface ChallengeUiState {
    val userMessage: String?
        get() = null

    data object Empty : ChallengeUiState

    @Immutable
    data class Content(
        val challenge: Challenge,
        val accepted: Boolean = false,
        override val userMessage: String? = null
    ) : ChallengeUiState

    @Immutable
    data class Error(override val userMessage: String? = null) : ChallengeUiState
}
