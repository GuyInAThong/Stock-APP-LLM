package com.example.llmstock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.data.recipe.MatchState
import com.example.llmstock.data.recipe.RecipeMatch
import com.example.llmstock.ui.viewmodel.CookViewModel

/** Bundled recipes ranked against stock. Ranking and allergen/diet filtering live in `RecipeMatcher`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookScreen(
    onOpenRecipe: (String) -> Unit,
    onOpenPreferences: () -> Unit,
    viewModel: CookViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = java.util.Locale.getDefault().language
    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(stringResource(R.string.cook), style = MaterialTheme.typography.titleMedium) },
                actions = {
                    IconButton(onClick = onOpenPreferences) {
                        Icon(Icons.Default.Tune, contentDescription = stringResource(R.string.cook_preferences))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.cook_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large
                )
            }
            if (state.hiddenCount > 0) {
                item(key = "hidden") {
                    Text(
                        stringResource(R.string.cook_hidden, state.hiddenCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (state.matches.isEmpty()) {
                item(key = "empty") {
                    Text(stringResource(R.string.cook_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(state.matches, key = { it.recipe.id }) { match ->
                RecipeCard(match, language, onClick = { onOpenRecipe(match.recipe.id) })
            }
        }
    }
}

@Composable
private fun RecipeCard(match: RecipeMatch, language: String, onClick: () -> Unit) {
    val required = match.ingredients.filter { !it.line.optional }
    val have = required.count { it.state == MatchState.AVAILABLE }
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(match.recipe.localizedName(language), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(
                    stringResource(R.string.cook_have_count, have, required.size),
                    stringResource(R.string.cook_minutes, match.recipe.minutes),
                    pluralStringResource(R.plurals.cook_servings, match.recipe.servings, match.recipe.servings)
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium
            )
            if (match.urgentCount > 0) {
                Text(
                    stringResource(R.string.cook_uses_soon, match.urgentCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (match.disliked.isNotEmpty()) {
                Text(
                    stringResource(R.string.cook_disliked),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

