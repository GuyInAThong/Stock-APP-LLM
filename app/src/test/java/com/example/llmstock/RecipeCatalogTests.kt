package com.example.llmstock

import com.example.llmstock.data.recipe.Dimension
import com.example.llmstock.data.recipe.IngredientCatalog
import com.example.llmstock.data.recipe.NormalizedAmount
import com.example.llmstock.data.recipe.RecipeUnit
import com.example.llmstock.data.recipe.StarterRecipes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeCatalogTests {

    @Test
    fun everyRecipeIngredientExists() {
        // Allergen filtering relies on this: an unknown id would carry no allergen data.
        StarterRecipes.ALL.flatMap { r -> r.ingredients.map { r.id to it.ingredientId } }.forEach { (recipe, id) ->
            assertNotNull("$recipe uses unknown ingredient $id", IngredientCatalog.byId(id))
        }
    }

    @Test
    fun idsAreUnique_andRecipesAreComplete() {
        assertEquals(IngredientCatalog.ALL.size, IngredientCatalog.ALL.map { it.id }.toSet().size)
        assertEquals(StarterRecipes.ALL.size, StarterRecipes.ALL.map { it.id }.toSet().size)
        StarterRecipes.ALL.forEach {
            assertEquals("${it.id} EN/PT step count", it.stepsEn.size, it.stepsPt.size)
            assertTrue(it.stepsEn.isNotEmpty())
            assertTrue(it.source.isNotBlank())
            assertTrue(it.minutes > 0 && it.servings > 0)
        }
    }

    @Test
    fun normalize_stripsAccentsAndPunctuation() {
        assertEquals("grao de bico", IngredientCatalog.normalize("  Grão-de-Bico! "))
        assertEquals("acucar", IngredientCatalog.normalize("Açúcar"))
    }

    @Test
    fun matches_wholeWordsInEitherLanguage() {
        val milk = IngredientCatalog.byId("milk")!!
        assertTrue(IngredientCatalog.matches(milk, "Leite meio-gordo"))
        assertTrue(IngredientCatalog.matches(milk, "Semi-skimmed MILK 1L"))
        assertFalse(IngredientCatalog.matches(milk, "Milkshake"))
        assertTrue(IngredientCatalog.matches(IngredientCatalog.byId("chickpeas")!!, "Grão-de-bico cozido"))
        assertTrue(IngredientCatalog.matches(IngredientCatalog.byId("bread")!!, "Pão de forma"))
    }

    @Test
    fun bestMatch_blockersPreventFalsePositivesOnFlavouredSnacks() {
        // Reported bug: "Milk Mouse" candy was read as milk, "Cashew-Peanut-Mix Honey & Salt" as honey and salt.
        assertNull(IngredientCatalog.bestMatch("Milk Mouse"))
        assertNull(IngredientCatalog.bestMatch("Cashew-Peanut-Mix Honey & Salt"))
        assertFalse(IngredientCatalog.matches(IngredientCatalog.byId("milk")!!, "Milk Mouse"))
        assertFalse(IngredientCatalog.matches(IngredientCatalog.byId("honey")!!, "Cashew-Peanut-Mix Honey & Salt"))
        assertFalse(IngredientCatalog.matches(IngredientCatalog.byId("salt")!!, "Cashew-Peanut-Mix Honey & Salt"))
        // Real milk, honey and salt still match without any blocker words present.
        assertTrue(IngredientCatalog.matches(IngredientCatalog.byId("milk")!!, "Whole milk"))
        assertTrue(IngredientCatalog.matches(IngredientCatalog.byId("honey")!!, "Mel de abelha"))
        assertTrue(IngredientCatalog.matches(IngredientCatalog.byId("salt")!!, "Sal fino"))
        // Other common flavoured/nut-mix false positives.
        assertNull(IngredientCatalog.bestMatch("Milk chocolate bar"))
        assertNull(IngredientCatalog.bestMatch("Peanut butter cookies"))
        assertNull(IngredientCatalog.bestMatch("Honey roasted almonds"))
        assertNull(IngredientCatalog.bestMatch("Sugar free gum"))
    }

    @Test
    fun units_convertMetricOnly() {
        assertEquals(NormalizedAmount(1500.0, Dimension.MASS), NormalizedAmount.of(1.5, RecipeUnit.KG))
        assertEquals(NormalizedAmount(250.0, Dimension.VOLUME), NormalizedAmount.of(0.25, RecipeUnit.L))
        assertNull(NormalizedAmount.of(1.0, RecipeUnit.CUP))
        assertNull(NormalizedAmount.of(2.0, RecipeUnit.TBSP))
        assertNull(NormalizedAmount.of(null, RecipeUnit.G))
        assertNull(NormalizedAmount.of(-1.0, RecipeUnit.G))
    }

    @Test
    fun amounts_addOnlyWithinADimension() {
        val g = NormalizedAmount.of(200.0, RecipeUnit.G)!!
        assertEquals(1200.0, (g + NormalizedAmount.of(1.0, RecipeUnit.KG)!!)!!.value, 0.0)
        assertNull(g + NormalizedAmount.of(200.0, RecipeUnit.ML)!!)
    }
}
