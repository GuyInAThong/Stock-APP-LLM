package com.example.llmstock.data.recipe

import com.example.llmstock.data.model.Location
import com.example.llmstock.data.model.Location.FRIDGE
import com.example.llmstock.data.recipe.Allergen.CELERY
import com.example.llmstock.data.recipe.Allergen.EGGS
import com.example.llmstock.data.recipe.Allergen.FISH
import com.example.llmstock.data.recipe.Allergen.GLUTEN
import com.example.llmstock.data.recipe.Allergen.MILK
import com.example.llmstock.data.recipe.AnimalSource.DAIRY_EGG
import com.example.llmstock.data.recipe.AnimalSource.MEAT
import java.text.Normalizer

/**
 * Canonical ingredients with EN/PT aliases. Aliases list singular and plural forms explicitly instead of guessing
 * plurals. A stock item belongs to the ingredient whose alias it contains as whole words; the longest alias wins, so
 * "Polpa de tomate" is passata, not tomato. Still only a hint ("Chocolate de leite" reads as milk), which is why the
 * Cook UI shows the matched stock item. [Ingredient.category]/[Ingredient.location] only seed new shopping-list items.
 */
object IngredientCatalog {
    private const val DAIRY = "dairy_chilled"
    private const val FRESH = "fresh_food"
    private const val CANNED = "canned_packaged"
    private const val COOKING = "cooking"

    private fun ing(
        id: String, en: String, pt: String, aliases: List<String>,
        allergens: Set<Allergen> = emptySet(), animal: AnimalSource = AnimalSource.NONE, staple: Boolean = false,
        category: String = "pantry", location: Location = Location.PANTRY
    ) = Ingredient(id, en, pt, aliases, allergens, animal, staple, category, location)

    val ALL: List<Ingredient> = listOf(
        ing("egg", "Egg", "Ovo", listOf("egg", "eggs", "ovo", "ovos"), setOf(EGGS), DAIRY_EGG, category = DAIRY, location = FRIDGE),
        ing("milk", "Milk", "Leite", listOf("milk", "leite"), setOf(MILK), DAIRY_EGG, category = DAIRY, location = FRIDGE),
        ing("butter", "Butter", "Manteiga", listOf("butter", "manteiga"), setOf(MILK), DAIRY_EGG, category = DAIRY, location = FRIDGE),
        ing("cheese", "Cheese", "Queijo", listOf("cheese", "queijo", "mozzarella", "parmesan", "parmesao"), setOf(MILK), DAIRY_EGG, category = DAIRY, location = FRIDGE),
        ing("yogurt", "Yogurt", "Iogurte", listOf("yogurt", "yoghurt", "iogurte", "iogurtes"), setOf(MILK), DAIRY_EGG, category = DAIRY, location = FRIDGE),
        ing("flour", "Wheat flour", "Farinha de trigo", listOf("flour", "farinha"), setOf(GLUTEN), category = COOKING),
        ing("bread", "Bread", "Pão", listOf("bread", "pao", "paes"), setOf(GLUTEN)),
        ing("pasta", "Pasta", "Massa", listOf("pasta", "spaghetti", "esparguete", "massa", "penne", "macarrao"), setOf(GLUTEN)),
        ing("rice", "Rice", "Arroz", listOf("rice", "arroz")),
        ing("oats", "Oats", "Aveia", listOf("oats", "oat", "aveia"), setOf(GLUTEN)),
        ing("chicken", "Chicken", "Frango", listOf("chicken", "frango", "galinha"), animal = MEAT, category = FRESH, location = FRIDGE),
        ing("minced_beef", "Minced beef", "Carne picada", listOf("minced beef", "ground beef", "carne picada"), animal = MEAT, category = FRESH, location = FRIDGE),
        ing("tuna", "Canned tuna", "Atum", listOf("tuna", "atum"), setOf(FISH), AnimalSource.FISH, category = CANNED),
        ing("chickpeas", "Chickpeas", "Grão-de-bico", listOf("chickpeas", "chickpea", "grao de bico"), category = CANNED),
        ing("beans", "Beans", "Feijão", listOf("beans", "feijao"), category = CANNED),
        ing("lentils", "Lentils", "Lentilhas", listOf("lentils", "lentil", "lentilhas", "lentilha")),
        ing("tomato", "Tomato", "Tomate", listOf("tomato", "tomatoes", "tomate", "tomates"), category = FRESH),
        ing("tomato_passata", "Tomato passata", "Polpa de tomate", listOf("passata", "polpa de tomate", "tomate pelado", "chopped tomatoes"), category = CANNED),
        ing("onion", "Onion", "Cebola", listOf("onion", "onions", "cebola", "cebolas"), category = FRESH),
        ing("garlic", "Garlic", "Alho", listOf("garlic", "alho"), category = FRESH),
        ing("potato", "Potato", "Batata", listOf("potato", "potatoes", "batata", "batatas"), category = FRESH),
        ing("carrot", "Carrot", "Cenoura", listOf("carrot", "carrots", "cenoura", "cenouras"), category = FRESH, location = FRIDGE),
        ing("celery", "Celery", "Aipo", listOf("celery", "aipo"), setOf(CELERY), category = FRESH, location = FRIDGE),
        ing("spinach", "Spinach", "Espinafres", listOf("spinach", "espinafre", "espinafres"), category = FRESH, location = FRIDGE),
        ing("banana", "Banana", "Banana", listOf("banana", "bananas"), category = FRESH),
        ing("lemon", "Lemon", "Limão", listOf("lemon", "lemons", "limao", "limoes"), category = FRESH),
        ing("olive_oil", "Olive oil", "Azeite", listOf("olive oil", "azeite"), staple = true, category = COOKING),
        ing("salt", "Salt", "Sal", listOf("salt", "sal"), staple = true, category = COOKING),
        ing("pepper", "Black pepper", "Pimenta preta", listOf("pepper", "pimenta"), staple = true, category = COOKING),
        ing("sugar", "Sugar", "Açúcar", listOf("sugar", "acucar"), staple = true, category = COOKING),
        ing("honey", "Honey", "Mel", listOf("honey", "mel"))
    )

    private val BY_ID = ALL.associateBy { it.id }

    fun byId(id: String): Ingredient? = BY_ID[id]

    /** Lowercase, accents stripped, punctuation turned into spaces, whitespace collapsed. */
    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** Length of [ingredient]'s longest alias found in [itemName] as whole words, or 0 when none is. */
    private fun matchLength(ingredient: Ingredient, itemName: String): Int {
        val name = " ${normalize(itemName)} "
        return ingredient.aliases.map(::normalize)
            .filter { it.isNotEmpty() && name.contains(" $it ") }
            .maxOfOrNull { it.length } ?: 0
    }

    /** The ingredient [itemName] stands for: longest matching alias wins, ties go to catalog order. Null if none. */
    fun bestMatch(itemName: String): Ingredient? {
        var best: Ingredient? = null
        var bestLength = 0
        ALL.forEach { ing ->
            val len = matchLength(ing, itemName)
            if (len > bestLength) { best = ing; bestLength = len }
        }
        return best
    }

    fun matches(ingredient: Ingredient, itemName: String): Boolean = bestMatch(itemName)?.id == ingredient.id
}
