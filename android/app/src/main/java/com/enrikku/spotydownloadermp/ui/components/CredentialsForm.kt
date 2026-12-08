package com.enrikku.spotydownloadermp.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme

const val SPOTIFY_DASHBOARD_URL = "https://developer.spotify.com/dashboard"

/** Client ID y Client Secret con una ayuda breve y el enlace al dashboard de Spotify. */
@Composable
fun CredentialsForm(
    clientId: String,
    clientSecret: String,
    onClientIdChange: (String) -> Unit,
    onClientSecretChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    secretPlaceholder: String? = null,
    showHelp: Boolean = true,
) {
    val uriHandler = LocalUriHandler.current
    var secretVisible by rememberSaveable { mutableStateOf(false) }

    Column(modifier) {
        if (showHelp) {
            Text(
                "Crea una app gratuita en Spotify for Developers y copia aquí su Client ID y Client Secret. " +
                    "Solo se usan para buscar en el catálogo público y se guardan cifrados en este móvil.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { uriHandler.openUri(SPOTIFY_DASHBOARD_URL) }) {
                Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Abrir Spotify for Developers", modifier = Modifier.padding(start = 8.dp))
            }
            Spacer(Modifier.height(4.dp))
        }
        OutlinedTextField(
            value = clientId,
            onValueChange = onClientIdChange,
            label = { Text("Client ID") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        // Campo seguro: no se puede copiar y Android no lo guarda en el historial del teclado
        val secretState = rememberTextFieldState(clientSecret)
        val currentOnSecretChange by rememberUpdatedState(onClientSecretChange)
        LaunchedEffect(secretState) {
            snapshotFlow { secretState.text.toString() }.collect { currentOnSecretChange(it) }
        }
        // Cuando el ViewModel lo cambia (p. ej. lo vacía tras guardar)
        LaunchedEffect(clientSecret) {
            if (secretState.text.toString() != clientSecret) secretState.setTextAndPlaceCursorAtEnd(clientSecret)
        }
        OutlinedSecureTextField(
            state = secretState,
            label = { Text("Client Secret") },
            placeholder = secretPlaceholder?.let { { Text(it) } },
            textObfuscationMode = if (secretVisible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            trailingIcon = {
                IconButton(onClick = { secretVisible = !secretVisible }) {
                    Icon(
                        painterResource(if (secretVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                        contentDescription = if (secretVisible) "Ocultar secreto" else "Mostrar secreto",
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CredentialsFormPreview() = SpotyTheme {
    CredentialsForm("a1b2c3", "", {}, {}, Modifier.padding(16.dp))
}
