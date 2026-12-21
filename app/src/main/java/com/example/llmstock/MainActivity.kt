package com.example.llmstock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.ui.navigation.AppNavigation
import com.example.llmstock.ui.theme.LLMStockTheme
import com.example.llmstock.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsManager: SettingsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val language by settingsManager.languageFlow.collectAsStateWithLifecycle(initialValue = "en")
            val baseContext = LocalContext.current
            val localizedContext = remember(language, baseContext) {
                try {
                    LocaleHelper.createLocalizedContext(baseContext, language)
                } catch (e: Exception) {
                    baseContext
                }
            }

            key(language) {
                CompositionLocalProvider(
                    LocalConfiguration provides localizedContext.resources.configuration,
                    LocalResources provides localizedContext.resources
                ) {
                    LLMStockTheme {
                        AppNavigation()
                    }
                }
            }
        }
    }
}

