package com.nordix.chekly.data.model.error

import java.io.IOException

class ReceiptRequestException(val error: ReceiptRequestError) : IOException()
