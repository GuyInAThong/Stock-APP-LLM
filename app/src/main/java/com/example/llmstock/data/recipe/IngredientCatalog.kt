package com.example.llmstock.data.recipe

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
 * Cook UI shows the matched stock item. [Ingredient.category] only seeds a new shopping-list item's category;
 * the room is left unassigned since rooms are now user-defined.
 */
object IngredientCatalog {
    private const val DAIRY = "dairy_chilled"
    private const val FRESH = "fresh_food"
    private const val CANNED = "canned_packaged"
    private const val COOKING = "cooking"

    private fun ing(
        id: String, en: String, pt: String, aliases: List<String>,
        allergens: Set<Allergen> = emptySet(), animal: AnimalSource = AnimalSource.NONE, staple: Boolean = false,
        category: String = "pantry", blockers: List<String> = emptyList()
    ) = Ingredient(id, en, pt, aliases, allergens, animal, staple, category, blockers)

    // Words that often turn an ingredient alias into a flavour on something else.
    // "Milk mouse" is candy, not milk; "Cashew Honey & Salt" is a nut mix, not honey or salt.
    private val CANDY_WORDS = listOf(
        "candy", "candies", "chocolate", "cookie", "cookies", "biscuit", "biscuits",
        "bar", "bars", "snack", "snacks", "cake", "cakes", "wafer", "wafers",
        "rebucado", "rebucados", "bombom", "bombons", "bolacha", "bolachas",
        "biscoito", "biscoitos", "barra", "barras", "bolo", "bolos", "doce", "doces",
        "mouse", "mousse", "pudding", "pudim"
    )
    private val NUT_MIX_WORDS = listOf(
        "cashew", "peanut", "peanuts", "almond", "almonds", "hazelnut", "hazelnuts",
        "walnut", "walnuts", "pistachio", "pistachios", "nut", "nuts", "trail",
        "caju", "amendoim", "amendoins", "amendoa", "amendoas", "avela", "avelas",
        "noz", "nozes", "pistacio", "pistacios", "mistura", "frutos secos"
    )
    private val NON_FOOD_WORDS = listOf(
        "shampoo", "conditioner", "lotion", "soap", "detergent", "cream",
        "champo", "amaciador", "sabao", "sabonete", "detergente", "creme"
    )

