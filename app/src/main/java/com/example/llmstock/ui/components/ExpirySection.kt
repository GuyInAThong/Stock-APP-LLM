package com.example.llmstock.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.llmstock.data.model.DateType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.llmstock.R
import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.util.IsoDate

/** Expiry section of the item editor: dated batches, undated units, and the call to action. */
@Composable
fun ExpirySection(
    batches: List<Batch>,
    untrackedUnits: Int,
    showError: Boolean,
    freshDays: Int?,
    defaultFreshDays: Int?,
    onFreshDaysChange: (String) -> Unit,
    onAssign: (units: Int, isoDate: String) -> Unit,
    onAssignEstimated: (units: Int) -> Unit,
    onRemoveBatch: (batchId: String) -> Unit,
    onUpdateBatchDates: (batchId: String, units: Int, bought: String?, opened: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAssign by remember { mutableStateOf(false) }
    var editingBatch by remember { mutableStateOf<Batch?>(null) }
    editingBatch?.let { target ->
        BatchDatesDialog(
            batch = target,
            onConfirm = { units, bought, opened ->
                editingBatch = null
                onUpdateBatchDates(target.id, units, bought, opened)
            },
            onDismiss = { editingBatch = null }
        )
    }
    val today = IsoDate.today()
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.expiry_dates), style = MaterialTheme.typography.titleSmall)
        batches.sortedBy { it.expiryDate ?: "9999-99-99" }.forEach { batch ->
            val estimated = batch.dateType == DateType.ESTIMATED
            val status = ExpiryStatus.of(batch.expiryDate, today, estimated = estimated)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            if (estimated) R.string.estimated_batch_row else R.string.batch_row,
                            batch.quantity,
                            IsoDate.display(batch.expiryDate)
                        ),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    expiryStatusText(status)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (status.level == ExpiryLevel.EXPIRED) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val datesLine = listOfNotNull(
                        batch.startDate?.let { stringResource(R.string.batch_bought_line, IsoDate.display(it)) },
                        batch.openedDate?.let { stringResource(R.string.batch_opened_line, IsoDate.display(it)) }
                    ).joinToString(" • ")
                    if (datesLine.isNotEmpty()) {
                        Text(
                            datesLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { editingBatch = batch }) {
                    Icon(Icons.Default.EditCalendar, contentDescription = stringResource(R.string.edit_batch_dates))
                }
                IconButton(onClick = { onRemoveBatch(batch.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.remove_batch))
                }
            }
        }
        if (untrackedUnits > 0) {
            Text(
                stringResource(R.string.units_without_date, untrackedUnits),
                style = MaterialTheme.typography.bodyMedium,
                color = if (showError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showError) {
                Text(
                    stringResource(R.string.expiry_error_save),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(onClick = { showAssign = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.set_expiry_date))
            }
        }
        OutlinedTextField(
            value = freshDays?.toString().orEmpty(),
            onValueChange = onFreshDaysChange,
            label = { Text(stringResource(R.string.fresh_days_label)) },
            supportingText = {
                Text(
                    if (defaultFreshDays != null) pluralStringResource(R.plurals.fresh_days_default_hint, defaultFreshDays, defaultFreshDays)
                    else stringResource(R.string.fresh_days_none_hint)
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (showAssign) {
        AssignDateDialog(
            maxUnits = untrackedUnits,
            estimatedDays = freshDays ?: defaultFreshDays,
            onConfirm = { units, date -> showAssign = false; onAssign(units, date) },
            onEstimated = { units -> showAssign = false; onAssignEstimated(units) },
            onDismiss = { showAssign = false }
        )
    }
}
