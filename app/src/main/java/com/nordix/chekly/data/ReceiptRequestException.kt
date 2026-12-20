package com.nordix.chekly.data

import java.io.IOException

internal class ReceiptRequestException(val error: ReceiptRequestError) : IOException()
