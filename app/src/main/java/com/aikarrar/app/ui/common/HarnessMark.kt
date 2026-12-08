package com.aikarrar.app.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aikarrar.app.ui.theme.LocalHarnessGlass

/**
 * The AI-KARRAR brand mark: a KAI monogram. Three letters K, A, I.
 *
 * Geometry mirrors the launcher icon scaled to a 24dp viewport, so the in-app
 * identity and the home-screen icon match. Filled, not stroked, it stays crisp
 * at 14dp and holds up at 56dp.
 */
val PromptMark: ImageVector = ImageVector.Builder(
    name = "PromptMark",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    // K vertical stem
    path(fill = SolidColor(Color.Black)) {
        moveTo(2f, 4f)
        lineTo(5f, 4f)
        lineTo(5f, 20f)
        lineTo(2f, 20f)
        close()
    }
    // K upper diagonal
    path(fill = SolidColor(Color.Black)) {
        moveTo(5f, 12f)
        lineTo(9f, 4f)
        lineTo(12f, 4f)
        lineTo(8f, 12f)
        close()
    }
    // K lower diagonal
    path(fill = SolidColor(Color.Black)) {
        moveTo(5f, 12f)
        lineTo(8f, 12f)
        lineTo(12f, 20f)
        lineTo(9f, 20f)
        close()
    }
    // A left leg
    path(fill = SolidColor(Color.Black)) {
        moveTo(13f, 20f)
        lineTo(15.5f, 4f)
        lineTo(17f, 4f)
        lineTo(14.5f, 20f)
        close()
    }
    // A right leg
    path(fill = SolidColor(Color.Black)) {
        moveTo(19.5f, 4f)
        lineTo(22f, 4f)
        lineTo(19.5f, 20f)
        lineTo(17f, 20f)
        close()
    }
    // A crossbar
    path(fill = SolidColor(Color.Black)) {
        moveTo(14.5f, 12f)
        lineTo(18.5f, 12f)
        lineTo(18.5f, 14f)
        lineTo(14.5f, 14f)
        close()
    }
    // I
    path(fill = SolidColor(Color.Black)) {
        moveTo(20f, 4f)
        lineTo(23f, 4f)
        lineTo(23f, 20f)
        lineTo(20f, 20f)
        close()
    }
}.build()

@Composable
fun HarnessMark(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.surface.takeIf { it.alpha > 0f } ?: LocalHarnessGlass.current.surface
    Surface(
        color = MaterialTheme.colorScheme.onSurface,
        contentColor = ink,
        shape = RoundedCornerShape(size * 0.28f),
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                PromptMark,
                contentDescription = null,
                modifier = Modifier.size(size * 0.7f),
            )
        }
    }
}
