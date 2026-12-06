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
import com.nordix.chekly.challenge.Challenge
import com.nordix.chekly.challenge.screen.ChallengeListScreen
import com.nordix.chekly.main.AppTab
import com.nordix.chekly.main.MainAction
import com.nordix.chekly.main.MainViewModel
import com.nordix.chekly.main.components.CheklyBottomBar
import com.nordix.chekly.main.components.MonthPickerBottomSheet
import com.nordix.chekly.main.states.ErrorStateView
import com.nordix.chekly.main.states.LoadingStateView
import com.nordix.chekly.addreceipt.AddReceiptScreen
import com.nordix.chekly.addreceipt.AddReceiptViewModel

@Composable
internal fun MainScreenContainer(
    onShareChallenge: (Challenge) -> Unit,
    addReceiptViewModel: AddReceiptViewModel,
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.currentTab) {
        if (uiState.currentTab != AppTab.ADD) addReceiptViewModel.reset()
    }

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
                AppTab.ADD -> {
                    val addReceiptState by addReceiptViewModel.uiState.collectAsStateWithLifecycle()
                    AddReceiptScreen(
                        state = addReceiptState,
                        onAction = addReceiptViewModel::onAction,
                        onSave = { addReceiptViewModel.saveAction()?.let(viewModel::onAction) },
                        onCancel = { viewModel.onAction(MainAction.TabSelected(AppTab.HOME)) }
                    )
                }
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
