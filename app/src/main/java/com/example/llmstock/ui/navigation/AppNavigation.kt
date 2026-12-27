package com.example.llmstock.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.llmstock.R
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.ui.screens.BarcodeScannerScreen
import com.example.llmstock.ui.screens.CookPreferencesScreen
import com.example.llmstock.ui.screens.CookScreen
import com.example.llmstock.ui.screens.RecipeDetailScreen
import com.example.llmstock.ui.screens.FreshnessScreen
import com.example.llmstock.ui.screens.HomeScreen
import com.example.llmstock.ui.screens.ItemEditScreen
import com.example.llmstock.ui.screens.LocationItemsScreen
import com.example.llmstock.ui.screens.LocationsScreen
import com.example.llmstock.ui.screens.SettingsScreen
import com.example.llmstock.ui.screens.VoiceAddScreen

object Routes {
    const val HOME = "home"
    const val LOCATION = "location/{location}?category={category}"
    const val OUT_OF_STOCK = "location/OUT_OF_STOCK"
    /** Reuses the list screen (search, filters, item buttons) with the "use soon" filter already on. */
    const val USE_SOON = "location/USE_SOON"
    /** Virtual location for items without a valid room. Never stored in DB; uses UNDETERMINED sentinel id. */
    const val UNDETERMINED = "location/UNDETERMINED"
    const val ITEM_NEW = "item/new?location={location}&barcode={barcode}"
    const val ITEM_EDIT = "item/{itemId}"
    const val SETTINGS = "settings"
    const val FRESHNESS = "settings/freshness"
    const val LOCATIONS = "settings/locations"
    const val VOICE_ADD = "voice"
    const val SCANNER = "scanner"
    const val STOCK_SCANNER = "scanner?stock=true"
    const val COOK = "cook"
    const val RECIPE = "cook/recipe/{recipeId}"
    const val COOK_PREFERENCES = "cook/preferences"

    fun location(location: LocationEntity, category: String? = null) = "location/${location.id}" + (category?.let { "?category=${Uri.encode(it)}" } ?: "")
    fun itemNew(location: LocationEntity? = null, barcode: String? = null): String {
        val locPart = location?.id.orEmpty()
        val barcodePart = Uri.encode(barcode.orEmpty())
        return "item/new?location=$locPart&barcode=$barcodePart"
    }
    fun itemEdit(itemId: String) = "item/$itemId"
    fun recipe(recipeId: String) = "cook/recipe/${Uri.encode(recipeId)}"
}

private const val SCANNED_BARCODE_KEY = "scanned_barcode"

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isShoppingList = currentRoute == Routes.LOCATION &&
        backStackEntry?.arguments?.getString("location").equals("OUT_OF_STOCK", ignoreCase = true)
    // Only the bulk stock scanner is a tab; the single-scan flow (stock=false) returns a barcode to the caller.
    val isScanner = currentRoute?.startsWith(Routes.SCANNER) == true &&
        backStackEntry?.arguments?.getBoolean("stock") == true
    val showBottomBar = currentRoute == Routes.HOME ||
        currentRoute == Routes.COOK ||
        isShoppingList ||
        isScanner

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text(stringResource(R.string.stock)) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.COOK,
                        onClick = {
                            navController.navigate(Routes.COOK) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                        label = { Text(stringResource(R.string.cook)) }
                    )
                    NavigationBarItem(
                        selected = isShoppingList,
                        onClick = {
                            navController.navigate(Routes.OUT_OF_STOCK) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) },
                        label = { Text(stringResource(R.string.shopping_list)) }
                    )
                    NavigationBarItem(
                        selected = isScanner,
                        onClick = {
                            navController.navigate(Routes.STOCK_SCANNER) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
                        label = { Text(stringResource(R.string.scanner)) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            AppNavHost(navController)
        }
    }
}

