package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.recipe.IngredientCatalog
import com.example.llmstock.data.recipe.RecipeMatcher
import com.example.llmstock.data.recipe.StarterRecipes
import com.example.llmstock.data.recipe.plannedShoppingItems
import com.example.llmstock.ui.viewmodel.cookCandidates
import com.example.llmstock.ui.viewmodel.matchesQuery
import com.example.llmstock.ui.viewmodel.toggled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CookFlowTests {

    private val today = "2026-12-20"

    private fun item(name: String, qty: Int = 1, expiry: String? = null, id: String = name) = Item(
        id = id, name = name, barcode = null, quantity = qty, minQuantity = 0, location = "PANTRY", imageUrl = null,
        batches = expiry?.let { listOf(Batch(id = "b$id", quantity = qty, expiryDate = it)) }
    )

    @Test
    fun bestMatch_longestAliasWins() {
        assertEquals("tomato_passata", IngredientCatalog.bestMatch("Polpa de tomate")!!.id)
        assertEquals("tomato", IngredientCatalog.bestMatch("Tomate cherry")!!.id)
        assertFalse(IngredientCatalog.matches(IngredientCatalog.byId("tomato")!!, "Polpa de tomate"))
        assertNull(IngredientCatalog.bestMatch("Detergente"))
    }

    @Test
    fun shopping_createsZeroQuantityItemsInLanguage() {
        val planned = plannedShoppingItems(listOf("lentils", "carrot"), emptyList(), "pt")
        assertEquals(listOf("Lentilhas", "Cenoura"), planned.map { it.name })
        assertTrue(planned.all { it.quantity == 0 && it.isOutOfStock && it.batches == null })
        assertEquals("FRIDGE", planned[1].location)
        assertEquals("fresh_food", planned[1].category)
    }

    @Test
    fun shopping_skipsExistingRepeatsAndUnknown() {
        val stock = listOf(item("Lentilhas", qty = 0))
        val planned = plannedShoppingItems(listOf("lentils", "carrot", "carrot", "nope"), stock, "en")
        assertEquals(listOf("Carrot"), planned.map { it.name })
        // Second press: the new item now exists, so nothing is added again.
        assertTrue(plannedShoppingItems(listOf("carrot"), stock + planned, "en").isEmpty())
    }

    @Test
    fun query_matchesNameOrIngredientInEitherLanguage() {
        val soup = StarterRecipes.ALL.first { it.id == "lentil_soup" }
        assertTrue(soup.matchesQuery(""))
        assertTrue(soup.matchesQuery("sopa"))
        assertTrue(soup.matchesQuery("cenoura"))
        assertTrue(soup.matchesQuery("Lentil"))
        assertFalse(soup.matchesQuery("frango"))
    }

    @Test
    fun cookCandidates_soonestUnexpiredItemPerIngredient() {
        val porridge = StarterRecipes.ALL.first { it.id == "porridge" }
        val stock = listOf(
            item("Leite A", expiry = "2026-12-30"),
            item("Leite B", expiry = "2026-12-22"),
            item("Leite velho", expiry = "2026-12-01"),
            item("Aveia"),
            item("Banana", qty = 0)
        )
        val match = RecipeMatcher.match(porridge, stock, today)
        assertEquals(listOf("Aveia", "Leite B"), match.cookCandidates(today).map { it.name }.sorted())
    }

    @Test
    fun toggled_addsAndRemoves() {
        assertEquals(setOf(1, 2), setOf(1).toggled(2))
        assertEquals(setOf(1), setOf(1, 2).toggled(2))
    }
}
