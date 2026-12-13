package com.nordix.chekly.main.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nordix.chekly.addreceipt.AddReceiptScreenContainer
import com.nordix.chekly.challenge.Challenge
import com.nordix.chekly.challenge.screen.ChallengeListScreen
import com.nordix.chekly.main.AppTab
import com.nordix.chekly.main.MainAction
import com.nordix.chekly.main.MainViewModel
import com.nordix.chekly.main.components.CheklyBottomBar
import com.nordix.chekly.main.components.MonthPickerBottomSheet
import com.nordix.chekly.main.states.ErrorStateView
import com.nordix.chekly.main.states.LoadingStateView

@Composable
internal fun MainScreenContainer(
    onShareChallenge: (Challenge) -> Unit,
    onPermission: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onAction(MainAction.MessageShown)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            CheklyBottomBar(
                currentTab = uiState.currentTab,
                onTabSelected = { tab -> viewModel.onAction(MainAction.TabSelected(tab)) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AddReceiptScreenContainer(
                visible = uiState.currentTab == AppTab.ADD,
                onPermission = onPermission,
                onSave = viewModel::onAction,
                onCancel = { viewModel.onAction(MainAction.TabSelected(AppTab.HOME)) }
            )

            when (uiState.currentTab) {
                AppTab.HOME -> {
                    MainScreen(
                        state = uiState,
                        onAction = viewModel::onAction
                    )
                }
                AppTab.HISTORY -> {
                    LoadingStateView()
                }
                AppTab.ADD -> Unit
                AppTab.BUDGET -> {
                    ErrorStateView(
                        onRetryClick = { viewModel.onAction(MainAction.Retry) }
                    )
                }
                AppTab.CHALLENGES -> {
                    ChallengeListScreen(
                        challenges = uiState.challenges,
                        onShare = onShareChallenge
                    )
                }
            }

            if (uiState.isMonthPickerVisible) {
                MonthPickerBottomSheet(
                    currentMonth = uiState.selectedMonth,
                    currentYear = uiState.selectedYear,
                    onDismiss = { viewModel.onAction(MainAction.DismissMonthPicker) },
                    onApply = { month, year ->
                        viewModel.onAction(MainAction.SelectPeriod(month, year))
                    }
                )
            }
        }
    }
}
