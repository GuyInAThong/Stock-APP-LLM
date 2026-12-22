package com.example.llmstock

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.ui.navigation.AppNavigation
import com.example.llmstock.ui.theme.LLMStockTheme
import com.example.llmstock.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsManager: SettingsManager

    private var appliedLanguage = "en"

    // The language is applied to the whole Activity so dialogs and menus, which open their own windows, get it too.
    override fun attachBaseContext(newBase: Context) {
        appliedLanguage = runBlocking { SettingsManager(newBase.applicationContext ?: newBase).languageFlow.first() }
        super.attachBaseContext(LocaleHelper.createLocalizedContext(newBase, appliedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            settingsManager.languageFlow.collect { if (it != appliedLanguage) recreate() }
        }
        setContent {
            LLMStockTheme {
                AppNavigation()
            }
        }
    }
}
