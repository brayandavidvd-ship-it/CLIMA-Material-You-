package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.ClothingAt15C
import com.example.model.CommuteMode

@Composable
fun ClothingIllustration(
  clothing: ClothingAt15C,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    when (clothing) {
      ClothingAt15C.HEAVY_JACKET -> {
        // Bold puffer jacket silhouette with collar & quilted geometric seams
        val body = Path().apply {
          moveTo(w * 0.28f, h * 0.22f)
          lineTo(w * 0.10f, h * 0.44f)
          lineTo(w * 0.20f, h * 0.54f)
          lineTo(w * 0.26f, h * 0.42f)
          lineTo(w * 0.26f, h * 0.86f)
          lineTo(w * 0.74f, h * 0.86f)
          lineTo(w * 0.74f, h * 0.42f)
          lineTo(w * 0.80f, h * 0.54f)
          lineTo(w * 0.90f, h * 0.44f)
          lineTo(w * 0.72f, h * 0.22f)
          close()
        }
        drawPath(body, color = accentColor)
        // Collar
        drawRoundRect(
          color = accentColor.copy(alpha = 0.75f),
          topLeft = Offset(w * 0.34f, h * 0.13f),
          size = Size(w * 0.32f, h * 0.13f),
          cornerRadius = CornerRadius(12f, 12f),
        )
        // Zipper & quilt lines
        drawLine(
          color = Color.Black.copy(alpha = 0.28f),
          start = Offset(w * 0.50f, h * 0.24f),
          end = Offset(w * 0.50f, h * 0.84f),
          strokeWidth = 3.5f,
        )
        drawLine(
          color = Color.Black.copy(alpha = 0.18f),
          start = Offset(w * 0.28f, h * 0.52f),
          end = Offset(w * 0.72f, h * 0.52f),
          strokeWidth = 3f,
        )
        drawLine(
          color = Color.Black.copy(alpha = 0.18f),
          start = Offset(w * 0.28f, h * 0.68f),
          end = Offset(w * 0.72f, h * 0.68f),
          strokeWidth = 3f,
        )
      }
      ClothingAt15C.SWEATER -> {
        val sweater = Path().apply {
          moveTo(w * 0.32f, h * 0.20f)
          lineTo(w * 0.12f, h * 0.42f)
          lineTo(w * 0.21f, h * 0.52f)
          lineTo(w * 0.28f, h * 0.40f)
          lineTo(w * 0.28f, h * 0.84f)
          lineTo(w * 0.72f, h * 0.84f)
          lineTo(w * 0.72f, h * 0.40f)
          lineTo(w * 0.79f, h * 0.52f)
          lineTo(w * 0.88f, h * 0.42f)
          lineTo(w * 0.68f, h * 0.20f)
          close()
        }
        drawPath(sweater, color = accentColor)
        drawArc(
          color = Color.Black.copy(alpha = 0.25f),
          startAngle = 0f,
          sweepAngle = 180f,
          useCenter = false,
          topLeft = Offset(w * 0.38f, h * 0.14f),
          size = Size(w * 0.24f, h * 0.14f),
          style = Stroke(width = 4f),
        )
        // Geometric chest band
        drawRoundRect(
          color = Color.White.copy(alpha = 0.28f),
          topLeft = Offset(w * 0.29f, h * 0.48f),
          size = Size(w * 0.42f, h * 0.10f),
          cornerRadius = CornerRadius(6f, 6f),
        )
      }
      ClothingAt15C.TSHIRT -> {
        val tee = Path().apply {
          moveTo(w * 0.34f, h * 0.22f)
          lineTo(w * 0.14f, h * 0.36f)
          lineTo(w * 0.23f, h * 0.48f)
          lineTo(w * 0.30f, h * 0.42f)
          lineTo(w * 0.30f, h * 0.84f)
          lineTo(w * 0.70f, h * 0.84f)
          lineTo(w * 0.70f, h * 0.42f)
          lineTo(w * 0.77f, h * 0.48f)
          lineTo(w * 0.86f, h * 0.36f)
          lineTo(w * 0.66f, h * 0.22f)
          close()
        }
        drawPath(tee, color = accentColor)
        drawArc(
          color = Color.Black.copy(alpha = 0.24f),
          startAngle = 0f,
          sweepAngle = 180f,
          useCenter = false,
          topLeft = Offset(w * 0.39f, h * 0.16f),
          size = Size(w * 0.22f, h * 0.13f),
          style = Stroke(width = 4f),
        )
      }
    }
  }
}

