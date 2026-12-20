package com.nordix.chekly.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.util.Calendar

internal const val MONTHS_PER_YEAR = 12

@Immutable
@Serializable
data class SelectedPeriod(
    val monthIndex: Int = Calendar.OCTOBER,
    val year: Int = 2026
)
