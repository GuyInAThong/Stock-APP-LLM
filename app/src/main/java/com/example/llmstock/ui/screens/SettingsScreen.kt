package com.example.llmstock.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.ui.viewmodel.SettingsUiState
import com.example.llmstock.ui.viewmodel.SettingsViewModel
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToFreshness: () -> Unit = {},
    onNavigateToLocations: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            viewModel.importB2CredentialsFromUri(selectedUri, context)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.setExpiryNotifications(true) else viewModel.onNotificationsBlocked()
    }
    // Turning the switch on may need the Android 13+ permission, or notifications may be off in system settings.
    val onToggleNotifications: (Boolean) -> Unit = { enabled ->
        when {
            !enabled -> viewModel.setExpiryNotifications(false)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED ->
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            !NotificationManagerCompat.from(context).areNotificationsEnabled() -> viewModel.onNotificationsBlocked()
            else -> viewModel.setExpiryNotifications(true)
        }
    }

    val resources = LocalResources.current
    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg.text(resources))
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        SettingsContent(
            uiState = uiState,
            onSetLanguage = viewModel::setLanguage,
            onToggleNotifications = onToggleNotifications,
            onOpenFreshness = onNavigateToFreshness,
            onOpenLocations = onNavigateToLocations,
            onKeyIdChange = viewModel::onB2KeyIdChange,
            onAppKeyChange = viewModel::onB2ApplicationKeyChange,
            onBucketIdChange = viewModel::onB2BucketIdChange,
            onSaveCredentials = viewModel::saveB2Credentials,
            onSyncNow = viewModel::syncNow,
            onImportCredentials = {
                importLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
            },
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun SettingsContent(
    uiState: SettingsUiState,
    onSetLanguage: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onOpenFreshness: () -> Unit,
    onOpenLocations: () -> Unit,
    onKeyIdChange: (String) -> Unit,
    onAppKeyChange: (String) -> Unit,
    onBucketIdChange: (String) -> Unit,
    onSaveCredentials: () -> Unit,
    onSyncNow: () -> Unit,
    onImportCredentials: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAppKey by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = uiState.language == "en",
                        onClick = { onSetLanguage("en") },
                        label = { Text(stringResource(R.string.english)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = uiState.language.startsWith("pt"),
                        onClick = { onSetLanguage("pt") },
                        label = { Text(stringResource(R.string.portuguese)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.expiry_warning_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_freshness_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onOpenFreshness, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settings_freshness))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(stringResource(R.string.notifications_toggle), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.notifications_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = uiState.expiryNotifications, onCheckedChange = onToggleNotifications)
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.locations_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.locations_settings_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onOpenLocations, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.locations_title))
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.backblaze_b2_settings),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = uiState.b2KeyId,
                    onValueChange = onKeyIdChange,
                    label = { Text(stringResource(R.string.b2_key_id)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = uiState.b2ApplicationKey,
                    onValueChange = onAppKeyChange,
                    label = { Text(stringResource(R.string.b2_application_key)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (showAppKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showAppKey = !showAppKey }) {
                            Icon(
                                imageVector = if (showAppKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                    }
                )
                OutlinedTextField(
                    value = uiState.b2BucketId,
                    onValueChange = onBucketIdChange,
                    label = { Text(stringResource(R.string.b2_bucket_id)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSaveCredentials, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.save_credentials))
                    }
                    OutlinedButton(
                        onClick = onImportCredentials,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.import_credentials))
                    }
                }
                Text(
                    text = stringResource(R.string.b2_import_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.last_sync),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val lastSyncText = if (uiState.lastSyncTimestamp > 0L) {
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(uiState.lastSyncTimestamp))
                } else {
                    stringResource(R.string.never_synced)
                }
                Text(text = lastSyncText, style = MaterialTheme.typography.bodyMedium)
                if (uiState.lastSyncStatus.isNotBlank()) {
                    Text(
                        text = uiState.lastSyncStatus.let { status ->
                            when {
                                status.startsWith("OK:") -> stringResource(R.string.sync_done, status.drop(3).toIntOrNull() ?: 0)
                                status.startsWith("ERR:") -> stringResource(R.string.sync_failed, status.drop(4))
                                else -> status
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = stringResource(R.string.auto_sync_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onSyncNow,
                    enabled = !uiState.isSyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.syncing))
                    } else {
                        Icon(Icons.Default.CloudSync, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.sync_now))
                    }
                }
            }
        }

    }
}