@Composable
private fun AppNavHost(navController: androidx.navigation.NavHostController) {
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onNavigateToLocation = { loc -> navController.navigate(Routes.location(loc)) },
                onNavigateToUndetermined = { navController.navigate(Routes.UNDETERMINED) },
                onNavigateToAddItem = { loc, barcode ->
                    navController.navigate(Routes.itemNew(loc, barcode))
                },
                onNavigateToEditItem = { id -> navController.navigate(Routes.itemEdit(id)) },
                onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                onNavigateToUseSoon = { navController.navigate(Routes.USE_SOON) },
                onNavigateToVoiceAdd = { navController.navigate(Routes.VOICE_ADD) }
            )
        }

        composable(Routes.VOICE_ADD) {
            VoiceAddScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.LOCATION,
            arguments = listOf(
                navArgument("location") { type = NavType.StringType },
                navArgument("category") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) {
            LocationItemsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEditItem = { id -> navController.navigate(Routes.itemEdit(id)) },
                onNavigateToAddItem = { loc -> navController.navigate(Routes.itemNew(loc, null)) },
                onNavigateToCategory = { key ->
                    val locId = navController.currentBackStackEntry?.arguments?.getString("location").orEmpty()
                    if (locId.isNotBlank()) {
                        navController.navigate("location/$locId?category=${Uri.encode(key)}")
                    }
                },
                onNavigateToCategories = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.ITEM_NEW,
            arguments = listOf(
                navArgument("location") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("barcode") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val scannedBarcode by backStackEntry.savedStateHandle
                .getStateFlow<String?>(SCANNED_BARCODE_KEY, null)
                .collectAsStateWithLifecycle()

            ItemEditScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToScanner = { navController.navigate(Routes.SCANNER) },
                scannedBarcode = scannedBarcode,
                onScannedBarcodeConsumed = {
                    backStackEntry.savedStateHandle[SCANNED_BARCODE_KEY] = null
                }
            )
        }

        composable(
            route = Routes.ITEM_EDIT,
            arguments = listOf(navArgument("itemId") { type = NavType.StringType })
        ) { backStackEntry ->
            val scannedBarcode by backStackEntry.savedStateHandle
                .getStateFlow<String?>(SCANNED_BARCODE_KEY, null)
                .collectAsStateWithLifecycle()

            ItemEditScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToScanner = { navController.navigate(Routes.SCANNER) },
                scannedBarcode = scannedBarcode,
                onScannedBarcodeConsumed = {
                    backStackEntry.savedStateHandle[SCANNED_BARCODE_KEY] = null
                }
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToFreshness = { navController.navigate(Routes.FRESHNESS) },
                onNavigateToLocations = { navController.navigate(Routes.LOCATIONS) }
            )
        }

        composable(Routes.FRESHNESS) {
            FreshnessScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(Routes.LOCATIONS) {
            LocationsScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(
            route = "${Routes.SCANNER}?stock={stock}",
            arguments = listOf(
                navArgument("stock") { type = NavType.BoolType; defaultValue = false }
            )
        ) { entry ->
            val adjustStock = entry.arguments?.getBoolean("stock") == true
            BarcodeScannerScreen(
                adjustStock = adjustStock,
                onBarcodeDetected = { barcode ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set(SCANNED_BARCODE_KEY, barcode)
                    navController.popBackStack()
                },
                onUnknownBarcode = { barcode ->
                    navController.popBackStack()
                    navController.navigate(Routes.itemNew(barcode = barcode))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.COOK) {
            CookScreen(
                onOpenRecipe = { id -> navController.navigate(Routes.recipe(id)) },
                onOpenPreferences = { navController.navigate(Routes.COOK_PREFERENCES) }
            )
        }

        composable(
            route = Routes.RECIPE,
            arguments = listOf(navArgument("recipeId") { type = NavType.StringType })
        ) {
            RecipeDetailScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(Routes.COOK_PREFERENCES) {
            CookPreferencesScreen(onNavigateBack = { navController.popBackStack() })
        }
    }
}
