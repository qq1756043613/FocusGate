package com.focusgate.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight inline Material-style vector icons (24x24) replacing the ~15 MB
 * material-icons-extended dependency.
 */
object AppIcons {

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero,
                pathBuilder = block
            )
        }.build()
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            moveTo(19f, 13f); horizontalLineTo(13f); verticalLineTo(19f); horizontalLineTo(11f)
            verticalLineTo(13f); horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(11f)
            verticalLineTo(5f); horizontalLineTo(13f); verticalLineTo(11f); horizontalLineTo(19f)
            verticalLineTo(13f); close()
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            moveTo(15.5f, 14f); horizontalLineToRelative(-0.79f); lineToRelative(-0.28f, -0.27f)
            curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
            curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
            reflectiveCurveTo(3f, 5.91f, 3f, 9.5f)
            reflectiveCurveTo(5.91f, 16f, 9.5f, 16f)
            curveToRelative(1.61f, 0f, 3.09f, -0.59f, 4.23f, -1.57f)
            lineToRelative(0.27f, 0.28f); verticalLineToRelative(0.79f)
            lineToRelative(5f, 4.99f); lineTo(20.49f, 19f); lineToRelative(-4.99f, -5f); close()
            moveTo(9.5f, 14f)
            curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
            reflectiveCurveTo(7.01f, 5f, 9.5f, 5f)
            reflectiveCurveTo(14f, 7.01f, 14f, 9.5f)
            reflectiveCurveTo(11.99f, 14f, 9.5f, 14f); close()
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
            moveTo(10f, 17f); lineToRelative(-5f, -5f); lineToRelative(1.41f, -1.41f)
            lineTo(10f, 14.17f); lineToRelative(7.59f, -7.59f); lineTo(19f, 8f)
            lineToRelative(-9f, 9f); close()
        }
    }

    val WarningAmber: ImageVector by lazy {
        icon("WarningAmber") {
            moveTo(12f, 5.99f); lineTo(19.53f, 19f); horizontalLineTo(4.47f); lineTo(12f, 5.99f)
            moveTo(12f, 2f); lineTo(1f, 21f); horizontalLineToRelative(22f); lineTo(12f, 2f); close()
            moveTo(13f, 16f); horizontalLineToRelative(-2f); verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineToRelative(-2f); close()
            moveTo(13f, 10f); horizontalLineToRelative(-2f); verticalLineToRelative(4f); horizontalLineToRelative(2f); verticalLineToRelative(-4f); close()
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            moveTo(18f, 8f); horizontalLineToRelative(-1f); verticalLineTo(6f)
            curveToRelative(0f, -2.76f, -2.24f, -5f, -5f, -5f)
            reflectiveCurveTo(7f, 3.24f, 7f, 6f); verticalLineToRelative(2f); horizontalLineTo(6f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(10f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(12f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(10f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
            moveTo(12f, 17f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f)
            reflectiveCurveToRelative(0.9f, -2f, 2f, -2f)
            reflectiveCurveToRelative(2f, 0.9f, 2f, 2f)
            reflectiveCurveToRelative(-0.9f, 2f, -2f, 2f); close()
            moveTo(9f, 8f); verticalLineTo(6f)
            curveToRelative(0f, -1.66f, 1.34f, -3f, 3f, -3f)
            reflectiveCurveToRelative(3f, 1.34f, 3f, 3f); verticalLineToRelative(2f); horizontalLineTo(9f); close()
        }
    }

    val HourglassTop: ImageVector by lazy {
        icon("HourglassTop") {
            moveTo(6f, 2f); lineToRelative(0.01f, 6f); lineTo(10f, 12f); lineToRelative(-3.99f, 4.01f)
            lineTo(6f, 22f); horizontalLineToRelative(12f); verticalLineToRelative(-6f)
            lineToRelative(-4f, -4f); lineToRelative(4f, -3.99f); verticalLineTo(2f); horizontalLineTo(6f); close()
            moveTo(16f, 16.5f); verticalLineTo(20f); horizontalLineTo(8f); verticalLineToRelative(-3.5f)
            lineToRelative(4f, -4f); lineToRelative(4f, 4f); close()
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            moveTo(12f, 1f); lineTo(3f, 5f); verticalLineToRelative(6f)
            curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9f, 12f)
            curveToRelative(5.16f, -1.26f, 9f, -6.45f, 9f, -12f)
            verticalLineTo(5f); lineToRelative(-9f, -4f); close()
        }
    }

    val Security: ImageVector by lazy {
        icon("Security") {
            moveTo(12f, 1f); lineTo(3f, 5f); verticalLineToRelative(6f)
            curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9f, 12f)
            curveToRelative(5.16f, -1.26f, 9f, -6.45f, 9f, -12f)
            verticalLineTo(5f); lineToRelative(-9f, -4f); close()
            moveTo(12f, 11.99f); horizontalLineToRelative(7f)
            curveToRelative(-0.53f, 4.12f, -3.28f, 7.79f, -7f, 8.94f)
            verticalLineTo(12f); horizontalLineTo(5f); verticalLineTo(6.3f)
            lineToRelative(7f, -3.11f); verticalLineToRelative(8.8f); close()
        }
    }

    val Assessment: ImageVector by lazy {
        icon("Assessment") {
            moveTo(19f, 3f); horizontalLineTo(5f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(5f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
            moveTo(9f, 17f); horizontalLineTo(7f); verticalLineToRelative(-7f); horizontalLineToRelative(2f); verticalLineToRelative(7f); close()
            moveTo(13f, 17f); horizontalLineToRelative(-2f); verticalLineTo(7f); horizontalLineToRelative(2f); verticalLineToRelative(10f); close()
            moveTo(17f, 17f); horizontalLineToRelative(-2f); verticalLineToRelative(-4f); horizontalLineToRelative(2f); verticalLineToRelative(4f); close()
        }
    }

    val DeleteOutline: ImageVector by lazy {
        icon("DeleteOutline") {
            moveTo(6f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(7f); horizontalLineTo(6f); verticalLineToRelative(12f); close()
            moveTo(8f, 9f); horizontalLineToRelative(8f); verticalLineToRelative(10f); horizontalLineTo(8f); verticalLineTo(9f); close()
            moveTo(15.5f, 4f); lineToRelative(-1f, -1f); horizontalLineToRelative(-5f); lineToRelative(-1f, 1f)
            horizontalLineTo(5f); verticalLineToRelative(2f); horizontalLineToRelative(14f); verticalLineTo(4f); horizontalLineToRelative(-3.5f); close()
        }
    }

    val StopCircle: ImageVector by lazy {
        icon("StopCircle") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
            moveTo(16f, 16f); horizontalLineTo(8f); verticalLineTo(8f); horizontalLineToRelative(8f); verticalLineToRelative(8f); close()
        }
    }

    val Block: ImageVector by lazy {
        icon("Block") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
            moveTo(4f, 12f)
            curveToRelative(0f, -4.42f, 3.58f, -8f, 8f, -8f)
            curveToRelative(1.85f, 0f, 3.55f, 0.63f, 4.9f, 1.69f)
            lineTo(5.69f, 16.9f)
            curveTo(4.63f, 15.55f, 4f, 13.85f, 4f, 12f); close()
            moveTo(12f, 20f)
            curveToRelative(-1.85f, 0f, -3.55f, -0.63f, -4.9f, -1.69f)
            lineTo(18.31f, 7.1f)
            curveTo(19.37f, 8.45f, 20f, 10.15f, 20f, 12f)
            curveToRelative(0f, 4.42f, -3.58f, 8f, -8f, 8f); close()
        }
    }

    val Description: ImageVector by lazy {
        icon("Description") {
            moveTo(14f, 2f); horizontalLineTo(6f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(16f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 1.99f, 2f); horizontalLineTo(18f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(8f); lineToRelative(-6f, -6f); close()
            moveTo(16f, 18f); horizontalLineTo(8f); verticalLineToRelative(-2f); horizontalLineToRelative(8f); verticalLineToRelative(2f); close()
            moveTo(16f, 14f); horizontalLineTo(8f); verticalLineToRelative(-2f); horizontalLineToRelative(8f); verticalLineToRelative(2f); close()
            moveTo(13f, 9f); verticalLineTo(3.5f); lineTo(18.5f, 9f); horizontalLineTo(13f); close()
        }
    }

    val TableChart: ImageVector by lazy {
        icon("TableChart") {
            moveTo(10f, 10.02f); horizontalLineToRelative(5f); verticalLineTo(21f); horizontalLineToRelative(-5f); close()
            moveTo(17f, 21f); horizontalLineToRelative(3f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineToRelative(-9f); horizontalLineToRelative(-5f); verticalLineToRelative(11f); close()
            moveTo(20f, 3f); horizontalLineTo(5f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(3f); horizontalLineToRelative(19f); verticalLineTo(5f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
            moveTo(3f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(3f); verticalLineTo(10f); horizontalLineTo(3f); verticalLineToRelative(9f); close()
        }
    }

    val Share: ImageVector by lazy {
        icon("Share") {
            moveTo(18f, 16.08f)
            curveToRelative(-0.76f, 0f, -1.44f, 0.3f, -1.96f, 0.77f)
            lineTo(8.91f, 12.7f)
            curveToRelative(0.05f, -0.23f, 0.09f, -0.46f, 0.09f, -0.7f)
            reflectiveCurveToRelative(-0.04f, -0.47f, -0.09f, -0.7f)
            lineToRelative(7.05f, -4.11f)
            curveToRelative(0.54f, 0.5f, 1.25f, 0.81f, 2.04f, 0.81f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            reflectiveCurveToRelative(-1.34f, -3f, -3f, -3f)
            reflectiveCurveToRelative(-3f, 1.34f, -3f, 3f)
            curveToRelative(0f, 0.24f, 0.04f, 0.47f, 0.09f, 0.7f)
            lineTo(8.04f, 9.81f)
            curveTo(7.5f, 9.31f, 6.79f, 9f, 6f, 9f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f)
            curveToRelative(0.79f, 0f, 1.5f, -0.31f, 2.04f, -0.81f)
            lineToRelative(7.12f, 4.16f)
            curveToRelative(-0.05f, 0.21f, -0.08f, 0.43f, -0.08f, 0.65f)
            curveToRelative(0f, 1.61f, 1.31f, 2.92f, 2.92f, 2.92f)
            reflectiveCurveToRelative(2.92f, -1.31f, 2.92f, -2.92f)
            reflectiveCurveToRelative(-1.31f, -2.92f, -2.92f, -2.92f); close()
        }
    }

    val AdminPanelSettings: ImageVector by lazy {
        icon("AdminPanelSettings") {
            moveTo(12f, 1f); lineTo(3f, 5f); verticalLineToRelative(6f)
            curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9f, 12f)
            curveToRelative(5.16f, -1.26f, 9f, -6.45f, 9f, -12f)
            verticalLineTo(5f); lineToRelative(-9f, -4f); close()
            moveTo(10.5f, 16.5f); lineToRelative(-3.5f, -3.5f); lineToRelative(1.41f, -1.41f)
            lineTo(10.5f, 13.67f); lineToRelative(5.09f, -5.09f); lineTo(17f, 10f)
            lineToRelative(-6.5f, 6.5f); close()
        }
    }

    val PrivacyTip: ImageVector by lazy {
        icon("PrivacyTip") {
            moveTo(12f, 1f); lineTo(3f, 5f); verticalLineToRelative(6f)
            curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9f, 12f)
            curveToRelative(5.16f, -1.26f, 9f, -6.45f, 9f, -12f)
            verticalLineTo(5f); lineToRelative(-9f, -4f); close()
            moveTo(13f, 17f); horizontalLineToRelative(-2f); verticalLineToRelative(-6f); horizontalLineToRelative(2f); verticalLineToRelative(6f); close()
            moveTo(13f, 9f); horizontalLineToRelative(-2f); verticalLineTo(7f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
        }
    }
}
