package com.dronedirector.ledgerly.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** The classic power symbol (open circle with a line at the top). */
val PowerIcon: ImageVector by lazy {
    ImageVector.Builder("Power", 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, fill = null) {
            // Arc: from about 1 o'clock round to 11 o'clock.
            moveTo(16.95f, 6.05f)
            arcTo(7f, 7f, 0f, true, true, 7.05f, 6.05f)
            moveTo(12f, 3f)
            lineTo(12f, 12f)
        }
    }.build()
}
