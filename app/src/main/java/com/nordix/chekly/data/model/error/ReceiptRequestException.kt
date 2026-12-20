package com.nordix.chekly.data.model.error

import java.io.IOException

internal class ReceiptRequestException(val error: ReceiptRequestError) : IOException()
