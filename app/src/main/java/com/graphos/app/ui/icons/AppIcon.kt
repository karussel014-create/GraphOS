package com.graphos.app.ui.icons

import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.graphos.app.data.AppKind

/**
 * Renders a Yaru PNG icon when the selected icon theme is "yaru" and the asset
 * exists; otherwise falls back to the Material vector icon from IconResolver.
 */
@Composable
fun AppIcon(
    app: AppKind,
    iconTheme: String = "yaru",
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val context = LocalContext.current
    val bitmap = remember(app, iconTheme) { YaruIconProvider.load(context, app, iconTheme) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = app.label,
            modifier = modifier,
            contentScale = ContentScale.Fit
        )
    } else {
        Icon(
            imageVector = IconResolver.appIcon(app, iconTheme),
            contentDescription = app.label,
            tint = tint,
            modifier = modifier
        )
    }
}
