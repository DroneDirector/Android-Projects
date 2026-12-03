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

/** A printer. */
val PrintIcon: ImageVector by lazy {
    ImageVector.Builder("Print", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            // Paper tray on top
            moveTo(7f, 3f); lineTo(17f, 3f); lineTo(17f, 7f); lineTo(15.5f, 7f); lineTo(15.5f, 4.5f); lineTo(8.5f, 4.5f); lineTo(8.5f, 7f); lineTo(7f, 7f); close()
            // Body
            moveTo(5f, 8f); lineTo(19f, 8f)
            quadTo(21f, 8f, 21f, 10f); lineTo(21f, 16f); lineTo(17f, 16f); lineTo(17f, 14f); lineTo(7f, 14f); lineTo(7f, 16f); lineTo(3f, 16f); lineTo(3f, 10f)
            quadTo(3f, 8f, 5f, 8f); close()
            // Printed sheet
            moveTo(8f, 15f); lineTo(16f, 15f); lineTo(16f, 21f); lineTo(8f, 21f); close()
        }
    }.build()
}
