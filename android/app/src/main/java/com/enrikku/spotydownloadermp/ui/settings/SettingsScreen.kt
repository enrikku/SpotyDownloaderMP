package com.enrikku.spotydownloadermp.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.data.settings.AppSettings
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.ui.components.CredentialsForm
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree(), viewModel::onFolderChosen)

    SettingsContent(
        state = state,
        onClientIdChange = viewModel::onClientIdChange,
        onClientSecretChange = viewModel::onClientSecretChange,
        onSaveCredentials = viewModel::saveCredentials,
        onClearCredentials = viewModel::clearCredentials,
        onPickFolder = { folderPicker.launch(null) },
        onResetFolder = viewModel::resetFolder,
        onParallelChange = viewModel::onParallelDownloadsChange,
        onParallelChangeFinished = viewModel::onParallelDownloadsChangeFinished,
        onFormatChange = viewModel::onFormatChange,
        onUpdateYtDlp = viewModel::updateYtDlp,
        onMessageShown = viewModel::onMessageShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onClientIdChange: (String) -> Unit,
    onClientSecretChange: (String) -> Unit,
    onSaveCredentials: () -> Unit,
    onClearCredentials: () -> Unit,
    onPickFolder: () -> Unit,
    onResetFolder: () -> Unit,
    onParallelChange: (Int) -> Unit,
    onParallelChangeFinished: () -> Unit,
    onFormatChange: (AudioFormat) -> Unit,
    onUpdateYtDlp: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { TopAppBar(title = { Text("Ajustes") }) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            SectionTitle("Spotify")
            Column(Modifier.padding(horizontal = 16.dp)) {
                CredentialsForm(
                    clientId = state.clientId,
                    clientSecret = state.clientSecret,
                    onClientIdChange = onClientIdChange,
                    onClientSecretChange = onClientSecretChange,
                    secretPlaceholder = if (state.hasSavedCredentials) "Guardado (escribe uno nuevo para cambiarlo)" else null,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.hasSavedCredentials) TextButton(onClick = onClearCredentials) { Text("Borrar") }
                    FilledTonalButton(
                        onClick = onSaveCredentials,
                        enabled = !state.isSavingCredentials && state.clientSecret.isNotBlank(),
                    ) {
                        if (state.isSavingCredentials) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Guardar credenciales")
                        }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(top = 16.dp))
            SectionTitle("Descargas")
            ListItem(
                onClick = onPickFolder,
                leadingContent = { Icon(painterResource(R.drawable.ic_folder_open), contentDescription = null) },
                supportingContent = { Text(state.folderLabel) },
                trailingContent = if (state.usesCustomFolder) {
                    { TextButton(onClick = onResetFolder) { Text("Restablecer") } }
                } else null,
            ) { Text("Carpeta de descargas") }

            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Descargas simultáneas", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(state.parallelDownloads.toString(), style = MaterialTheme.typography.titleMedium)
                }
                val sliderState = remember {
                    SliderState(
                        state.parallelDownloads.toFloat(),
                        AppSettings.MAX_PARALLEL_DOWNLOADS - AppSettings.MIN_PARALLEL_DOWNLOADS - 1,
                        AppSettings.MIN_PARALLEL_DOWNLOADS.toFloat()..AppSettings.MAX_PARALLEL_DOWNLOADS.toFloat(),
                    )
                }
                // Los ajustes se cargan después de crear el estado
                LaunchedEffect(state.parallelDownloads) { sliderState.value = state.parallelDownloads.toFloat() }
                Slider(
                    state = sliderState,
                    onValueChange = {
                        sliderState.value = it
                        onParallelChange(it.roundToInt())
                    },
                    onValueChangeFinished = onParallelChangeFinished,
                )
                Text(
                    "Más es más rápido, pero YouTube puede empezar a bloquear si te pasas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(20.dp))
                Text("Formato por defecto", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AudioFormat.entries.forEachIndexed { index, format ->
                        SegmentedButton(
                            selected = state.format == format,
                            onClick = { onFormatChange(format) },
                            shape = SegmentedButtonDefaults.itemShape(index, AudioFormat.entries.size),
                            icon = {},
                            label = { Text(format.label, maxLines = 1) },
                        )
                    }
                }
            }

            HorizontalDivider(Modifier.padding(top = 16.dp))
            SectionTitle("yt-dlp")
            ListItem(
                leadingContent = { Icon(painterResource(R.drawable.ic_update), contentDescription = null) },
                supportingContent = { Text(state.ytDlpVersion ?: "Comprobando…") },
                trailingContent = {
                    if (state.isUpdatingYtDlp) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = onUpdateYtDlp) { Text("Actualizar") }
                    }
                },
            ) { Text("Versión de yt-dlp") }
            Text(
                "Actualízalo cuando las descargas empiecen a fallar: YouTube cambia a menudo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            HorizontalDivider(Modifier.padding(top = 16.dp))
            ListItem(
                leadingContent = { Icon(painterResource(R.drawable.ic_info), contentDescription = null) },
                supportingContent = { Text(state.appVersion) },
            ) { Text("Versión de la app") }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun SettingsPreview() = SpotyTheme {
    SettingsContent(
        state = SettingsUiState(
            clientId = "a1b2c3d4e5",
            hasSavedCredentials = true,
            folderLabel = "Music/SpotyDownloaderMP",
            ytDlpVersion = "2026.11.30",
        ),
        onClientIdChange = {}, onClientSecretChange = {}, onSaveCredentials = {}, onClearCredentials = {},
        onPickFolder = {}, onResetFolder = {}, onParallelChange = {}, onParallelChangeFinished = {},
        onFormatChange = {}, onUpdateYtDlp = {}, onMessageShown = {},
    )
}
