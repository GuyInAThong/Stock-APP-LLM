package com.example.llmstock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.llmstock.R
import com.example.llmstock.ui.components.ExpiryDatePickerDialog
import com.example.llmstock.ui.components.VoiceRowCard
import com.example.llmstock.ui.viewmodel.VoiceAddUiState
import com.example.llmstock.ui.viewmodel.VoiceAddViewModel

/** Microphone button and the editable list of what was heard. */
@Composable
internal fun VoiceAddContent(
    uiState: VoiceAddUiState,
    onListen: () -> Unit,
    viewModel: VoiceAddViewModel,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    var datePickerFor by remember { mutableIntStateOf(-1) }
    if (datePickerFor >= 0) {
        ExpiryDatePickerDialog(
            initialIso = uiState.rows.getOrNull(datePickerFor)?.expiryDate,
            onConfirm = { date -> viewModel.setDate(datePickerFor, date); datePickerFor = -1 },
            onDismiss = { datePickerFor = -1 }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "mic") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onListen, enabled = !uiState.saving, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (uiState.listening) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            when {
                                uiState.listening -> R.string.voice_listening
                                uiState.rows.isEmpty() -> R.string.voice_start
                                else -> R.string.voice_say_more
                            }
                        )
                    )
                }
                Text(stringResource(R.string.voice_hint), style = MaterialTheme.typography.bodyMedium)
                if (uiState.heardText.isNotBlank()) {
                    Text(
                        stringResource(R.string.voice_heard, uiState.heardText),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        itemsIndexed(uiState.rows) { index, row ->
            VoiceRowCard(
                row = row,
                onNameChange = { viewModel.setName(index, it) },
                onQuantityChange = { viewModel.setQuantity(index, it) },
                onPickDate = { datePickerFor = index },
                onRemove = { viewModel.removeRow(index) }
            )
        }
        if (uiState.rows.isNotEmpty()) {
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = viewModel::clearAll,
                        enabled = !uiState.saving,
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.voice_clear)) }
                    Button(
                        onClick = { viewModel.save(onSaved) },
                        enabled = uiState.canSave,
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}
