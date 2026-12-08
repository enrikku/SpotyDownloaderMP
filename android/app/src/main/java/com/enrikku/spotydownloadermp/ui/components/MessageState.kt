package com.enrikku.spotydownloadermp.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme

/** Estado vacío o de error a pantalla completa: icono, título, texto y hasta dos acciones. */
@Composable
fun MessageState(
    @DrawableRes icon: Int,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    isError: Boolean = false,
    primaryAction: Pair<String, () -> Unit>? = null,
    secondaryAction: Pair<String, () -> Unit>? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        if (body != null) {
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (primaryAction != null) {
            FilledTonalButton(onClick = primaryAction.second, modifier = Modifier.padding(top = 24.dp)) {
                Text(primaryAction.first)
            }
        }
        if (secondaryAction != null) {
            TextButton(onClick = secondaryAction.second) { Text(secondaryAction.first) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MessageStatePreview() = SpotyTheme {
    Surface(color = Color.Unspecified) {
        MessageState(
            icon = R.drawable.ic_key,
            title = "No se pudo buscar",
            body = "Spotify ha rechazado las credenciales. Revisa el Client ID y el Client Secret en Ajustes.",
            isError = true,
            primaryAction = "Ir a Ajustes" to {},
            secondaryAction = "Reintentar" to {},
        )
    }
}
