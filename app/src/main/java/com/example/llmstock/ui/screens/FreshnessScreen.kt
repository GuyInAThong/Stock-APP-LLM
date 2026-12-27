package com.example.llmstock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.data.AppSettings
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.data.model.Item
import com.example.llmstock.ui.components.FreshPeriodField
import com.example.llmstock.ui.viewmodel.FreshnessViewModel

/** Per-item freshness periods, grouped by category like the Stock screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreshnessScreen(
    onNavigateBack: () -> Unit,
    viewModel: FreshnessViewModel = hiltViewModel()
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val expiryLeadDays by viewModel.expiryLeadDays.collectAsStateWithLifecycle()
    val categoryDefaults by viewModel.categoryDefaults.collectAsStateWithLifecycle()
    val language = java.util.Locale.getDefault().language
    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(stringResource(R.string.settings_freshness)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "lead_days") {
                ExpiryLeadDaysCard(
                    leadDays = expiryLeadDays,
                    onChange = viewModel::setExpiryLeadDays
                )
            }
            item {
                Text(
                    stringResource(R.string.settings_freshness_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (groups.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.settings_freshness_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
            }
            groups.forEach { group ->
                item(key = "h_" + group.category.key) {
                    Text(
                        group.category.localizedName(language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
                categoryDefaults?.let { defaults ->
                    item(key = "d_" + group.category.key) {
                        val builtIn = FreshnessDefaults.builtIn(group.category.key)
                        FreshPeriodField(
                            itemKey = group.category.key,
                            days = defaults[group.category.key],
                            label = stringResource(R.string.category_fresh_label),
                            onDaysChange = { viewModel.setCategoryFreshDays(group.category.key, it) },
                            hint = builtIn?.let { stringResource(R.string.category_fresh_built_in, it) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                items(group.items, key = { it.id }) { item ->
                    FreshnessRow(
                        item = item,
                        default = FreshnessDefaults.forCategory(item.category, categoryDefaults.orEmpty()),
                        globalLeadDays = expiryLeadDays,
                        onFreshDaysChange = { viewModel.setFreshDays(item.id, it) },
                        onWarnDaysChange = { viewModel.setWarnDays(item.id, it) },
                        onAutoRestockChange = { viewModel.setAutoRestock(item.id, it) }
                    )
                }
            }
        }
    }
}

/** How many days before expiry an item starts warning. Lives here next to the per-item freshness periods. */
@Composable
private fun ExpiryLeadDaysCard(leadDays: Int, onChange: (Int) -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.expiry_warning_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.expiry_warning_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onChange(leadDays - 1) }, enabled = leadDays > 0) {
                    Icon(Icons.Default.Remove, contentDescription = null)
                }
                Text(
                    text = if (leadDays == 0) stringResource(R.string.expiry_warning_off)
                    else pluralStringResource(R.plurals.expiry_warning_days, leadDays, leadDays),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                IconButton(
                    onClick = { onChange(leadDays + 1) },
                    enabled = leadDays < AppSettings.MAX_EXPIRY_LEAD_DAYS
                ) { Icon(Icons.Default.Add, contentDescription = null) }
            }
            Text(
                text = stringResource(R.string.warn_days_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FreshnessRow(
    item: Item,
    default: Int?,
    globalLeadDays: Int,
    onFreshDaysChange: (String) -> Unit,
    onWarnDaysChange: (String) -> Unit,
    onAutoRestockChange: (Boolean) -> Unit
) {
    // Local text is the source of truth while typing. Keyed on the id only: re-keying on the saved value would
    // overwrite the field with a stale value when a fast typist's earlier keystroke finishes saving.
    var warnText by remember(item.id) { mutableStateOf(item.warnDays?.toString().orEmpty()) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(item.name, style = MaterialTheme.typography.bodyLarge)
        Text(
            if (default != null) stringResource(R.string.fresh_days_default_short, default)
            else stringResource(R.string.fresh_days_not_set),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FreshPeriodField(
                itemKey = item.id,
                days = item.freshDays,
                label = stringResource(R.string.fresh_days_short_label),
                onDaysChange = onFreshDaysChange,
                modifier = Modifier.weight(1f)
            )
            // Blank means "use the global window", so the placeholder shows what that currently is.
            OutlinedTextField(
                value = warnText,
                onValueChange = { input ->
                    warnText = input.filter { it.isDigit() }.take(2)
                    onWarnDaysChange(warnText)
                },
                label = { Text(stringResource(R.string.warn_days_short_label)) },
                placeholder = { Text(globalLeadDays.toString()) },
                suffix = { Text(stringResource(R.string.fresh_days_unit)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = stringResource(R.string.auto_restock_label),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!item.autoRestock) {
                    Text(
                        text = stringResource(R.string.auto_restock_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = item.autoRestock,
                onCheckedChange = onAutoRestockChange
            )
        }
    }
}