@Composable
fun CommuteIllustration(
  mode: CommuteMode,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = 5f, cap = StrokeCap.Round)
    when (mode) {
      CommuteMode.WALK -> {
        drawCircle(color = tint, radius = w * 0.10f, center = Offset(w * 0.52f, h * 0.22f))
        drawLine(color = tint, start = Offset(w * 0.50f, h * 0.34f), end = Offset(w * 0.46f, h * 0.60f), strokeWidth = 5.5f, cap = StrokeCap.Round)
        drawLine(color = tint, start = Offset(w * 0.46f, h * 0.60f), end = Offset(w * 0.32f, h * 0.84f), strokeWidth = 5f, cap = StrokeCap.Round)
        drawLine(color = tint, start = Offset(w * 0.46f, h * 0.60f), end = Offset(w * 0.66f, h * 0.84f), strokeWidth = 5f, cap = StrokeCap.Round)
        drawLine(color = tint, start = Offset(w * 0.49f, h * 0.42f), end = Offset(w * 0.68f, h * 0.52f), strokeWidth = 4.5f, cap = StrokeCap.Round)
        drawLine(color = tint, start = Offset(w * 0.49f, h * 0.42f), end = Offset(w * 0.32f, h * 0.54f), strokeWidth = 4.5f, cap = StrokeCap.Round)
      }
      CommuteMode.MOTO -> {
        drawCircle(color = tint, radius = w * 0.13f, center = Offset(w * 0.26f, h * 0.68f), style = stroke)
        drawCircle(color = tint, radius = w * 0.13f, center = Offset(w * 0.74f, h * 0.68f), style = stroke)
        drawLine(color = tint, start = Offset(w * 0.28f, h * 0.64f), end = Offset(w * 0.52f, h * 0.46f), strokeWidth = 5f, cap = StrokeCap.Round)
        drawLine(color = tint, start = Offset(w * 0.52f, h * 0.46f), end = Offset(w * 0.74f, h * 0.68f), strokeWidth = 5f, cap = StrokeCap.Round)
        drawLine(color = tint, start = Offset(w * 0.60f, h * 0.34f), end = Offset(w * 0.68f, h * 0.48f), strokeWidth = 5f, cap = StrokeCap.Round)
      }
      CommuteMode.CAR -> {
        drawRoundRect(
          color = tint,
          topLeft = Offset(w * 0.14f, h * 0.46f),
          size = Size(w * 0.72f, h * 0.24f),
          cornerRadius = CornerRadius(14f, 14f),
        )
        val roof = Path().apply {
          moveTo(w * 0.26f, h * 0.46f)
          lineTo(w * 0.36f, h * 0.28f)
          lineTo(w * 0.64f, h * 0.28f)
          lineTo(w * 0.74f, h * 0.46f)
          close()
        }
        drawPath(roof, color = tint.copy(alpha = 0.78f))
        drawCircle(color = Color.Black.copy(alpha = 0.5f), radius = w * 0.08f, center = Offset(w * 0.30f, h * 0.72f))
        drawCircle(color = Color.Black.copy(alpha = 0.5f), radius = w * 0.08f, center = Offset(w * 0.70f, h * 0.72f))
      }
      CommuteMode.TRANSIT -> {
        drawRoundRect(
          color = tint,
          topLeft = Offset(w * 0.22f, h * 0.20f),
          size = Size(w * 0.56f, h * 0.56f),
          cornerRadius = CornerRadius(16f, 16f),
          style = stroke,
        )
        drawRoundRect(
          color = tint.copy(alpha = 0.30f),
          topLeft = Offset(w * 0.28f, h * 0.28f),
          size = Size(w * 0.44f, h * 0.22f),
          cornerRadius = CornerRadius(8f, 8f),
        )
        drawCircle(color = tint, radius = w * 0.05f, center = Offset(w * 0.35f, h * 0.64f))
        drawCircle(color = tint, radius = w * 0.05f, center = Offset(w * 0.65f, h * 0.64f))
      }
    }
  }
}
