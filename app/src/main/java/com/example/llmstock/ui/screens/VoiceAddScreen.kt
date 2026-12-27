package com.example.llmstock.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.ui.viewmodel.UiMessage
import com.example.llmstock.ui.viewmodel.VoiceAddViewModel
import com.example.llmstock.util.SpeechInput

/** Dictate what was bought, then confirm the list before anything is stored. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAddScreen(
    onNavigateBack: () -> Unit,
    viewModel: VoiceAddViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val language = LocalConfiguration.current.locales[0]?.language ?: "en"

    val speech = remember {
        SpeechInput(
            context = context,
            onResult = viewModel::onSpeechResult,
            onError = { viewModel.onError(UiMessage(SpeechInput.messageFor(it))) },
            onEnd = { viewModel.onListeningChange(false) }
        )
    }
    DisposableEffect(Unit) { onDispose { speech.stop() } }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onListeningChange(true)
            speech.start(language)
        } else {
            viewModel.onError(UiMessage(R.string.voice_permission_needed))
        }
    }

    val resources = LocalResources.current
    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it.text(resources))
            viewModel.clearMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(stringResource(R.string.voice_add_title)) },
                navigationIcon = {
                    IconButton(onClick = { speech.stop(); onNavigateBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        VoiceAddContent(
            uiState = uiState,
            onListen = {
                when {
                    uiState.listening -> speech.finish()
                    !speech.isAvailable -> viewModel.onError(UiMessage(R.string.voice_unavailable))
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED -> {
                        viewModel.onListeningChange(true)
                        speech.start(language)
                    }
                    else -> micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            viewModel = viewModel,
            onSaved = onNavigateBack,
            modifier = Modifier.padding(innerPadding)
        )
    }
}
