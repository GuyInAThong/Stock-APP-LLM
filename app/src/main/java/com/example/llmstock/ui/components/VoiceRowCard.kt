package com.example.llmstock.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.llmstock.R
import com.example.llmstock.ui.viewmodel.VoiceRow
import com.example.llmstock.util.IsoDate

/** One heard item: name, count, what saving will do, and the date (or the button to choose one). */
@Composable
fun VoiceRowCard(
    row: VoiceRow,
    onNameChange: (String) -> Unit,
    onQuantityChange: (Int) -> Unit,
    onPickDate: () -> Unit,
    onRemove: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = row.spoken.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.item_name)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.voice_remove_row))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.quantity), modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onQuantityChange(row.spoken.quantity - 1) },
                    enabled = row.spoken.quantity > 1
                ) { Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.decrease_value, stringResource(R.string.quantity))) }
                Text(
                    row.spoken.quantity.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { onQuantityChange(row.spoken.quantity + 1) }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.increase_value, stringResource(R.string.quantity)))
                }
            }
            Text(
                text = row.existing?.let { stringResource(R.string.voice_existing_item, it.name) }
                    ?: stringResource(R.string.voice_new_item),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (row.needsDate) {
                Button(onClick = onPickDate, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.voice_needs_date))
                }
            } else {
                TextButton(onClick = onPickDate) {
                    Text(
                        stringResource(
                            if (row.estimated) R.string.voice_estimated_date else R.string.voice_printed_date,
                            IsoDate.display(row.expiryDate)
                        )
                    )
                }
            }
        }
    }
}
