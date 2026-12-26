package com.example.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R

@Composable
fun ArtworkView(
    artworkUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val inspectionMode = LocalInspectionMode.current
    val fallbackPainter = if (inspectionMode) painterResource(R.drawable.img_default_album) else null

    val model: Any = if (artworkUri.isNullOrBlank()) {
        R.drawable.img_default_album
    } else {
        ImageRequest.Builder(context)
            .data(artworkUri)
            .crossfade(true)
            .error(R.drawable.img_default_album)
            .fallback(R.drawable.img_default_album)
            .build()
    }

    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        placeholder = fallbackPainter,
        error = fallbackPainter,
        contentScale = contentScale,
        modifier = modifier.clip(shape),
    )
}
