package com.example.llmstock.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.example.llmstock.R
import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.util.IsoDate

/** Text for a status (never color alone). Null when there is nothing worth saying (no date, or far away). */
@Composable
fun expiryStatusText(status: ExpiryStatus): String? = when (status.level) {
    ExpiryLevel.EXPIRED ->
        stringResource(if (status.estimated) R.string.expiry_estimated_expired else R.string.expiry_expired)
    ExpiryLevel.TODAY ->
        stringResource(if (status.estimated) R.string.expiry_estimated_today else R.string.expiry_today)
    ExpiryLevel.SOON ->
        if (status.estimated) pluralStringResource(R.plurals.expiry_estimated_in_days, status.days ?: 0, status.days ?: 0)
        else pluralStringResource(R.plurals.expiry_in_days, status.days ?: 0, status.days ?: 0)
    ExpiryLevel.OK, ExpiryLevel.NONE -> null
}

/** Material3 date picker in a dialog. Returns an ISO `yyyy-MM-dd` date. Past dates are allowed on purpose. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpiryDatePickerDialog(
    initialIso: String? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initial = IsoDate.toUtcMillis(initialIso.orEmpty()) ?: IsoDate.toUtcMillis(IsoDate.today())
    val state = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onConfirm(IsoDate.fromUtcMillis(it)) } }
            ) { Text(stringResource(R.string.set_date)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    ) {
        DatePicker(state = state)
    }
}

/** Choose how many of the undated units get a date, then pick the date. */
@Composable
fun AssignDateDialog(
    maxUnits: Int,
    estimatedDays: Int?,
    onConfirm: (units: Int, isoDate: String) -> Unit,
    onEstimated: (units: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var units by remember { mutableIntStateOf(maxUnits.coerceAtLeast(1)) }
    var showPicker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_expiry_date)) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.units), modifier = Modifier.weight(1f))
                IconButton(onClick = { units = (units - 1).coerceAtLeast(1) }, enabled = units > 1) {
                    Icon(Icons.Default.Remove, contentDescription = null)
                }
                Text(units.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { units = (units + 1).coerceAtMost(maxUnits) }, enabled = units < maxUnits) {
                    Icon(Icons.Default.Add, contentDescription = null)
                }
            }
        },
        confirmButton = { TextButton(onClick = { showPicker = true }) { Text(stringResource(R.string.pick_date)) } },
        dismissButton = {
            Row {
                if (estimatedDays != null) {
                    TextButton(onClick = { onEstimated(units) }) {
                        Text(pluralStringResource(R.plurals.use_estimated_date, estimatedDays, estimatedDays))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
    if (showPicker) {
        ExpiryDatePickerDialog(
            onConfirm = { showPicker = false; onConfirm(units, it) },
            onDismiss = { showPicker = false }
        )
    }
}
