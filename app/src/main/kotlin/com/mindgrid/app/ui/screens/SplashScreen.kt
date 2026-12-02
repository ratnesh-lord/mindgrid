package com.mindgrid.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.nav.Screen
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.pieceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The logo traces a "G" through all nine dots of a 3×3 grid, like a solved Waypoints puzzle. */
@Composable
fun SplashScreen() {
    val nav = LocalNavigator.current
    val palette = LocalBoardPalette.current
    val draw = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { fade.animateTo(1f, tween(500)) }
        draw.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        delay(350)
        nav.resetTo(Screen.Home)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { alpha = fade.value }) {
            Canvas(Modifier.size(140.dp)) {
                val s = size.width
                val pts = listOf(Offset(0.8f, 0.2f), Offset(0.2f, 0.2f), Offset(0.2f, 0.8f), Offset(0.8f, 0.8f), Offset(0.8f, 0.5f), Offset(0.5f, 0.5f)).map { Offset(it.x * s, it.y * s) }
                for (r in 0..2) for (c in 0..2) drawCircle(palette.muted.copy(alpha = 0.3f), s * 0.025f, Offset((0.2f + 0.3f * c) * s, (0.2f + 0.3f * r) * s))
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (p in pts.drop(1)) lineTo(p.x, p.y)
                }
                val measure = PathMeasure().apply { setPath(path, false) }
                val partial = Path()
                measure.getSegment(0f, measure.length * draw.value, partial, true)
                drawPath(partial, palette.accent, style = Stroke(s * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(pieceColor(5), s * 0.06f, pts[0])
                if (draw.value > 0.5f) drawCircle(pieceColor(3), s * 0.05f, pts[2])
                if (draw.value > 0.98f) drawCircle(pieceColor(7), s * 0.06f, pts[5])
            }
            Spacer(Modifier.height(18.dp))
            Text("GRID GYM", style = MaterialTheme.typography.displaySmall)
            Text("Train your brain", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
