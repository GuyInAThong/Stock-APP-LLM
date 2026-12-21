package com.example.llmstock.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.llmstock.R
import com.example.llmstock.data.recipe.Allergen
import com.example.llmstock.data.recipe.Diet
import com.example.llmstock.data.recipe.MatchState
import com.example.llmstock.data.recipe.RecipeIngredient
import com.example.llmstock.data.recipe.RecipeUnit

@StringRes
fun Diet.labelRes(): Int = when (this) {
    Diet.VEGAN -> R.string.diet_vegan
    Diet.VEGETARIAN -> R.string.diet_vegetarian
    Diet.PESCATARIAN -> R.string.diet_pescatarian
}

@StringRes
fun Allergen.labelRes(): Int = when (this) {
    Allergen.GLUTEN -> R.string.allergen_gluten
    Allergen.CRUSTACEANS -> R.string.allergen_crustaceans
    Allergen.EGGS -> R.string.allergen_eggs
    Allergen.FISH -> R.string.allergen_fish
    Allergen.PEANUTS -> R.string.allergen_peanuts
    Allergen.SOY -> R.string.allergen_soy
    Allergen.MILK -> R.string.allergen_milk
    Allergen.TREE_NUTS -> R.string.allergen_tree_nuts
    Allergen.CELERY -> R.string.allergen_celery
    Allergen.MUSTARD -> R.string.allergen_mustard
    Allergen.SESAME -> R.string.allergen_sesame
    Allergen.SULPHITES -> R.string.allergen_sulphites
    Allergen.LUPIN -> R.string.allergen_lupin
    Allergen.MOLLUSCS -> R.string.allergen_molluscs
}

/** Always text, never color alone, so the state is readable with TalkBack and without color vision. */
@StringRes
fun MatchState.labelRes(): Int = when (this) {
    MatchState.AVAILABLE -> R.string.cook_state_available
    MatchState.PARTIAL -> R.string.cook_state_partial
    MatchState.MISSING -> R.string.cook_state_missing
    MatchState.OPTIONAL -> R.string.cook_state_optional
    MatchState.UNCERTAIN -> R.string.cook_state_uncertain
}

@StringRes
private fun RecipeUnit.labelRes(): Int = when (this) {
    RecipeUnit.G -> R.string.unit_g
    RecipeUnit.KG -> R.string.unit_kg
    RecipeUnit.ML -> R.string.unit_ml
    RecipeUnit.L -> R.string.unit_l
    RecipeUnit.PIECE -> R.string.unit_piece
    RecipeUnit.TSP -> R.string.unit_tsp
    RecipeUnit.TBSP -> R.string.unit_tbsp
    RecipeUnit.CUP -> R.string.unit_cup
    RecipeUnit.PINCH -> R.string.unit_pinch
    RecipeUnit.TO_TASTE -> R.string.unit_to_taste
}

/** "200 g", "2 ×", "1 tbsp", or "to taste" when there is no amount. */
@Composable
fun amountText(line: RecipeIngredient): String {
    val unit = stringResource(line.unit.labelRes())
    val amount = line.amount ?: return unit
    val number = if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()
    return "$number $unit"
}