    val ALL: List<Ingredient> = listOf(
        ing("egg", "Egg", "Ovo", listOf("egg", "eggs", "ovo", "ovos"), setOf(EGGS), DAIRY_EGG, category = DAIRY),
        ing("milk", "Milk", "Leite", listOf("milk", "leite"), setOf(MILK), DAIRY_EGG, category = DAIRY,
            blockers = CANDY_WORDS + NON_FOOD_WORDS + listOf("shake", "milkshake", "flavor", "flavour", "flavoured", "flavored", "sabor")),
        ing("butter", "Butter", "Manteiga", listOf("butter", "manteiga"), setOf(MILK), DAIRY_EGG, category = DAIRY,
            // Peanut butter / almond butter are nut spreads, not dairy butter.
            blockers = NUT_MIX_WORDS + CANDY_WORDS),
        ing("cheese", "Cheese", "Queijo", listOf("cheese", "queijo", "mozzarella", "parmesan", "parmesao"), setOf(MILK), DAIRY_EGG, category = DAIRY,
            blockers = listOf("cake", "cakes", "flavor", "flavour", "flavoured", "flavored", "sabor",
                "popcorn", "pipocas", "chips", "doodle", "puff", "puffs", "snack", "snacks")),
        ing("yogurt", "Yogurt", "Iogurte", listOf("yogurt", "yoghurt", "iogurte", "iogurtes"), setOf(MILK), DAIRY_EGG, category = DAIRY,
            blockers = listOf("flavor", "flavour", "flavoured", "flavored", "sabor") + CANDY_WORDS),
        ing("flour", "Wheat flour", "Farinha de trigo", listOf("flour", "farinha"), setOf(GLUTEN), category = COOKING),
        ing("bread", "Bread", "Pão", listOf("bread", "pao", "paes"), setOf(GLUTEN)),
        ing("pasta", "Pasta", "Massa", listOf("pasta", "spaghetti", "esparguete", "massa", "penne", "macarrao"), setOf(GLUTEN)),
        ing("rice", "Rice", "Arroz", listOf("rice", "arroz")),
        ing("oats", "Oats", "Aveia", listOf("oats", "oat", "aveia"), setOf(GLUTEN)),
        ing("chicken", "Chicken", "Frango", listOf("chicken", "frango", "galinha"), animal = MEAT, category = FRESH),
        ing("minced_beef", "Minced beef", "Carne picada", listOf("minced beef", "ground beef", "carne picada"), animal = MEAT, category = FRESH),
        ing("tuna", "Canned tuna", "Atum", listOf("tuna", "atum"), setOf(FISH), AnimalSource.FISH, category = CANNED),
        ing("chickpeas", "Chickpeas", "Grão-de-bico", listOf("chickpeas", "chickpea", "grao de bico"), category = CANNED),
        ing("beans", "Beans", "Feijão", listOf("beans", "feijao"), category = CANNED),
        ing("lentils", "Lentils", "Lentilhas", listOf("lentils", "lentil", "lentilhas", "lentilha")),
        ing("tomato", "Tomato", "Tomate", listOf("tomato", "tomatoes", "tomate", "tomates"), category = FRESH),
        ing("tomato_passata", "Tomato passata", "Polpa de tomate", listOf("passata", "polpa de tomate", "tomate pelado", "chopped tomatoes"), category = CANNED),
        ing("onion", "Onion", "Cebola", listOf("onion", "onions", "cebola", "cebolas"), category = FRESH),
        ing("garlic", "Garlic", "Alho", listOf("garlic", "alho"), category = FRESH),
        ing("potato", "Potato", "Batata", listOf("potato", "potatoes", "batata", "batatas"), category = FRESH),
        ing("carrot", "Carrot", "Cenoura", listOf("carrot", "carrots", "cenoura", "cenouras"), category = FRESH),
        ing("celery", "Celery", "Aipo", listOf("celery", "aipo"), setOf(CELERY), category = FRESH),
        ing("spinach", "Spinach", "Espinafres", listOf("spinach", "espinafre", "espinafres"), category = FRESH),
        ing("banana", "Banana", "Banana", listOf("banana", "bananas"), category = FRESH),
        ing("lemon", "Lemon", "Limão", listOf("lemon", "lemons", "limao", "limoes"), category = FRESH),
        ing("olive_oil", "Olive oil", "Azeite", listOf("olive oil", "azeite"), staple = true, category = COOKING),
        ing("salt", "Salt", "Sal", listOf("salt", "sal"), staple = true, category = COOKING,
            // Salted nut mixes, salted caramel candy, bath salts, etc. are not the cooking staple.
            blockers = NUT_MIX_WORDS + CANDY_WORDS + listOf("bath", "epsom", "banho")),
        ing("pepper", "Black pepper", "Pimenta preta", listOf("pepper", "pimenta"), staple = true, category = COOKING),
        ing("sugar", "Sugar", "Açúcar", listOf("sugar", "acucar"), staple = true, category = COOKING,
            blockers = CANDY_WORDS + listOf("free", "less", "sem", "zero")),
        ing("honey", "Honey", "Mel", listOf("honey", "mel"),
            // A honey-flavoured nut mix or candy is not actual honey.
            blockers = NUT_MIX_WORDS + CANDY_WORDS + listOf("flavor", "flavour", "flavoured", "flavored", "sabor"))
    )

    private val BY_ID = ALL.associateBy { it.id }
    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")

    private data class IndexedIngredient(
        val ingredient: Ingredient,
        val paddedAliases: List<Pair<String, Int>>,
        val paddedBlockers: List<String>
    )

    private val INDEXED: List<IndexedIngredient> by lazy {
        ALL.map { ing ->
            val aliases = ing.aliases.map(::normalize)
                .filter { it.isNotEmpty() }
                .map { " $it " to it.length }
            val blockers = ing.blockers.map(::normalize)
                .filter { it.isNotEmpty() }
                .map { " $it " }
                .distinct()
            IndexedIngredient(ing, aliases, blockers)
        }
    }

    fun byId(id: String): Ingredient? = BY_ID[id]

    /** Lowercase, accents stripped, punctuation turned into spaces, whitespace collapsed. */
    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .replace(NON_ALNUM, " ")
            .trim()

    /**
     * The ingredient [itemName] stands for: longest matching alias wins, ties go to catalog order. Null if none.
     * An ingredient whose alias matches but one of its [Ingredient.blockers] is also present as a whole word is
     * skipped entirely — e.g. "milk" matches "Milk Mouse" candy, but "mouse" blocks it, so milk is not the answer.
     */
    fun bestMatch(itemName: String): Ingredient? {
        val name = " ${normalize(itemName)} "
        var best: Ingredient? = null
        var bestLength = 0
        for (entry in INDEXED) {
            if (entry.paddedBlockers.any { name.contains(it) }) continue
            var maxLen = 0
            for ((padded, len) in entry.paddedAliases) {
                if (len > maxLen && name.contains(padded)) {
                    maxLen = len
                }
            }
            if (maxLen > bestLength) {
                best = entry.ingredient
                bestLength = maxLen
            }
        }
        return best
    }

    fun matches(ingredient: Ingredient, itemName: String): Boolean = bestMatch(itemName)?.id == ingredient.id
}
