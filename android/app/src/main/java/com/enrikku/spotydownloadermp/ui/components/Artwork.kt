package com.enrikku.spotydownloadermp.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.enrikku.spotydownloadermp.R
import com.enrikku.spotydownloadermp.ui.theme.SpotyTheme

/** Carátula cuadrada con esquinas redondeadas; mientras carga o si no hay, un icono neutro. */
@Composable
fun Artwork(
    url: String,
    @DrawableRes fallbackIcon: Int,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) {
    val shape = RoundedCornerShape(size / 7)
    val placeholder = @Composable {
        Box(
            Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(fallbackIcon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size / 2.4f),
            )
        }
    }

    if (url.isEmpty()) {
        Box(modifier) { placeholder() }
    } else {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            loading = { placeholder() },
            error = { placeholder() },
            modifier = modifier.size(size).clip(shape),
        )
    }
}

@Preview
@Composable
private fun ArtworkPreview() = SpotyTheme { Artwork(url = "", fallbackIcon = R.drawable.ic_album) }
