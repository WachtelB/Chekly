package com.nordix.chekly

import android.app.Application
import com.nordix.chekly.data.BudgetLimitsRepository

class CheklyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        BudgetLimitsRepository.initialize(this)
    }
}
