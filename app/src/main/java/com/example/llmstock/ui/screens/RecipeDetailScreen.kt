package com.example.llmstock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.data.recipe.StarterRecipes
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.recipe.IngredientMatch
import com.example.llmstock.data.recipe.MatchState
import com.example.llmstock.ui.components.PickBatchDialog
import com.example.llmstock.ui.components.amountText
import com.example.llmstock.ui.components.labelRes
import com.example.llmstock.ui.viewmodel.RecipeDetailViewModel
import com.example.llmstock.ui.viewmodel.cookCandidates

/** Opening this screen never changes stock: only the two buttons write, and cooking asks for confirmation first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    onNavigateBack: () -> Unit,
    viewModel: RecipeDetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = java.util.Locale.getDefault().language
    val snackbar = remember { SnackbarHostState() }
    var showCookDialog by remember { mutableStateOf(false) }

    val message = state.addedToShopping?.let {
        if (it == 0) stringResource(R.string.cook_nothing_to_add) else stringResource(R.string.cook_added_missing, it)
    } ?: state.removedUnits?.let { stringResource(R.string.cook_removed, it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Text(
                        state.match?.recipe?.localizedName(language) ?: stringResource(R.string.cook_recipe_not_found),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        val match = state.match ?: return@Scaffold
        val recipe = match.recipe
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.cook_minutes, recipe.minutes) + " · " +
                        pluralStringResource(R.plurals.cook_servings, recipe.servings, recipe.servings),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            item { SectionTitle(stringResource(R.string.cook_ingredients)) }
            item {
                Text(
                    stringResource(R.string.cook_match_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(match.ingredients) { line -> IngredientRow(line, language) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    if (match.missingIngredientIds.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { viewModel.addMissingToShoppingList(language) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.cook_add_missing)) }
                    }
                    Button(onClick = { showCookDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.cook_cooked_it))
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.cook_steps)) }
            itemsIndexed(recipe.localizedSteps(language)) { index, step ->
                Text("${index + 1}. $step", style = MaterialTheme.typography.bodyLarge)
            }
            item {
                Text(
                    stringResource(R.string.cook_source, if (recipe.source == StarterRecipes.SOURCE) stringResource(R.string.cook_starter_source) else recipe.source),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
        if (showCookDialog) {
            CookConfirmDialog(
                candidates = match.cookCandidates(state.today),
                onConfirm = { ids, batches ->
                    showCookDialog = false
                    viewModel.cook(ids, batches)
                },
                onDismiss = { showCookDialog = false }
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
}


/** One ingredient: name and amount, a text state label (never color alone), and the stock item it matched. */
@Composable
private fun IngredientRow(line: IngredientMatch, language: String) {
    val name = line.ingredient?.localizedName(language) ?: line.line.ingredientId
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$name · ${amountText(line.line)}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                stringResource(line.state.labelRes()),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = when (line.state) {
                    MatchState.AVAILABLE -> MaterialTheme.colorScheme.primary
                    MatchState.MISSING -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        if (line.items.isNotEmpty()) {
            val names = line.items.joinToString { it.name }
            Text(
                if (line.state == MatchState.UNCERTAIN) stringResource(R.string.cook_expired_stock, names)
                else stringResource(R.string.cook_from_stock, names),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Lists the stock items cooking would use, each ticked by default. Items with several batches ask which one first
 * (same dialog as the scanner), so subtraction is never automatic for multi-batch items.
 */
@Composable
private fun CookConfirmDialog(
    candidates: List<Item>,
    onConfirm: (itemIds: List<String>, batchChoices: Map<String, String?>) -> Unit,
    onDismiss: () -> Unit
) {
    val ticked = remember { mutableStateMapOf<String, Boolean>().apply { candidates.forEach { put(it.id, true) } } }
    val batchChoices = remember { mutableStateMapOf<String, String?>() }
    var pickingFor by remember { mutableStateOf<Item?>(null) }

    // Asks for a batch for each ticked multi-source item in turn, then confirms once none is left.
    fun proceed() {
        val next = candidates.firstOrNull { ticked[it.id] == true && it.needsBatchChoice && it.id !in batchChoices }
        pickingFor = next
        if (next == null) onConfirm(candidates.filter { ticked[it.id] == true }.map { it.id }, batchChoices.toMap())
    }

    pickingFor?.let { item ->
        PickBatchDialog(
            item = item,
            onChosen = { batchId -> batchChoices[item.id] = batchId; proceed() },
            onCancel = { ticked[item.id] = false; pickingFor = null }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cook_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (candidates.isEmpty()) {
                    Text(stringResource(R.string.cook_nothing_to_remove))
                } else {
                    Text(stringResource(R.string.cook_confirm_hint), style = MaterialTheme.typography.bodySmall)
                    candidates.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = ticked[item.id] == true,
                                onCheckedChange = { checked ->
                                    ticked[item.id] = checked
                                    if (!checked) batchChoices.remove(item.id)
                                }
                            )
                            Text(item.name, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ticked.values.any { it },
                onClick = { proceed() }
            ) { Text(stringResource(R.string.cook_confirm_remove)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

