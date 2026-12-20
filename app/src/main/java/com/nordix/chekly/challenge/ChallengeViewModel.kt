package com.nordix.chekly.challenge

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY_URI = "deeplink_uri"
private const val KEY_ACCEPTED = "deeplink_accepted"

class ChallengeViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(restoreState())
    val uiState: StateFlow<ChallengeUiState> = _uiState.asStateFlow()

    fun handleIncomingUri(uri: Uri?) {
        val savedUri = savedStateHandle.get<String>(KEY_URI)
        val incomingUriString = uri?.toString()

        if (savedUri == incomingUriString) {
            return
        }

        savedStateHandle[KEY_URI] = incomingUriString
        savedStateHandle[KEY_ACCEPTED] = false
        _uiState.value = stateForUri(uri)
    }

    fun onAction(action: ChallengeAction) {
        when (action) {
            ChallengeAction.AcceptClicked -> {
                val content = _uiState.value as? ChallengeUiState.Content ?: return
                savedStateHandle[KEY_ACCEPTED] = true
                _uiState.value = content.copy(
                    accepted = true,
                    userMessage = "Челлендж «${content.challenge.category}» принят!"
                )
            }
            ChallengeAction.Retry -> {
                if (_uiState.value is ChallengeUiState.Error) {
                    _uiState.value = restoreState(
                        userMessage = "Повторная проверка ссылки выполнена"
                    )
                }
            }
            ChallengeAction.MessageShown -> {
                _uiState.value = when (val current = _uiState.value) {
                    is ChallengeUiState.Content -> current.copy(userMessage = null)
                    is ChallengeUiState.Error -> current.copy(userMessage = null)
                    ChallengeUiState.Empty -> current
                }
            }
        }
    }

    private fun restoreState(userMessage: String? = null): ChallengeUiState =
        stateForUri(
            uri = savedStateHandle.get<String>(KEY_URI)?.let(Uri::parse),
            accepted = savedStateHandle.get<Boolean>(KEY_ACCEPTED) ?: false,
            userMessage = userMessage
        )

    private fun stateForUri(
        uri: Uri?,
        accepted: Boolean = false,
        userMessage: String? = null
    ): ChallengeUiState {
        if (uri == null) return ChallengeUiState.Empty
        return when (val parseResult = ChallengeLink.parse(uri)) {
            is ChallengeParseResult.Success -> {
                ChallengeUiState.Content(
                    challenge = parseResult.challenge,
                    accepted = accepted,
                    userMessage = userMessage
                )
            }
            is ChallengeParseResult.Failure -> ChallengeUiState.Error(userMessage)
        }
    }
}
