package com.enrikku.spotydownloadermp.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.ui.components.CredentialsForm
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme

/** Primer arranque sin credenciales: bienvenida y, en el segundo paso, las credenciales de Spotify. */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) onFinished() }
    BackHandler(enabled = state.step == 1, onBack = viewModel::back)

    OnboardingContent(
        state = state,
        onNext = viewModel::next,
        onBack = viewModel::back,
        onSkip = onFinished,
        onClientIdChange = viewModel::onClientIdChange,
        onClientSecretChange = viewModel::onClientSecretChange,
        onSave = viewModel::save,
    )
}

@Composable
fun OnboardingContent(
    state: OnboardingUiState,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onClientIdChange: (String) -> Unit,
    onClientSecretChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        AnimatedContent(targetState = state.step, label = "paso") { step ->
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
            ) {
                StepIndicator(step)
                Spacer(Modifier.height(40.dp))
                if (step == 0) WelcomeStep(onNext) else CredentialsStep(state, onBack, onSkip, onClientIdChange, onClientSecretChange, onSave)
            }
        }
    }
}

@Composable
private fun StepIndicator(step: Int) {
    Text(
        "Paso ${step + 1} de 2",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    Icon(
        painterResource(R.drawable.ic_library_music),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(64.dp),
    )
    Spacer(Modifier.height(24.dp))
    Text("Tu música, en tu móvil", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(16.dp))
    listOf(
        R.drawable.ic_search to "Busca artistas, canciones o playlists en Spotify.",
        R.drawable.ic_download to "Se descargan desde YouTube en MP3, FLAC, WAV, M4A u OPUS.",
        R.drawable.ic_album to "Con título, artista, álbum, año y carátula, ordenadas por artista y álbum.",
    ).forEach { (icon, text) ->
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
        }
    }
    Spacer(Modifier.height(16.dp))
    Text(
        "Para buscar necesitas unas credenciales gratuitas de Spotify for Developers. Te explicamos cómo en el siguiente paso.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(32.dp))
    Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
        Text("Empezar")
        Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(18.dp))
    }
}

@Composable
private fun CredentialsStep(
    state: OnboardingUiState,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onClientIdChange: (String) -> Unit,
    onClientSecretChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    Icon(
        painterResource(R.drawable.ic_key),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(48.dp),
    )
    Spacer(Modifier.height(24.dp))
    Text("Conecta con Spotify", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(16.dp))
    listOf(
        "Abre Spotify for Developers e inicia sesión.",
        "Crea una app (el nombre y la descripción dan igual).",
        "Copia el Client ID y el Client Secret aquí abajo.",
    ).forEachIndexed { index, text ->
        Text("${index + 1}. $text", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 2.dp))
    }
    Spacer(Modifier.height(16.dp))
    CredentialsForm(
        clientId = state.clientId,
        clientSecret = state.clientSecret,
        onClientIdChange = onClientIdChange,
        onClientSecretChange = onClientSecretChange,
    )
    state.error?.let {
        Text(
            it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    Spacer(Modifier.height(24.dp))
    Button(onClick = onSave, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
        if (state.isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Guardar y continuar")
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = onBack) { Text("Atrás") }
        TextButton(onClick = onSkip) { Text("Ahora no") }
    }
    Text(
        "Puedes añadirlas más tarde en Ajustes.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun WelcomePreview() = SpotyTheme {
    OnboardingContent(OnboardingUiState(), {}, {}, {}, {}, {}, {})
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun CredentialsPreview() = SpotyTheme {
    OnboardingContent(
        OnboardingUiState(step = 1, clientId = "a1b2c3", error = "Spotify ha rechazado las credenciales."),
        {}, {}, {}, {}, {}, {},
    )
}
