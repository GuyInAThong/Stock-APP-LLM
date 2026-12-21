package com.example.llmstock.data.recipe

import com.example.llmstock.data.model.Item

/**
 * New shopping-list items for [ingredientIds]. The shopping list is every item with `quantity <= minQuantity`, so an
 * ingredient that already has a stock item (at any quantity) is skipped: at 0 it is already on the list, above 0 it is
 * in stock. Unknown ids and repeats are skipped too, so pressing the button twice adds nothing the second time.
 * New items start at quantity 0 with no batches, so they need no expiry date.
 */
fun plannedShoppingItems(ingredientIds: List<String>, stock: List<Item>, language: String): List<Item> =
    ingredientIds.distinct()
        .mapNotNull(IngredientCatalog::byId)
        .filter { ing -> stock.none { IngredientCatalog.matches(ing, it.name) } }
        .map { ing ->
            Item(
                name = ing.localizedName(language),
                barcode = null,
                quantity = 0,
                minQuantity = 0,
                // Rooms are user-defined now; a new shopping-list item starts unassigned.
                location = "",
                imageUrl = null,
                category = ing.category
            )
        }
