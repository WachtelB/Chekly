package com.nordix.chekly.ui.state

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.nordix.chekly.core.R
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
fun ErrorStateView(
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.state_error_subtitle),
    buttonText: String = stringResource(R.string.button_back_home),
    buttonEnabled: Boolean = true,
    title: String = stringResource(R.string.state_error_title)
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(CheklyDimens.ScreenPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingMedium)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(CheklyDimens.StateIconSize),
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRetryClick,
                enabled = buttonEnabled,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = CheklyDimens.MinTouchTarget)
            ) {
                Text(text = buttonText)
            }
        }
    }
}
