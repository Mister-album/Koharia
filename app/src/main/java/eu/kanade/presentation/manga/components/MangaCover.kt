package eu.kanade.presentation.manga.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import eu.kanade.presentation.util.rememberResourceBitmapPainter
import eu.kanade.tachiyomi.R
import koharia.cover.CustomCoverStore
import tachiyomi.presentation.core.components.EInkCircularProgressIndicator
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

enum class MangaCover(val ratio: Float) {
    Square(1f / 1f),
    Book(2f / 3f),
    Landscape(16f / 10f),
    ;

    @Composable
    operator fun invoke(
        data: Any?,
        modifier: Modifier = Modifier,
        contentDescription: String = "",
        shape: Shape = MaterialTheme.shapes.extraSmall,
        onClick: (() -> Unit)? = null,
        coverRatio: Float = ratio,
        onImageSizeResolved: ((width: Int, height: Int) -> Unit)? = null,
    ) {
        val coverModifier = modifier
            .aspectRatio(coverRatio)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
        val errorPainter = rememberResourceBitmapPainter(id = R.drawable.cover_error)
        if (data == null) {
            Image(
                painter = errorPainter,
                contentDescription = contentDescription,
                modifier = coverModifier,
                contentScale = ContentScale.Crop,
            )
            return
        }
        val customCovers = remember { Injekt.get<CustomCoverStore>() }
        val coverEpoch by customCovers.changes.collectAsStateWithLifecycle()
        key(coverEpoch) {
            SubcomposeAsyncImage(
                model = data,
                contentDescription = contentDescription,
                modifier = coverModifier,
                contentScale = ContentScale.Crop,
                onSuccess = if (onImageSizeResolved != null) {
                    { state ->
                        val image = state.result.image
                        if (image.width > 0 && image.height > 0) {
                            onImageSizeResolved(image.width, image.height)
                        }
                    }
                } else {
                    null
                },
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CoverPlaceholderColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        EInkCircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                },
                error = {
                    Image(
                        painter = errorPainter,
                        contentDescription = contentDescription,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                },
            )
        }
    }
}

private val CoverPlaceholderColor = Color(0x1F888888)
