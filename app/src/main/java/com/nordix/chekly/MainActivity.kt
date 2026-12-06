package com.nordix.chekly

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.nordix.chekly.challenge.shareChallenge
import com.nordix.chekly.main.screen.MainScreenContainer
import com.nordix.chekly.addreceipt.AddReceiptViewModel
import com.nordix.chekly.addreceipt.ReceiptPhotoRequests
import com.nordix.chekly.ui.theme.CheklyTheme

class MainActivity : LoggedActivity() {
    private val addReceiptViewModel by viewModels<AddReceiptViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReceiptPhotoRequests(this, addReceiptViewModel).observe()

        setContent {
            CheklyTheme {
                MainScreenContainer(
                    addReceiptViewModel = addReceiptViewModel,
                    onShareChallenge = { challenge ->
                        shareChallenge(this@MainActivity, challenge)
                    }
                )
            }
        }
    }
}
