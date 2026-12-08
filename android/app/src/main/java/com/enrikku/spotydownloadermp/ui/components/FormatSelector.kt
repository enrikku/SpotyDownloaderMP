package com.enrikku.spotydownloadermp.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.domain.model.AudioFormat
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme

/** Botón compacto con el formato actual que despliega los demás. */
@Composable
fun FormatSelector(
    format: AudioFormat,
    onFormatChange: (AudioFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier) {
        FilledTonalButton(
            onClick = { expanded = true },
            modifier = Modifier
                .height(56.dp)
                .semantics { contentDescription = "Formato de audio: ${format.label}" },
        ) {
            Text(format.label)
            Icon(
                painterResource(R.drawable.ic_arrow_drop_down),
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(20.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AudioFormat.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onFormatChange(option)
                    },
                )
            }
        }
    }
}

@Preview
@Composable
private fun FormatSelectorPreview() = SpotyTheme { FormatSelector(AudioFormat.FLAC, {}) }
