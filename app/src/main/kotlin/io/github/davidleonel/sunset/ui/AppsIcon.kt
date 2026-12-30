package io.github.davidleonel.sunset.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The Material "apps" icon (3x3 grid). It isn't part of the small icon set this project uses,
 * so it is drawn from its path data here. Icon() tints it like any other icon.
 */
val AppsIcon: ImageVector = ImageVector.Builder(
    name = "Apps",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = addPathNodes(
        "M4,8h4V4H4V8zM10,20h4v-4h-4V20zM4,20h4v-4H4V20zM4,14h4v-4H4V14zM10,14h4v-4h-4V14z" +
            "M16,4v4h4V4H16zM10,8h4V4h-4V8zM16,14h4v-4h-4V14zM16,20h4v-4h-4V20z",
    ),
    fill = SolidColor(Color.Black),
).build()
