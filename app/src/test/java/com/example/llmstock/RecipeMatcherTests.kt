package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.recipe.Allergen
import com.example.llmstock.data.recipe.Diet
import com.example.llmstock.data.recipe.MatchState
import com.example.llmstock.data.recipe.RecipePreferences
import com.example.llmstock.data.recipe.Recipe
import com.example.llmstock.data.recipe.RecipeIngredient
import com.example.llmstock.data.recipe.RecipeMatcher
import com.example.llmstock.data.recipe.RecipeUnit
import com.example.llmstock.data.recipe.StarterRecipes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeMatcherTests {

    private val today = "2026-12-20"

    private fun item(name: String, qty: Int = 1, expiry: String? = null) = Item(
        id = name, name = name, barcode = null, quantity = qty, minQuantity = 0, location = "PANTRY", imageUrl = null,
        batches = expiry?.let { listOf(Batch(id = "b$name", quantity = qty, expiryDate = it)) }
    )

    private fun recipe(id: String, minutes: Int = 10, vararg lines: RecipeIngredient) =
        Recipe(id, id, id, minutes, 2, lines.toList(), listOf("x"), listOf("x"), "test")

    private fun line(id: String, amount: Double? = null, unit: RecipeUnit = RecipeUnit.TO_TASTE, optional: Boolean = false) =
        RecipeIngredient(id, amount, unit, optional)

    private fun state(line: RecipeIngredient, vararg stock: Item) =
        RecipeMatcher.matchIngredient(line, stock.toList(), today, 3).state

    @Test
    fun states() {
        assertEquals(MatchState.AVAILABLE, state(line("milk"), item("Leite")))
        assertEquals(MatchState.MISSING, state(line("milk")))
        assertEquals(MatchState.MISSING, state(line("milk"), item("Leite", qty = 0)))
        assertEquals(MatchState.OPTIONAL, state(line("milk", optional = true)))
        assertEquals(MatchState.UNCERTAIN, state(line("salt")))
        assertEquals(MatchState.UNCERTAIN, state(line("milk"), item("Leite", expiry = "2026-12-19")))
        assertEquals(MatchState.PARTIAL, state(line("egg", 3.0, RecipeUnit.PIECE), item("Ovos", qty = 2)))
        assertEquals(MatchState.AVAILABLE, state(line("egg", 2.0, RecipeUnit.PIECE), item("Ovos", qty = 2)))
        // Grams cannot be compared to a unit count, so any stock counts.
        assertEquals(MatchState.AVAILABLE, state(line("rice", 500.0, RecipeUnit.G), item("Arroz")))
    }

    @Test
    fun expiredAndUsableTogether_isAvailable() {
        assertEquals(MatchState.AVAILABLE, state(line("milk"), item("Leite A", expiry = "2026-12-01"), item("Leite B")))
    }

    @Test
    fun urgent_onlyForUsableStockInsideWindow() {
        assertTrue(RecipeMatcher.matchIngredient(line("milk"), listOf(item("Leite", expiry = "2026-12-22")), today, 3).urgent)
        assertFalse(RecipeMatcher.matchIngredient(line("milk"), listOf(item("Leite", expiry = "2026-12-30")), today, 3).urgent)
        assertFalse(RecipeMatcher.matchIngredient(line("milk"), listOf(item("Leite", expiry = "2026-12-10")), today, 3).urgent)
    }

    @Test
    fun coverage_ignoresOptional() {
        val r = recipe("r", 10, line("milk"), line("rice"), line("honey", optional = true))
        val m = RecipeMatcher.match(r, listOf(item("Milk")), today)
        assertEquals(0.5, m.coverage, 0.0)
        assertEquals(1, m.missingCount)
        assertEquals(listOf("rice"), m.missingIngredientIds)
    }

    @Test
    fun allergy_blocksEvenOptionalIngredient() {
        val r = recipe("r", 10, line("rice"), line("cheese", optional = true))
        val m = RecipeMatcher.match(r, emptyList(), today, RecipePreferences(allergies = setOf(Allergen.MILK)))
        assertEquals(setOf(Allergen.MILK), m.blockedBy)
        assertTrue(RecipeMatcher.rank(listOf(r), emptyList(), today, RecipePreferences(allergies = setOf(Allergen.MILK))).isEmpty())
    }

    @Test
    fun diets() {
        val omelette = StarterRecipes.ALL.first { it.id == "omelette" }
        val tunaRice = StarterRecipes.ALL.first { it.id == "tuna_rice" }
        fun allowed(r: Recipe, d: Diet) = RecipeMatcher.match(r, emptyList(), today, RecipePreferences(diets = setOf(d))).allowed
        assertTrue(allowed(omelette, Diet.VEGETARIAN))
        assertFalse(allowed(omelette, Diet.VEGAN))
        assertFalse(allowed(tunaRice, Diet.VEGETARIAN))
        assertTrue(allowed(tunaRice, Diet.PESCATARIAN))
    }

    @Test
    fun rank_coverageThenMissingThenDislikesThenUrgencyThenTime() {
        val full = recipe("full", 50, line("rice"))
        val half = recipe("half", 5, line("rice"), line("lentils"))
        val ranked = RecipeMatcher.rank(listOf(half, full), listOf(item("Arroz")), today)
        assertEquals(listOf("full", "half"), ranked.map { it.recipe.id })

        val slow = recipe("slow", 30, line("rice"))
        val quick = recipe("quick", 10, line("rice"))
        assertEquals(listOf("quick", "slow"), RecipeMatcher.rank(listOf(slow, quick), listOf(item("Arroz")), today).map { it.recipe.id })

        val milky = recipe("milky", 30, line("milk"))
        val urgentStock = listOf(item("Arroz"), item("Leite", expiry = "2026-12-21"))
        assertEquals("milky", RecipeMatcher.rank(listOf(quick, milky), urgentStock, today).first().recipe.id)

        val disliked = RecipePreferences(dislikes = setOf("milk"))
        assertEquals("quick", RecipeMatcher.rank(listOf(milky, quick), urgentStock, today, disliked).first().recipe.id)
    }

    @Test
    fun rank_isDeterministicOnTies() {
        val a = recipe("a", 10, line("rice"))
        val b = recipe("b", 10, line("rice"))
        assertEquals(listOf("a", "b"), RecipeMatcher.rank(listOf(b, a), emptyList(), today).map { it.recipe.id })
    }

    @Test
    fun matching_neverChangesStock() {
        val stock = listOf(item("Ovos", qty = 6), item("Queijo"))
        val before = stock.map { it.copy() }
        RecipeMatcher.rank(StarterRecipes.ALL, stock, today)
        assertEquals(before, stock)
    }
}
