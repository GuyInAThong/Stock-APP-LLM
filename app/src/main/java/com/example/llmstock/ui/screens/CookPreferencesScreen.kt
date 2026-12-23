package com.example.llmstock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.data.recipe.Allergen
import com.example.llmstock.data.recipe.Diet
import com.example.llmstock.data.recipe.IngredientCatalog
import com.example.llmstock.ui.components.labelRes
import com.example.llmstock.ui.viewmodel.CookPreferencesViewModel

/** Diets, allergies and dislikes. Saved to DataStore on every tap; local only (not synced to B2). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookPreferencesScreen(
    onNavigateBack: () -> Unit,
    viewModel: CookPreferencesViewModel = hiltViewModel()
) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val language = java.util.Locale.getDefault().language
    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(stringResource(R.string.cook_preferences), style = MaterialTheme.typography.titleMedium) },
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
            item { Heading(stringResource(R.string.cook_diets)) }
            item {
                ChipRow {
                    Diet.entries.forEach { diet ->
                        FilterChip(
                            selected = diet in prefs.diets,
                            onClick = { viewModel.toggleDiet(diet) },
                            label = { Text(stringResource(diet.labelRes())) }
                        )
                    }
                }
            }
            item { Heading(stringResource(R.string.cook_allergies)) }
            item {
                ChipRow {
                    Allergen.entries.forEach { allergen ->
                        FilterChip(
                            selected = allergen in prefs.allergies,
                            onClick = { viewModel.toggleAllergen(allergen) },
                            label = { Text(stringResource(allergen.labelRes())) }
                        )
                    }
                }
            }
            item { Heading(stringResource(R.string.cook_dislikes)) }
            item {
                val sortedIngredients = remember(language) {
                    IngredientCatalog.ALL.sortedBy { it.localizedName(language) }
                }
                ChipRow {
                    sortedIngredients.forEach { ing ->
                        FilterChip(
                            selected = ing.id in prefs.dislikes,
                            onClick = { viewModel.toggleDislike(ing.id) },
                            label = { Text(ing.localizedName(language)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) { content() }
}
