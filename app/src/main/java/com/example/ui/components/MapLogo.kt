package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.MapBlue
import com.example.ui.theme.MapWhite

@Composable
fun MapBrandLogo(
    size: Dp = 44.dp,
    badgeColor: Color = MapBlue,
    symbolColor: Color = MapWhite,
    showBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    val cd = stringResource(R.string.cd_map_logo)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = cd }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        if (showBadge) {
            drawCircle(color = badgeColor, radius = minOf(w, h) / 2f)
        }
        val strokeOuter = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
        val strokeInner = Stroke(width = w * 0.05f, cap = StrokeCap.Round)
        // Concentric GPS signal rings
        drawCircle(
            color = symbolColor.copy(alpha = 0.92f),
            radius = w * 0.37f,
            center = Offset(cx, cy),
            style = strokeOuter
        )
        drawCircle(
            color = symbolColor.copy(alpha = 0.72f),
            radius = w * 0.275f,
            center = Offset(cx, cy),
            style = strokeInner
        )
        // Geometric location pin silhouette
        val pinPath = Path().apply {
            val headR = w * 0.145f
            val headCy = cy - h * 0.045f
            moveTo(cx, cy + h * 0.23f)
            cubicTo(
                cx - headR * 1.15f, headCy + headR * 1.1f,
                cx - headR, headCy - headR * 0.1f,
                cx - headR, headCy
            )
            cubicTo(
                cx - headR, headCy - headR * 1.05f,
                cx + headR, headCy - headR * 1.05f,
                cx + headR, headCy
            )
            cubicTo(
                cx + headR, headCy - headR * 0.1f,
                cx + headR * 1.15f, headCy + headR * 1.1f,
                cx, cy + h * 0.23f
            )
            close()
        }
        drawPath(path = pinPath, color = symbolColor)
        drawCircle(
            color = if (showBadge) badgeColor else MapBlue,
            radius = w * 0.058f,
            center = Offset(cx, cy - h * 0.045f)
        )
    }
}
