package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.modchart.ModchartEngine
import com.example.model.CustomNoteskin
import com.example.model.FnfChart
import com.example.model.FnfDirection
import com.example.model.ModchartEvent
import com.example.model.NoteTypeOption
import com.example.model.SparrowSubTexture
import com.example.render.FnfNotePalette
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCheckerSubtleA
import com.example.ui.theme.FnfCheckerSubtleB
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfHurtDark
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfNoteDown
import com.example.ui.theme.FnfNoteLeft
import com.example.ui.theme.FnfNoteRight
import com.example.ui.theme.FnfNoteUp
import com.example.ui.theme.FnfReceptorFill
import com.example.ui.theme.FnfReceptorStroke
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfTextMuted
import kotlin.math.abs
import kotlin.math.roundToInt

private fun directionComposeColor(dir: FnfDirection): Color =
  when (dir) {
    FnfDirection.LEFT -> FnfNoteLeft
    FnfDirection.DOWN -> FnfNoteDown
    FnfDirection.UP -> FnfNoteUp
    FnfDirection.RIGHT -> FnfNoteRight
  }

@Composable
fun FnfStageCanvas(
  chart: FnfChart,
  events: List<ModchartEvent>,
  currentTimeMs: Double,
  downscroll: Boolean,
  showOpponent: Boolean,
  showPlayer: Boolean,
  showTransparencyGrid: Boolean,
  noteskin: CustomNoteskin? = null,
  modifier: Modifier = Modifier,
) {
  val arrowPath = remember {
    Path().apply {
      FnfNotePalette.UP_ARROW_POINTS.forEachIndexed { idx, (x, y) ->
        if (idx == 0) moveTo(x, y) else lineTo(x, y)
      }
      close()
    }
  }
  val innerPath = remember {
    Path().apply {
      FnfNotePalette.UP_ARROW_POINTS.forEachIndexed { idx, (x, y) ->
        if (idx == 0) moveTo(x * 0.68f, y * 0.68f) else lineTo(x * 0.68f, y * 0.68f)
      }
      close()
    }
  }
  val hurtFilter = remember {
    ColorFilter.colorMatrix(
      ColorMatrix(
        floatArrayOf(
          1.15f, 0f, 0f, 0f, 40f,
          0f, 0.18f, 0f, 0f, 0f,
          0f, 0f, 0.22f, 0f, 0f,
          0f, 0f, 0f, 1f, 0f,
        )
      )
    )
  }
  val allNotes = remember(chart) { chart.allNotesSorted() }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .background(FnfBackground)
      .border(2.dp, FnfBorder, RoundedCornerShape(8.dp))
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      if (showTransparencyGrid) {
        val tile = 24f
        val cols = (w / tile).toInt() + 1
        val rows = (h / tile).toInt() + 1
        for (r in 0 until rows) {
          for (c in 0 until cols) {
            drawRect(
              color = if ((r + c) % 2 == 0) FnfCheckerSubtleA else FnfCheckerSubtleB,
              topLeft = Offset(c * tile, r * tile),
              size = Size(tile, tile),
            )
          }
        }
      }

      val unitScale = (w / 1280f).coerceAtMost(h / 720f).coerceAtLeast(0.32f)
      val noteRadius = 46f * unitScale
      val spriteTargetPx = 108f * unitScale
      val laneSpacing = 112f * unitScale
      val strumY = if (downscroll) h - 92f * unitScale else 92f * unitScale
      val scrollSign = if (downscroll) -1f else 1f
      val pxPerMs = 0.45f * chart.speed.coerceAtLeast(0.5f) * unitScale

      val oppCenterX = if (showPlayer) w * 0.27f else w * 0.5f
      val bfCenterX = if (showOpponent) w * 0.73f else w * 0.5f

      fun laneBaseX(lane: Int): Float {
        val local = lane % 4
        val groupCenter = if (lane < 4) oppCenterX else bfCenterX
        return groupCenter + (local - 1.5f) * laneSpacing
      }

      val currentStep = chart.timeToStep(currentTimeMs)
      val skinImg = if (noteskin?.isReady == true) noteskin.imageBitmap else null

      // 1. Receptors
      for (lane in 0..7) {
        if (lane < 4 && !showOpponent) continue
        if (lane >= 4 && !showPlayer) continue

        val transform = ModchartEngine.evaluateLaneTransform(lane, currentTimeMs, currentStep, events)
        if (transform.alpha <= 0.01f) continue

        val dir = FnfDirection.fromLane(lane)
        val baseX = laneBaseX(lane) + transform.offsetX * unitScale
        val baseY = strumY + transform.offsetY * unitScale

        val hitActive = allNotes.any {
          it.lane == lane &&
            (abs(it.strumTimeMs - currentTimeMs) < 95.0 ||
              (it.sustainLengthMs > 0.0 &&
                currentTimeMs >= it.strumTimeMs &&
                currentTimeMs <= it.strumTimeMs + it.sustainLengthMs))
        }

        val dirSet = noteskin?.spriteSetFor(dir)
        val receptorSub = if (skinImg != null && dirSet != null) {
          if (hitActive) {
            noteskin.frameAt(dirSet.confirmReceptor, currentTimeMs)
              ?: noteskin.frameAt(dirSet.pressReceptor, currentTimeMs)
              ?: noteskin.frameAt(dirSet.idleReceptor, currentTimeMs)
          } else {
            noteskin.frameAt(dirSet.idleReceptor, currentTimeMs)
          }
        } else {
          null
        }

        if (skinImg != null && receptorSub != null) {
          drawSparrowSpriteCompose(
            sheet = skinImg,
            sub = receptorSub,
            cx = baseX,
            cy = baseY,
            targetSize = spriteTargetPx,
            angleDeg = transform.angleDeg,
            scaleX = transform.scaleX,
            scaleY = transform.scaleY,
            alpha = transform.alpha,
            colorFilter = null,
          )
        } else {
          val dirColor = directionComposeColor(dir)
          val popScale = if (hitActive) 1.12f else 1f
          withTransform({
            translate(baseX, baseY)
            rotate(transform.angleDeg + FnfNotePalette.rotationForDirection(dir), Offset.Zero)
            scale(
              noteRadius * transform.scaleX * popScale,
              noteRadius * transform.scaleY * popScale,
              Offset.Zero,
            )
          }) {
            drawPath(
              path = arrowPath,
              color = if (hitActive) dirColor else FnfReceptorFill,
              alpha = if (hitActive) transform.alpha else transform.alpha * 0.72f,
            )
            drawPath(
              path = arrowPath,
              color = if (hitActive) Color.White else FnfReceptorStroke,
              alpha = transform.alpha,
              style = Stroke(width = 0.14f),
            )
            if (hitActive) {
              drawPath(
                path = innerPath,
                color = Color.White,
                alpha = transform.alpha * 0.45f,
              )
            }
          }
        }
      }

      // 2. Notes & Hold Sustains
      val maxLookAheadMs = (h / pxPerMs) + 600.0
      for (note in allNotes) {
        if (note.lane < 4 && !showOpponent) continue
        if (note.lane >= 4 && !showPlayer) continue

        val noteEndMs = note.strumTimeMs + note.sustainLengthMs
        if (noteEndMs < currentTimeMs - 260.0 || note.strumTimeMs > currentTimeMs + maxLookAheadMs) {
          continue
        }

        val transform =
          ModchartEngine.evaluateLaneTransform(note.lane, currentTimeMs, currentStep, events)
        if (transform.alpha <= 0.01f) continue

        val dir = note.direction
        val isHurt = NoteTypeOption.fromRaw(note.noteType) == NoteTypeOption.HURT
        val mainColor = if (isHurt) FnfHurtDark else directionComposeColor(dir)
        val edgeColor = if (isHurt) FnfRed else Color.Black

        val headTime = maxOf(note.strumTimeMs, currentTimeMs)
        val dyHead = (headTime - currentTimeMs).toFloat() * pxPerMs * scrollSign
        val noteX = laneBaseX(note.lane) + transform.offsetX * unitScale
        val noteY = strumY + transform.offsetY * unitScale + dyHead

        val dirSet = noteskin?.spriteSetFor(dir)

        if (note.sustainLengthMs > 10.0 && noteEndMs > currentTimeMs) {
          val tailDy = (noteEndMs - currentTimeMs).toFloat() * pxPerMs * scrollSign
          val tailY = strumY + transform.offsetY * unitScale + tailDy
          val topY = minOf(noteY, tailY)
          val bottomY = maxOf(noteY, tailY)

          val pieceSub = if (skinImg != null && dirSet != null) dirSet.holdPiece.firstOrNull() else null
          val endSub = if (skinImg != null && dirSet != null) dirSet.holdEnd.firstOrNull() else null

          if (skinImg != null && pieceSub != null) {
            val holdW = (34f * unitScale * transform.scaleX).coerceAtLeast(4f)
            val halfW = holdW / 2f
            val endCapH = if (endSub != null) (endSub.height.toFloat() / endSub.width.coerceAtLeast(1)) * holdW else 0f
            val bodyTop = if (downscroll) topY + endCapH else topY
            val bodyBottom = if (downscroll) bottomY else (bottomY - endCapH).coerceAtLeast(bodyTop)
            val bodyH = (bodyBottom - bodyTop).roundToInt().coerceAtLeast(1)

            drawImage(
              image = skinImg,
              srcOffset = IntOffset(pieceSub.x.coerceIn(0, skinImg.width - 1), pieceSub.y.coerceIn(0, skinImg.height - 1)),
              srcSize = IntSize(pieceSub.width.coerceIn(1, skinImg.width), pieceSub.height.coerceIn(1, skinImg.height)),
              dstOffset = IntOffset((noteX - halfW).roundToInt(), bodyTop.roundToInt()),
              dstSize = IntSize(holdW.roundToInt().coerceAtLeast(1), bodyH),
              alpha = transform.alpha * 0.85f,
              colorFilter = if (isHurt) hurtFilter else null,
            )

            if (endSub != null && endCapH > 1f) {
              val capHInt = endCapH.roundToInt().coerceAtLeast(1)
              val capTop = if (downscroll) topY else bottomY - endCapH
              withTransform({
                if (downscroll) {
                  scale(1f, -1f, Offset(noteX, capTop + endCapH / 2f))
                }
              }) {
                drawImage(
                  image = skinImg,
                  srcOffset = IntOffset(endSub.x.coerceIn(0, skinImg.width - 1), endSub.y.coerceIn(0, skinImg.height - 1)),
                  srcSize = IntSize(endSub.width.coerceIn(1, skinImg.width), endSub.height.coerceIn(1, skinImg.height)),
                  dstOffset = IntOffset((noteX - halfW).roundToInt(), capTop.roundToInt()),
                  dstSize = IntSize(holdW.roundToInt().coerceAtLeast(1), capHInt),
                  alpha = transform.alpha * 0.85f,
                  colorFilter = if (isHurt) hurtFilter else null,
                )
              }
            }
          } else {
            val halfHoldW = 14f * unitScale * transform.scaleX
            val holdSize = Size(halfHoldW * 2f, (bottomY - topY).coerceAtLeast(2f))

            drawRoundRect(
              color = mainColor.copy(alpha = transform.alpha * 0.68f),
              topLeft = Offset(noteX - halfHoldW, topY),
              size = holdSize,
              cornerRadius = CornerRadius(halfHoldW, halfHoldW),
            )
            drawRoundRect(
              color = edgeColor.copy(alpha = transform.alpha * 0.75f),
              topLeft = Offset(noteX - halfHoldW, topY),
              size = holdSize,
              cornerRadius = CornerRadius(halfHoldW, halfHoldW),
              style = Stroke(width = 2.5f * unitScale),
            )
          }
        }

        if (note.strumTimeMs >= currentTimeMs - 85.0) {
          val rawNoteDy = (note.strumTimeMs - currentTimeMs).toFloat() * pxPerMs * scrollSign
          val headY = strumY + transform.offsetY * unitScale + rawNoteDy
          val noteSub = if (skinImg != null && dirSet != null) {
            noteskin.frameAt(dirSet.noteArrow, currentTimeMs)
          } else {
            null
          }

          if (skinImg != null && noteSub != null) {
            drawSparrowSpriteCompose(
              sheet = skinImg,
              sub = noteSub,
              cx = noteX,
              cy = headY,
              targetSize = spriteTargetPx,
              angleDeg = transform.angleDeg,
              scaleX = transform.scaleX,
              scaleY = transform.scaleY,
              alpha = transform.alpha,
              colorFilter = if (isHurt) hurtFilter else null,
            )
          } else {
            withTransform({
              translate(noteX, headY)
              rotate(transform.angleDeg + FnfNotePalette.rotationForDirection(dir), Offset.Zero)
              scale(noteRadius * transform.scaleX, noteRadius * transform.scaleY, Offset.Zero)
            }) {
              drawPath(path = arrowPath, color = mainColor, alpha = transform.alpha)
              drawPath(path = innerPath, color = Color.White, alpha = transform.alpha * 0.32f)
              drawPath(
                path = arrowPath,
                color = edgeColor,
                alpha = transform.alpha,
                style = Stroke(width = 0.14f),
              )
            }
          }
        }
      }
    }

    // Top HUD strip inside preview
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .align(Alignment.TopCenter)
        .padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (showOpponent) {
        Text(
          text = "P2: ${chart.player2.uppercase()}",
          style = MaterialTheme.typography.labelSmall,
          color = FnfMagenta,
        )
      } else {
        Box(modifier = Modifier)
      }
      Text(
        text = buildString {
          append(if (showTransparencyGrid) "ALPHA" else "SOLID")
          if (noteskin?.isReady == true) append(" | CUSTOM SKIN")
        },
        style = MaterialTheme.typography.labelSmall,
        color = FnfTextMuted,
      )
      if (showPlayer) {
        Text(
          text = "P1: ${chart.player1.uppercase()}",
          style = MaterialTheme.typography.labelSmall,
          color = FnfCyan,
        )
      } else {
        Box(modifier = Modifier)
      }
    }
  }
}

