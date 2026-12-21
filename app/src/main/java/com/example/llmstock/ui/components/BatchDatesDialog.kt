package com.example.llmstock.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.llmstock.R
import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.BatchDateError
import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.validateBatchDates
import com.example.llmstock.util.IsoDate

private enum class DateField { BOUGHT, OPENED }

/**
 * Edits the bought and opened dates of a batch. With more than one unit the user picks how many,
 * and only those split off (opening one carton does not open the pack). For an estimated date it
 * says the expiry will be recalculated.
 */
@Composable
fun BatchDatesDialog(
    batch: Batch,
    onConfirm: (units: Int, bought: String?, opened: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var bought by remember(batch.id) { mutableStateOf(batch.startDate) }
    var opened by remember(batch.id) { mutableStateOf(batch.openedDate) }
    var units by remember(batch.id) { mutableIntStateOf(batch.quantity.coerceAtLeast(1)) }
    var picking by remember { mutableStateOf<DateField?>(null) }
    val error = validateBatchDates(bought, opened, IsoDate.today())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_dates_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (batch.quantity > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.units), modifier = Modifier.weight(1f))
                        IconButton(onClick = { units = (units - 1).coerceAtLeast(1) }, enabled = units > 1) {
                            Icon(Icons.Default.Remove, contentDescription = null)
                        }
                        Text(units.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        IconButton(
                            onClick = { units = (units + 1).coerceAtMost(batch.quantity) },
                            enabled = units < batch.quantity
                        ) { Icon(Icons.Default.Add, contentDescription = null) }
                    }
                }
                DateRow(
                    label = stringResource(R.string.bought_on),
                    value = bought,
                    emptyText = stringResource(R.string.date_not_set),
                    onPick = { picking = DateField.BOUGHT },
                    onClear = { bought = null }
                )
                DateRow(
                    label = stringResource(R.string.opened_on),
                    value = opened,
                    emptyText = stringResource(R.string.not_opened),
                    onPick = { picking = DateField.OPENED },
                    onClear = { opened = null }
                )
                if (batch.dateType == DateType.ESTIMATED) {
                    Text(
                        stringResource(R.string.batch_dates_recalc_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when (error) {
                    BatchDateError.OPENED_BEFORE_BOUGHT -> stringResource(R.string.batch_dates_error_order)
                    BatchDateError.DATE_IN_FUTURE -> stringResource(R.string.batch_dates_error_future)
                    null -> null
                }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = error == null, onClick = { onConfirm(units, bought, opened) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )

    picking?.let { field ->
        ExpiryDatePickerDialog(
            initialIso = (if (field == DateField.BOUGHT) bought else opened) ?: IsoDate.today(),
            onConfirm = { iso ->
                if (field == DateField.BOUGHT) bought = iso else opened = iso
                picking = null
            },
            onDismiss = { picking = null }
        )
    }
}

@Composable
private fun DateRow(label: String, value: String?, emptyText: String, onPick: () -> Unit, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value?.let { IsoDate.display(it) } ?: emptyText, style = MaterialTheme.typography.bodyLarge)
        }
        if (value != null) {
            TextButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
        }
        OutlinedButton(onClick = onPick) { Text(stringResource(R.string.pick_date_short)) }
    }
}
