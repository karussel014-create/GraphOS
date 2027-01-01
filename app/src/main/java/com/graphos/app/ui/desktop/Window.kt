package com.graphos.app.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.graphos.app.data.WindowState
import com.graphos.app.ui.icons.AppIcon
import kotlin.math.roundToInt

@Composable
fun DesktopWindow(
    win: WindowState,
    boundsW: Float,
    boundsH: Float,
    onFocus: () -> Unit,
    onClose: () -> Unit,
    onMinimize: () -> Unit,
    onMaximize: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit,
    onSnapLeft: () -> Unit,
    onSnapRight: () -> Unit,
    iconTheme: String = "yaru",
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val borderColor = if (win.isFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Surface(
        modifier = Modifier
            .offset { IntOffset(win.x.roundToInt(), win.y.roundToInt()) }
            .size(width = (win.width / density).dp, height = (win.height / density).dp),
        shape = shape,
        tonalElevation = if (win.isFocused) 6.dp else 2.dp,
        shadowElevation = if (win.isFocused) 12.dp else 4.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.fillMaxSize()) {
            // Title bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .pointerInput(win.id, win.isMaximized) {
                        detectDragGestures(
                            onDragStart = { onFocus() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onMove(dragAmount.x, dragAmount.y)
                            }
                        )
                    }
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(win.app, iconTheme, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    win.title,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
                IconButton(onClick = onMinimize, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Minimize, contentDescription = "Minimize", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMaximize, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.CropSquare, contentDescription = "Maximize", modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .pointerInput(win.id) {
                        detectDragGestures(onDragStart = { onFocus() }, onDrag = { change, _ -> change.consume() })
                    }
            ) {
                Box(Modifier.fillMaxSize().padding(0.dp)) { content() }
                // Resize handle
                if (!win.isMaximized) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(24.dp)
                            .pointerInput(win.id) {
                                detectDragGestures(onDragStart = { onFocus() }) { change, dragAmount ->
                                    change.consume()
                                    onResize(dragAmount.x, dragAmount.y)
                                }
                            }
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .size(10.dp)
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}
