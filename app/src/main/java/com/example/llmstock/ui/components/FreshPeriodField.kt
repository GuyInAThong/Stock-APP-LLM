package com.example.llmstock.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.llmstock.R
import com.example.llmstock.data.model.FreshPeriod
import com.example.llmstock.data.model.FreshUnit

/**
 * Number field with a days/months switch for a freshness period. [onDaysChange] always receives days as text
 * (blank = cleared). Switching the unit keeps the typed number, so "6" days becomes "6" months.
 *
 * [days] is only read when the field first appears or [itemKey] changes: while typing, the local text is the
 * source of truth, so a slow save can never overwrite newer input.
 */
@Composable
fun FreshPeriodField(
    itemKey: String?,
    days: Int?,
    label: String,
    onDaysChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null
) {
    val savedMonths = remember(itemKey) { days?.let(FreshPeriod::daysToMonths) }
    var unit by remember(itemKey) {
        mutableStateOf(if (savedMonths != null) FreshUnit.MONTHS else FreshUnit.DAYS)
    }
    var text by remember(itemKey) { mutableStateOf((savedMonths ?: days)?.toString().orEmpty()) }

    fun update(newText: String, newUnit: FreshUnit) {
        unit = newUnit
        text = FreshPeriod.cleanInput(newText, newUnit)
        onDaysChange(FreshPeriod.toDays(text, newUnit)?.toString().orEmpty())
    }

    val convertedDays = if (unit == FreshUnit.MONTHS) FreshPeriod.toDays(text, unit) else null
    val supporting = convertedDays?.let { stringResource(R.string.fresh_months_as_days, it) } ?: hint

    Column(modifier = modifier) {
        OutlinedTextField(
            value = text,
            onValueChange = { update(it, unit) },
            label = { Text(label) },
            supportingText = supporting?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = unit == FreshUnit.DAYS,
                onClick = { update(text, FreshUnit.DAYS) },
                label = { Text(stringResource(R.string.fresh_days_unit)) }
            )
            FilterChip(
                selected = unit == FreshUnit.MONTHS,
                onClick = { update(text, FreshUnit.MONTHS) },
                label = { Text(stringResource(R.string.fresh_months_unit)) }
            )
        }
    }
}
