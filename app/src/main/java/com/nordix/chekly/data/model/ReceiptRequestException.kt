package com.nordix.chekly.data.model

import java.io.IOException

internal class ReceiptRequestException(val error: ReceiptRequestError) : IOException()
