package com.example.llmstock.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.llmstock.R
import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.effectiveFreshDays
import com.example.llmstock.util.IsoDate

/**
 * Asks for the expiry date of one added unit of [item]. Offers [lastExpiryDate] as a one-tap shortcut so
 * bulk scanning stays fast, otherwise opens the date picker. Shows OCR-recognized date and freshness if present.
 * [onScanExpiry] is called when the user wants to scan the expiry date with the camera.
 * [recognizedFreshnessDays] is used to auto-populate the estimated-date button if no printed date.
 */
@Composable
fun AddUnitDateDialog(
    item: Item,
    lastExpiryDate: String?,
    recognizedDate: String? = null,
    recognizedFreshnessDays: Int? = null,
    onDateChosen: (String) -> Unit,
    onEstimated: () -> Unit,
    onScanExpiry: (() -> Unit)? = null,
    onCancel: () -> Unit
) {
    val estimatedDays = recognizedFreshnessDays ?: item.effectiveFreshDays
    var showPicker by remember { mutableStateOf(false) }
    if (showPicker) {
        ExpiryDatePickerDialog(
            initialIso = recognizedDate ?: lastExpiryDate,
            onConfirm = onDateChosen,
            onDismiss = onCancel
        )
        return
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.scan_expiry_title, item.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (recognizedDate != null) {
                    Button(onClick = { onDateChosen(recognizedDate) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.scan_recognized_date, IsoDate.display(recognizedDate)))
                    }
                }
                if (lastExpiryDate != null && recognizedDate == null) {
                    Button(onClick = { onDateChosen(lastExpiryDate) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.scan_same_as_last, IsoDate.display(lastExpiryDate)))
                    }
                }
                if (estimatedDays != null) {
                    OutlinedButton(onClick = onEstimated, modifier = Modifier.fillMaxWidth()) {
                        Text(pluralStringResource(R.plurals.use_estimated_date, estimatedDays, estimatedDays))
                    }
                }
                if (onScanExpiry != null) {
                    OutlinedButton(onClick = onScanExpiry, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (recognizedDate != null) R.string.scan_expiry_again else R.string.scan_expiry_date))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showPicker = true }) { Text(stringResource(R.string.pick_date)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Asks which batch to take one unit from. [batchId] is null for the units that have no date. */
@Composable
fun PickBatchDialog(
    item: Item,
    onChosen: (batchId: String?) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.scan_choose_batch, item.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item.batchList.filter { it.quantity > 0 }
                    .sortedBy { it.expiryDate ?: "9999-99-99" }
                    .forEach { batch ->
                        val shown = batch.expiryDate?.let { IsoDate.display(it) }
                        val label = when {
                            shown == null -> stringResource(R.string.no_expiry_date)
                            batch.dateType == DateType.ESTIMATED -> "~$shown"
                            else -> shown
                        }
                        OutlinedButton(onClick = { onChosen(batch.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.scan_batch_option, label, batch.quantity))
                        }
                    }
                if (item.untrackedQuantity > 0) {
                    OutlinedButton(onClick = { onChosen(null) }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(
                                R.string.scan_batch_option,
                                stringResource(R.string.no_expiry_date),
                                item.untrackedQuantity
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } }
    )
}
