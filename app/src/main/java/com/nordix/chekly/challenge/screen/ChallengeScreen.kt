package com.nordix.chekly.challenge.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nordix.chekly.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.challenge.Challenge
import com.nordix.chekly.challenge.ChallengeAction
import com.nordix.chekly.challenge.ChallengeUiState
import com.nordix.chekly.ui.theme.CheklyDimens
import com.nordix.chekly.ui.theme.CheklyTheme

@Composable
fun ChallengeScreen(
    state: ChallengeUiState,
    onAction: (ChallengeAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(CheklyDimens.SheetHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingLarge)
    ) {
        when (state) {
            ChallengeUiState.Empty -> {
                Text(
                    text = stringResource(R.string.challenge_invalid),
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            is ChallengeUiState.Error -> {
                Text(
                    text = stringResource(R.string.challenge_invalid),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Button(onClick = { onAction(ChallengeAction.Retry) }) {
                    Text(stringResource(CoreR.string.button_retry))
                }
            }
            is ChallengeUiState.Content -> {
                Text(
                    text = stringResource(R.string.challenge_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = stringResource(
                        R.string.challenge_description,
                        state.challenge.category,
                        state.challenge.limitRub,
                        state.challenge.days
                    ),
                    style = MaterialTheme.typography.bodyLarge
                )
                if (state.accepted) {
                    Text(
                        text = stringResource(R.string.challenge_accepted),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium
                    )
                } else {
                    Button(onClick = { onAction(ChallengeAction.AcceptClicked) }) {
                        Text(stringResource(R.string.challenge_accept))
                    }
                }
            }
        }
        TextButton(onClick = onClose) {
            Text(stringResource(R.string.challenge_close))
        }
    }
}

@Preview(name = "ChallengeScreen - Content", showBackground = true)
@Composable
private fun ChallengeScreenContentPreview() {
    CheklyTheme(dynamicColor = false) {
        ChallengeScreen(
            state = ChallengeUiState.Content(
                challenge = Challenge(category = "Кафе", limitRub = 2000, days = 14)
            ),
            onAction = {},
            onClose = {}
        )
    }
}

@Preview(name = "ChallengeScreen - Error", showBackground = true)
@Composable
private fun ChallengeScreenErrorPreview() {
    CheklyTheme(dynamicColor = false) {
        ChallengeScreen(
            state = ChallengeUiState.Error(),
            onAction = {},
            onClose = {}
        )
    }
}

@Preview(name = "ChallengeScreen - Empty", showBackground = true)
@Composable
private fun ChallengeScreenEmptyPreview() {
    CheklyTheme(dynamicColor = false) {
        ChallengeScreen(
            state = ChallengeUiState.Empty,
            onAction = {},
            onClose = {}
        )
    }
}
