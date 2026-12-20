package com.nordix.chekly

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nordix.chekly.addreceipt.ReceiptPhotoRequests
import com.nordix.chekly.challenge.shareChallenge
import com.nordix.chekly.main.screen.MainScreenContainer
import com.nordix.chekly.navigation.ReceiptDeepLink
import com.nordix.chekly.ui.theme.CheklyTheme
import dagger.hilt.android.AndroidEntryPoint

private const val KEY_PENDING_RECEIPT_ID = "pending_receipt_id"

@AndroidEntryPoint
class MainActivity : LoggedActivity() {

    private var pendingReceiptId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val photoRequests = ReceiptPhotoRequests(this)
        photoRequests.observe()

        pendingReceiptId = if (savedInstanceState == null) {
            ReceiptDeepLink.parseReceiptId(intent.data)
        } else {
            savedInstanceState.getString(KEY_PENDING_RECEIPT_ID)
        }

        setContent {
            CheklyTheme {
                MainScreenContainer(
                    onPermission = photoRequests::onPermission,
                    deepLinkReceiptId = pendingReceiptId,
                    onDeepLinkConsumed = { pendingReceiptId = null },
                    onShareChallenge = { challenge ->
                        shareChallenge(this@MainActivity, challenge)
                    }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_RECEIPT_ID, pendingReceiptId)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ReceiptDeepLink.parseReceiptId(intent.data)?.let { id ->
            pendingReceiptId = id
        }
    }
}
