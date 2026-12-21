package com.example.llmstock.data.recipe

import com.example.llmstock.data.recipe.RecipeUnit.G
import com.example.llmstock.data.recipe.RecipeUnit.ML
import com.example.llmstock.data.recipe.RecipeUnit.PIECE
import com.example.llmstock.data.recipe.RecipeUnit.PINCH
import com.example.llmstock.data.recipe.RecipeUnit.TBSP
import com.example.llmstock.data.recipe.RecipeUnit.TO_TASTE

/**
 * Bundled starter recipes. Basic home-cooking methods written for this app, not copied from any book, site or app.
 * Not reviewed by a cook or for nutrition; amounts are a starting point.
 */
object StarterRecipes {
    const val SOURCE = "LLM-Stock starter set (written for this app)"

    private fun i(id: String, amount: Double? = null, unit: RecipeUnit = TO_TASTE, optional: Boolean = false) =
        RecipeIngredient(id, amount, unit, optional)

    val ALL: List<Recipe> = listOf(
        Recipe(
            "omelette", "Cheese omelette", "Omelete de queijo", 10, 1,
            listOf(i("egg", 2.0, PIECE), i("cheese", 30.0, G), i("butter", 10.0, G), i("salt", 1.0, PINCH), i("spinach", 30.0, G, optional = true)),
            listOf("Beat the eggs with the salt.", "Melt the butter in a pan over medium heat.", "Pour in the eggs, add the cheese (and spinach) and fold when set."),
            listOf("Bata os ovos com o sal.", "Derreta a manteiga numa frigideira em lume médio.", "Junte os ovos, o queijo (e os espinafres) e dobre quando estiver firme."),
            SOURCE
        ),
        Recipe(
            "tomato_pasta", "Tomato pasta", "Massa com tomate", 20, 2,
            listOf(i("pasta", 200.0, G), i("tomato_passata", 400.0, G), i("onion", 1.0, PIECE), i("garlic", 2.0, PIECE), i("olive_oil", 2.0, TBSP), i("salt"), i("cheese", 30.0, G, optional = true)),
            listOf("Cook the pasta in salted water.", "Soften the chopped onion and garlic in the oil.", "Add the passata, simmer 10 minutes and mix with the pasta."),
            listOf("Coza a massa em água com sal.", "Aloure a cebola e o alho picados no azeite.", "Junte a polpa, deixe ferver 10 minutos e misture com a massa."),
            SOURCE
        ),
        Recipe(
            "tuna_rice", "Tuna rice", "Arroz de atum", 25, 2,
            listOf(i("rice", 150.0, G), i("tuna", 1.0, PIECE), i("onion", 1.0, PIECE), i("tomato", 1.0, PIECE), i("olive_oil", 1.0, TBSP), i("salt")),
            listOf("Soften the chopped onion and tomato in the oil.", "Add the rice and twice its volume of water with salt.", "Cook covered for 15 minutes, then stir in the drained tuna."),
            listOf("Aloure a cebola e o tomate picados no azeite.", "Junte o arroz e o dobro do volume de água com sal.", "Coza tapado 15 minutos e envolva o atum escorrido."),
            SOURCE
        ),
        Recipe(
            "chickpea_spinach", "Chickpeas with spinach", "Grão com espinafres", 15, 2,
            listOf(i("chickpeas", 400.0, G), i("spinach", 150.0, G), i("garlic", 2.0, PIECE), i("olive_oil", 2.0, TBSP), i("salt"), i("lemon", 1.0, PIECE, optional = true)),
            listOf("Fry the sliced garlic in the oil.", "Add the drained chickpeas and warm through.", "Stir in the spinach until wilted; season, add lemon juice if you like."),
            listOf("Frite o alho laminado no azeite.", "Junte o grão escorrido e aqueça.", "Envolva os espinafres até murcharem; tempere e junte sumo de limão se quiser."),
            SOURCE
        ),
        Recipe(
            "chicken_potatoes", "Roast chicken and potatoes", "Frango assado com batatas", 60, 4,
            listOf(i("chicken", 800.0, G), i("potato", 4.0, PIECE), i("garlic", 3.0, PIECE), i("lemon", 1.0, PIECE), i("olive_oil", 3.0, TBSP), i("salt"), i("pepper")),
            listOf("Heat the oven to 200 °C.", "Toss the chicken and quartered potatoes with oil, garlic, lemon, salt and pepper.", "Roast about 50 minutes until the chicken is cooked through."),
            listOf("Aqueça o forno a 200 °C.", "Envolva o frango e as batatas em quartos com azeite, alho, limão, sal e pimenta.", "Asse cerca de 50 minutos até o frango estar bem cozinhado."),
            SOURCE
        ),
        Recipe(
            "porridge", "Banana porridge", "Papas de aveia com banana", 10, 1,
            listOf(i("oats", 50.0, G), i("milk", 250.0, ML), i("banana", 1.0, PIECE), i("honey", 1.0, TBSP, optional = true)),
            listOf("Simmer the oats in the milk for 5 minutes, stirring.", "Top with sliced banana (and honey)."),
            listOf("Coza a aveia no leite 5 minutos, mexendo.", "Sirva com banana às rodelas (e mel)."),
            SOURCE
        ),
        Recipe(
            "lentil_soup", "Lentil soup", "Sopa de lentilhas", 35, 4,
            listOf(i("lentils", 200.0, G), i("onion", 1.0, PIECE), i("carrot", 2.0, PIECE), i("celery", 1.0, PIECE, optional = true), i("tomato_passata", 200.0, G), i("olive_oil", 2.0, TBSP), i("salt")),
            listOf("Soften the chopped onion, carrot (and celery) in the oil.", "Add the rinsed lentils, passata and 1 litre of water.", "Simmer 25 minutes, season and blend if you like."),
            listOf("Aloure a cebola, a cenoura (e o aipo) picados no azeite.", "Junte as lentilhas lavadas, a polpa e 1 litro de água.", "Coza 25 minutos, tempere e triture se quiser."),
            SOURCE
        )
    )
}
