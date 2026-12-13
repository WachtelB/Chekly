package com.nordix.chekly.data

import java.io.IOException

internal class ReceiptSearchException(val reason: Reason) : IOException() {
    enum class Reason { FILTER, PERIOD }
}