private fun DrawScope.drawSparrowSpriteCompose(
  sheet: ImageBitmap,
  sub: SparrowSubTexture,
  cx: Float,
  cy: Float,
  targetSize: Float,
  angleDeg: Float,
  scaleX: Float,
  scaleY: Float,
  alpha: Float,
  colorFilter: ColorFilter?,
) {
  val maxDim = maxOf(sub.frameWidth, sub.frameHeight).coerceAtLeast(1).toFloat()
  val normScale = targetSize / maxDim
  val sx = sub.x.coerceIn(0, sheet.width - 1)
  val sy = sub.y.coerceIn(0, sheet.height - 1)
  val sw = sub.width.coerceIn(1, sheet.width - sx)
  val sh = sub.height.coerceIn(1, sheet.height - sy)

  val left = -sub.frameWidth / 2f - sub.frameX
  val top = -sub.frameHeight / 2f - sub.frameY

  withTransform({
    translate(cx, cy)
    rotate(angleDeg, Offset.Zero)
    scale(scaleX * normScale, scaleY * normScale, Offset.Zero)
    if (sub.rotated) {
      translate(left + sub.height / 2f, top + sub.width / 2f)
      rotate(90f, Offset.Zero)
    }
  }) {
    val dstOffset = if (sub.rotated) {
      IntOffset((-sub.width / 2f).roundToInt(), (-sub.height / 2f).roundToInt())
    } else {
      IntOffset(left.roundToInt(), top.roundToInt())
    }
    drawImage(
      image = sheet,
      srcOffset = IntOffset(sx, sy),
      srcSize = IntSize(sw, sh),
      dstOffset = dstOffset,
      dstSize = IntSize(sub.width, sub.height),
      alpha = alpha,
      colorFilter = colorFilter,
    )
  }
}
