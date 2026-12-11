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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.modchart.ModchartEngine
import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomSplash
import com.example.model.FnfChart
import com.example.model.FnfDirection
import com.example.model.ModchartEvent
import com.example.model.NoteTypeOption
import com.example.model.SparrowSubTexture
import com.example.render.FnfNotePalette
import com.example.render.ScrollTimeline
import com.example.render.StageEvaluator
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
import com.example.ui.theme.FnfYellow
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
  middlescroll: Boolean = false,
  showHealthBar: Boolean = true,
  showSplashes: Boolean = true,
  noteskin: CustomNoteskin? = null,
  customSplash: CustomSplash? = null,
  customHud: CustomHudConfig = CustomHudConfig(),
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
  val hudTextPaint = remember {
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = android.graphics.Paint.Align.CENTER
      setShadowLayer(3f, 0f, 1.5f, android.graphics.Color.BLACK)
    }
  }
  val allNotes = remember(chart) { chart.allNotesSorted() }
  val scrollTimeline = remember(chart) { ScrollTimeline.fromChart(chart) }
  val songEffects = StageEvaluator.evaluateSongEvents(chart, currentTimeMs)
  val hudStats = if (showHealthBar) {
    StageEvaluator.evaluateHudStats(allNotes, currentTimeMs, customHud.healthDrain)
  } else {
    null
  }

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
      val currentStep = chart.timeToStep(currentTimeMs)
      val layoutState = ModchartEngine.evaluateLayoutState(currentStep, downscroll, middlescroll, events)
      val effDownscroll = layoutState.downscroll
      val strumY = (92f * unitScale) + ((h - 102f * unitScale) - (92f * unitScale)) * layoutState.downscrollBlend
      val scrollSign = if (effDownscroll) -1f else 1f
      val minPxPerMs = (0.45f * scrollTimeline.speedAt(currentTimeMs).toFloat().coerceAtLeast(0.35f) * unitScale).coerceAtLeast(0.15f)

      val skinImg = if (noteskin?.isReady == true) noteskin.imageBitmap else null
      val splashImg = if (customSplash?.isReady == true) customSplash.imageBitmap else null

      withTransform({
        translate(w / 2f + songEffects.shakeX * unitScale, h / 2f + songEffects.shakeY * unitScale)
        scale(songEffects.camZoom, songEffects.camZoom, Offset.Zero)
        translate(-w / 2f, -h / 2f)
      }) {
        // 1. Receptors
        for (lane in 0..7) {
          if (lane < 4 && !showOpponent) continue
          if (lane >= 4 && !showPlayer) continue

          val (laneX, laneScaleMult, laneAlphaMult) = StageEvaluator.laneGeometryBlended(
            lane = lane,
            width = w,
            laneSpacing = laneSpacing,
            middlescrollBlend = layoutState.middlescrollBlend,
            showOpponent = showOpponent,
            showPlayer = showPlayer,
          )

          val transform = ModchartEngine.evaluateLaneTransform(lane, currentTimeMs, currentStep, events)
          val effectiveAlpha = (transform.alpha * laneAlphaMult).coerceIn(0f, 1f)
          if (!transform.strumsVisible || effectiveAlpha <= 0.01f) continue

          val dir = FnfDirection.fromLane(lane)
          val baseX = laneX + transform.offsetX * unitScale
          val baseY = strumY + transform.offsetY * unitScale
          val hitState = StageEvaluator.evaluateLaneHit(lane, allNotes, currentTimeMs)
          val holdPulse = if (hitState.isHolding) 1.08f + 0.06f * sin((currentTimeMs * 0.025).toFloat()) else 1.15f
          val pressScale = if (hitState.isPressed) holdPulse else 1f

          val dirSet = noteskin?.spriteSetFor(dir)
          val animTime = if (hitState.isPressed) (currentTimeMs - hitState.hitStartMs).coerceAtLeast(0.0) else currentTimeMs
          val receptorSub = if (skinImg != null && dirSet != null) {
            if (hitState.isPressed) {
              noteskin.frameAt(dirSet.confirmReceptor, animTime)
                ?: noteskin.frameAt(dirSet.pressReceptor, animTime)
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
              targetSize = spriteTargetPx * laneScaleMult * pressScale,
              angleDeg = transform.angleDeg,
              scaleX = transform.scaleX,
              scaleY = transform.scaleY,
              alpha = effectiveAlpha,
              colorFilter = null,
            )
          } else {
            val dirColor = if (hitState.isHurt) FnfRed else directionComposeColor(dir)
            withTransform({
              translate(baseX, baseY)
              rotate(transform.angleDeg + FnfNotePalette.rotationForDirection(dir), Offset.Zero)
              scale(
                noteRadius * laneScaleMult * transform.scaleX * pressScale,
                noteRadius * laneScaleMult * transform.scaleY * pressScale,
                Offset.Zero,
              )
            }) {
              drawPath(
                path = arrowPath,
                color = if (hitState.isPressed) dirColor else FnfReceptorFill,
                alpha = if (hitState.isPressed) effectiveAlpha else effectiveAlpha * 0.72f,
              )
              drawPath(
                path = arrowPath,
                color = if (hitState.isPressed) Color.White else FnfReceptorStroke,
                alpha = effectiveAlpha,
                style = Stroke(width = 0.14f),
              )
              if (hitState.isPressed) {
                drawPath(
                  path = innerPath,
                  color = Color.White,
                  alpha = effectiveAlpha * 0.55f,
                )
              }
            }
          }
        }

        // 2. Notes & Hold Sustains (Smooth ScrollTimeline integral)
        val maxLookAheadMs = (h / minPxPerMs) + 1600.0
        for (note in allNotes) {
          if (note.lane < 4 && !showOpponent) continue
          if (note.lane >= 4 && !showPlayer) continue

          val noteEndMs = note.strumTimeMs + note.sustainLengthMs
          if (noteEndMs < currentTimeMs - 260.0 || note.strumTimeMs > currentTimeMs + maxLookAheadMs) {
            continue
          }
          if (!songEffects.notesVisible[note.lane]) continue

          val (laneX, laneScaleMult, laneAlphaMult) = StageEvaluator.laneGeometryBlended(
            lane = note.lane,
            width = w,
            laneSpacing = laneSpacing,
            middlescrollBlend = layoutState.middlescrollBlend,
            showOpponent = showOpponent,
            showPlayer = showPlayer,
          )

          val transform =
            ModchartEngine.evaluateLaneTransform(note.lane, currentTimeMs, currentStep, events)
          val effectiveAlpha = (transform.noteAlpha * songEffects.noteAlphaMult[note.lane] * laneAlphaMult).coerceIn(0f, 1f)
          if (!transform.notesVisible || effectiveAlpha <= 0.01f) continue

          val dir = note.direction
          val isHurt = NoteTypeOption.fromRaw(note.noteType) == NoteTypeOption.HURT
          val mainColor = if (isHurt) FnfHurtDark else directionComposeColor(dir)
          val edgeColor = if (isHurt) FnfRed else Color.Black

          val headTime = maxOf(note.strumTimeMs, currentTimeMs)
          val dyHead = scrollTimeline.offsetPx(headTime, currentTimeMs, unitScale) * scrollSign
          val noteX = laneX + transform.offsetX * unitScale
          val noteY = strumY + transform.offsetY * unitScale + dyHead

          val dirSet = noteskin?.spriteSetFor(dir)

          if (note.sustainLengthMs > 10.0 && noteEndMs > currentTimeMs) {
            val tailDy = scrollTimeline.offsetPx(noteEndMs, currentTimeMs, unitScale) * scrollSign
            val tailY = strumY + transform.offsetY * unitScale + tailDy
            val topY = minOf(noteY, tailY)
            val bottomY = maxOf(noteY, tailY)
            val totalSpan = (bottomY - topY).coerceAtLeast(1f)

            val pieceSub = if (skinImg != null && dirSet != null) dirSet.holdPiece.firstOrNull() else null
            val endSub = if (skinImg != null && dirSet != null) dirSet.holdEnd.firstOrNull() else null

            if (skinImg != null && pieceSub != null) {
              val holdW = (36f * unitScale * laneScaleMult * transform.scaleX).coerceAtLeast(4f)
              val halfW = holdW / 2f
              val rawEndH = if (endSub != null) (endSub.height.toFloat() / endSub.width.coerceAtLeast(1)) * holdW else 0f
              val endCapH = minOf(rawEndH, totalSpan)
              val bodyTop = if (effDownscroll) topY + endCapH else topY
              val bodyBottom = if (effDownscroll) bottomY else (bottomY - endCapH).coerceAtLeast(bodyTop)

              if (bodyBottom > bodyTop + 1f) {
                drawImage(
                  image = skinImg,
                  srcOffset = IntOffset(pieceSub.x.coerceIn(0, skinImg.width - 1), pieceSub.y.coerceIn(0, skinImg.height - 1)),
                  srcSize = IntSize(pieceSub.width.coerceIn(1, skinImg.width), pieceSub.height.coerceIn(1, skinImg.height)),
                  dstOffset = IntOffset((noteX - halfW).roundToInt(), bodyTop.roundToInt()),
                  dstSize = IntSize(holdW.roundToInt().coerceAtLeast(1), (bodyBottom - bodyTop).roundToInt().coerceAtLeast(1)),
                  alpha = effectiveAlpha * 0.88f,
                  colorFilter = if (isHurt) hurtFilter else null,
                )
              }

              if (endSub != null && endCapH > 1f) {
                val capHInt = endCapH.roundToInt().coerceAtLeast(1)
                val capTop = if (effDownscroll) topY else bottomY - endCapH
                withTransform({
                  if (effDownscroll) {
                    scale(1f, -1f, Offset(noteX, capTop + endCapH / 2f))
                  }
                }) {
                  drawImage(
                    image = skinImg,
                    srcOffset = IntOffset(endSub.x.coerceIn(0, skinImg.width - 1), endSub.y.coerceIn(0, skinImg.height - 1)),
                    srcSize = IntSize(endSub.width.coerceIn(1, skinImg.width), endSub.height.coerceIn(1, skinImg.height)),
                    dstOffset = IntOffset((noteX - halfW).roundToInt(), capTop.roundToInt()),
                    dstSize = IntSize(holdW.roundToInt().coerceAtLeast(1), capHInt),
                    alpha = effectiveAlpha * 0.88f,
                    colorFilter = if (isHurt) hurtFilter else null,
                  )
                }
              }
            } else {
              val halfHoldW = 16f * unitScale * laneScaleMult * transform.scaleX
              val holdSize = Size(halfHoldW * 2f, (bottomY - topY).coerceAtLeast(2f))

              drawRoundRect(
                color = mainColor.copy(alpha = effectiveAlpha * 0.76f),
                topLeft = Offset(noteX - halfHoldW, topY),
                size = holdSize,
                cornerRadius = CornerRadius(halfHoldW, halfHoldW),
              )
              drawRoundRect(
                color = Color.White.copy(alpha = effectiveAlpha * 0.35f),
                topLeft = Offset(noteX - halfHoldW * 0.4f, topY + 1f),
                size = Size((halfHoldW * 0.8f).coerceAtLeast(1f), (bottomY - topY - 2f).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(halfHoldW * 0.4f, halfHoldW * 0.4f),
              )
              drawRoundRect(
                color = edgeColor.copy(alpha = effectiveAlpha * 0.82f),
                topLeft = Offset(noteX - halfHoldW, topY),
                size = holdSize,
                cornerRadius = CornerRadius(halfHoldW, halfHoldW),
                style = Stroke(width = 2.5f * unitScale),
              )
            }
          }

          if (note.strumTimeMs >= currentTimeMs - 15.0) {
            val rawNoteDy = scrollTimeline.offsetPx(note.strumTimeMs, currentTimeMs, unitScale) * scrollSign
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
                targetSize = spriteTargetPx * laneScaleMult,
                angleDeg = transform.angleDeg,
                scaleX = transform.scaleX,
                scaleY = transform.scaleY,
                alpha = effectiveAlpha,
                colorFilter = if (isHurt) hurtFilter else null,
              )
            } else {
              withTransform({
                translate(noteX, headY)
                rotate(transform.angleDeg + FnfNotePalette.rotationForDirection(dir), Offset.Zero)
                scale(noteRadius * laneScaleMult * transform.scaleX, noteRadius * laneScaleMult * transform.scaleY, Offset.Zero)
              }) {
                drawPath(path = arrowPath, color = mainColor, alpha = effectiveAlpha)
                drawPath(path = innerPath, color = Color.White, alpha = effectiveAlpha * 0.36f)
                drawPath(
                  path = arrowPath,
                  color = edgeColor,
                  alpha = effectiveAlpha,
                  style = Stroke(width = 0.14f),
                )
              }
            }
          }
        }

        // 3. Custom or Vector Note Splashes & Hold Sparks
        if (showSplashes) {
          for (lane in 0..7) {
            if (lane < 4 && !showOpponent) continue
            if (lane >= 4 && !showPlayer) continue

            val splash = StageEvaluator.evaluateLaneSplash(lane, allNotes, currentTimeMs)
            if (!splash.active) continue

            val (laneX, laneScaleMult, laneAlphaMult) = StageEvaluator.laneGeometryBlended(
              lane = lane,
              width = w,
              laneSpacing = laneSpacing,
              middlescrollBlend = layoutState.middlescrollBlend,
              showOpponent = showOpponent,
              showPlayer = showPlayer,
            )
            val transform = ModchartEngine.evaluateLaneTransform(lane, currentTimeMs, currentStep, events)
            val effectiveAlpha = (transform.alpha * laneAlphaMult).coerceIn(0f, 1f)
            if (!transform.strumsVisible || effectiveAlpha <= 0.01f) continue

            val dir = FnfDirection.fromLane(lane)
            val cx = laneX + transform.offsetX * unitScale
            val cy = strumY + transform.offsetY * unitScale
            val p = splash.progress
            val fade = (1f - p).coerceIn(0f, 1f) * effectiveAlpha

            val splashSub = if (splashImg != null && customSplash != null) {
              customSplash.splashFrameAt(dir, p)
            } else {
              null
            }

            if (splashImg != null && splashSub != null) {
              drawSparrowSpriteCompose(
                sheet = splashImg,
                sub = splashSub,
                cx = cx,
                cy = cy,
                targetSize = spriteTargetPx * 2.15f * laneScaleMult,
                angleDeg = transform.angleDeg,
                scaleX = transform.scaleX,
                scaleY = transform.scaleY,
                alpha = fade.coerceAtLeast(0.15f),
                colorFilter = if (splash.isHurt) hurtFilter else null,
              )
            } else {
              val dirColor = if (splash.isHurt) FnfRed else directionComposeColor(dir)
              drawCircle(
                color = dirColor.copy(alpha = fade * 0.85f),
                radius = (34f + p * 52f) * unitScale * laneScaleMult,
                center = Offset(cx, cy),
                style = Stroke(width = (7f * (1f - p * 0.7f)) * unitScale),
              )
              drawCircle(
                color = Color.White.copy(alpha = fade * 0.55f),
                radius = (26f + p * 18f) * unitScale * laneScaleMult,
                center = Offset(cx, cy),
              )

              val sparkCount = 6
              val dist = (22f + p * 64f) * unitScale * laneScaleMult
              val sparkR = (8f * (1f - p * 0.55f)) * unitScale * laneScaleMult
              for (k in 0 until sparkCount) {
                val ang = (k * (2.0 * PI / sparkCount)) + (lane * 0.4) + (if (splash.isHolding) p * 1.2 else 0.0)
                val sx = cx + cos(ang).toFloat() * dist
                val sy = cy + sin(ang).toFloat() * dist
                drawCircle(
                  color = (if (k % 2 == 0) dirColor else Color.White).copy(alpha = fade),
                  radius = sparkR,
                  center = Offset(sx, sy),
                )
              }
            }
          }
        }
      }

      // 4. Optional Custom 2021 FNF Health Bar, Icons & Time Bar
      if (showHealthBar && hudStats != null) {
        val oppColor = Color(StageEvaluator.resolveCharacterColorArgb(songEffects.oppIconOverride, customHud.oppBarColorArgb))
        val bfColor = Color(StageEvaluator.resolveCharacterColorArgb(songEffects.bfIconOverride, customHud.bfBarColorArgb))
        val baseBarW = (w * 0.48f).coerceAtMost(560f * unitScale).coerceAtLeast(180f)
        val barW = (baseBarW * customHud.healthBarLengthScale.coerceIn(0.35f, 1.85f)).coerceIn(80f, w * 0.94f)
        val barH = 14f * unitScale * customHud.healthBarHeightScale.coerceIn(0.5f, 2.2f)
        val centerX = w / 2f
        val barY = if (effDownscroll) 38f * unitScale else h - 46f * unitScale
        val left = centerX - barW / 2f
        val oppRatio = (1f - hudStats.hp / 2f).coerceIn(0.03f, 0.97f)
        val oppW = barW * oppRatio
        val splitX = left + oppW

        if (customHud.showTimeBar) {
          val totalMs = chart.totalDurationMs()
          val frac = (currentTimeMs / totalMs).toFloat().coerceIn(0f, 1f)
          val tbW = (w * 0.28f).coerceAtMost(300f * unitScale).coerceAtLeast(120f)
          val tbH = 12f * unitScale
          val tbLeft = centerX - tbW / 2f
          val tbY = if (effDownscroll) h - 22f * unitScale else 26f * unitScale
          drawRoundRect(
            color = Color.Black.copy(alpha = 0.8f),
            topLeft = Offset(tbLeft - 2f * unitScale, tbY - 2f * unitScale),
            size = Size(tbW + 4f * unitScale, tbH + 4f * unitScale),
            cornerRadius = CornerRadius(6f * unitScale, 6f * unitScale),
          )
          drawRoundRect(
            color = bfColor,
            topLeft = Offset(tbLeft, tbY),
            size = Size((tbW * frac).coerceAtLeast(2f), tbH),
            cornerRadius = CornerRadius(4f * unitScale, 4f * unitScale),
          )
          val fontScale = customHud.statsFontScale.coerceIn(0.6f, 1.8f)
          hudTextPaint.typeface = customHud.resolveTypeface()
          hudTextPaint.color = customHud.statsFontColorArgb
          hudTextPaint.alpha = 255
          hudTextPaint.textSize = (10f * unitScale * fontScale.coerceAtMost(1.3f)).coerceAtLeast(9f)
          val totSec = (totalMs / 1000.0).toInt().coerceAtLeast(0)
          val curSec = (currentTimeMs / 1000.0).toInt().coerceAtLeast(0)
          val tbLabel = "${chart.songName.uppercase()} ${curSec / 60}:${String.format(Locale.US, "%02d", curSec % 60)} / ${totSec / 60}:${String.format(Locale.US, "%02d", totSec % 60)}"
          drawContext.canvas.nativeCanvas.drawText(
            tbLabel,
            centerX,
            tbY + tbH - 2f * unitScale,
            hudTextPaint,
          )
        }

        drawRoundRect(
          color = Color.Black,
          topLeft = Offset(left - 3f * unitScale, barY - 3f * unitScale),
          size = Size(barW + 6f * unitScale, barH + 6f * unitScale),
          cornerRadius = CornerRadius(4f * unitScale, 4f * unitScale),
        )
        drawRect(color = oppColor, topLeft = Offset(left, barY), size = Size(oppW, barH))
        drawRect(color = bfColor, topLeft = Offset(splitX, barY), size = Size(barW - oppW, barH))

        val bop = StageEvaluator.computeIconBop(
          timeMs = currentTimeMs,
          effectiveBpm = chart.effectiveBpmAt(currentTimeMs),
          hud = customHud,
        )
        val iconY = barY + barH / 2f
        val iconScaleMult = customHud.iconSizeScale.coerceIn(0.45f, 2.4f)
        val iconTarget = 44f * unitScale * iconScaleMult * bop.scale
        val iconGap = 20f * unitScale * iconScaleMult.coerceAtLeast(0.8f)

        val oppLosing = hudStats.hp >= 1.6f
        val oppWinning = hudStats.hp <= 0.4f
        val bfLosing = hudStats.hp <= 0.4f
        val bfWinning = hudStats.hp >= 1.6f

        val oppChosen = when {
          songEffects.oppIconOverride != null && customHud.oppAltIconImageBitmap != null ->
            customHud.oppAltIconImageBitmap to true
          oppWinning && customHud.oppWinningIconImageBitmap != null -> customHud.oppWinningIconImageBitmap to true
          oppLosing && customHud.oppLosingIconImageBitmap != null -> customHud.oppLosingIconImageBitmap to true
          else -> customHud.oppIconImageBitmap to false
        }
        val oppCx = splitX - iconGap
        withTransform({
          rotate(bop.oppTiltDeg, Offset(oppCx, iconY))
        }) {
          if (oppChosen.first != null && (songEffects.oppIconOverride == null || customHud.oppAltIconImageBitmap != null)) {
            drawHealthIconCompose(
              img = oppChosen.first!!,
              cx = oppCx,
              cy = iconY,
              targetSize = iconTarget,
              isLosing = if (oppChosen.second) false else oppLosing,
              isWinning = if (oppChosen.second) false else oppWinning,
              forceSingleFrame = oppChosen.second,
            )
          } else {
            val iconR = 16f * unitScale * iconScaleMult * bop.scale
            drawCircle(color = oppColor, radius = iconR, center = Offset(oppCx, iconY))
            drawCircle(color = Color.Black, radius = iconR, center = Offset(oppCx, iconY), style = Stroke(width = 2.5f * unitScale))
          }
        }

        val bfChosen = when {
          songEffects.bfIconOverride != null && customHud.bfAltIconImageBitmap != null ->
            customHud.bfAltIconImageBitmap to true
          bfWinning && customHud.bfWinningIconImageBitmap != null -> customHud.bfWinningIconImageBitmap to true
          bfLosing && customHud.bfLosingIconImageBitmap != null -> customHud.bfLosingIconImageBitmap to true
          else -> customHud.bfIconImageBitmap to false
        }
        val bfCx = splitX + iconGap
        withTransform({
          rotate(bop.bfTiltDeg, Offset(bfCx, iconY))
        }) {
          if (bfChosen.first != null && (songEffects.bfIconOverride == null || customHud.bfAltIconImageBitmap != null)) {
            drawHealthIconCompose(
              img = bfChosen.first!!,
              cx = bfCx,
              cy = iconY,
              targetSize = iconTarget,
              isLosing = if (bfChosen.second) false else bfLosing,
              isWinning = if (bfChosen.second) false else bfWinning,
              forceSingleFrame = bfChosen.second,
            )
          } else {
            val iconR = 16f * unitScale * iconScaleMult * bop.scale
            drawCircle(color = bfColor, radius = iconR, center = Offset(bfCx, iconY))
            drawCircle(color = Color.Black, radius = iconR, center = Offset(bfCx, iconY), style = Stroke(width = 2.5f * unitScale))
          }
        }

        val popup = customHud.customRatingPopup
        val fontScale = customHud.statsFontScale.coerceIn(0.6f, 1.8f)
        val statsTypeface = customHud.resolveTypeface()

        // Custom Score PNG Digits Strip OR Custom Stats Font Text Strip
        if (customHud.showScoreText) {
          val scoreY = if (effDownscroll) barY + barH + 18f * unitScale else barY - 12f * unitScale
          if (popup.enabled && popup.detectedIndividualDigitsCount > 0) {
            val scoreDigits = hudStats.score.toString()
            val digitStep = 18f * unitScale
            val scoreStartX = centerX - ((scoreDigits.length - 1) * digitStep) / 2f
            scoreDigits.forEachIndexed { idx, ch ->
              val dImg = popup.digitPngImageBitmaps[ch.digitToInt()]
              if (dImg != null) {
                drawIndividualSpriteCompose(
                  img = dImg,
                  cx = scoreStartX + idx * digitStep,
                  cy = scoreY,
                  targetHeight = 20f * unitScale,
                  alpha = 0.95f,
                )
              }
            }
          } else {
            val prefix = if (customHud.customHudTitle.isNotBlank()) "${customHud.customHudTitle.trim()} | " else ""
            hudTextPaint.typeface = statsTypeface
            hudTextPaint.color = customHud.statsFontColorArgb
            hudTextPaint.alpha = 255
            hudTextPaint.textSize = (12.5f * unitScale * fontScale).coerceAtLeast(10f)
            val statsLine = "${prefix}Score: ${hudStats.score} | Misses: ${hudStats.misses} | ${hudStats.ratingLabel} (${hudStats.accuracyPct.toInt()}%)"
            drawContext.canvas.nativeCanvas.drawText(statsLine, centerX, scoreY, hudTextPaint)
          }
        }

        // Custom Rating Popup (Individual PNG per rating including Miss, OR Sparrow XML) + Combo Digits
        if (customHud.showRatingPopup && popup.enabled && hudStats.lastHitAgeMs <= 520.0 && (hudStats.combo > 0 || hudStats.ratingLabel == "Miss")) {
          val age = hudStats.lastHitAgeMs
          val p = (age / 520.0).toFloat().coerceIn(0f, 1f)
          val popAlpha = (1f - (p - 0.55f).coerceAtLeast(0f) / 0.45f).coerceIn(0f, 1f)
          val secT = (age / 1000.0).toFloat()
          val hopY = (-165f * secT + 310f * secT * secT) * unitScale
          val popCx = w * 0.56f
          val popCy = h * 0.44f + hopY

          val indRatingImg = if (popup.enabled) popup.individualRatingImageBitmap(hudStats.ratingLabel) else null
          if (indRatingImg != null) {
            drawIndividualSpriteCompose(
              img = indRatingImg,
              cx = popCx,
              cy = popCy,
              targetHeight = 96f * unitScale,
              alpha = popAlpha,
            )
          } else if (popup.enabled && popup.isSheetReady && popup.imageBitmap != null) {
            val ratingSub = popup.frameForRating(hudStats.ratingLabel, age)
            if (ratingSub != null) {
              drawSparrowSpriteCompose(
                sheet = popup.imageBitmap,
                sub = ratingSub,
                cx = popCx,
                cy = popCy,
                targetSize = 156f * unitScale,
                angleDeg = 0f,
                scaleX = 1f,
                scaleY = 1f,
                alpha = popAlpha,
                colorFilter = null,
              )
            }
          } else {
            hudTextPaint.typeface = statsTypeface
            hudTextPaint.color = if (hudStats.ratingLabel == "Miss") 0xFFFF2B56.toInt() else customHud.statsFontColorArgb
            hudTextPaint.alpha = (popAlpha * 255f).roundToInt().coerceIn(0, 255)
            hudTextPaint.textSize = (22f * unitScale * fontScale).coerceAtLeast(14f)
            val txt = if (hudStats.ratingLabel == "Miss") "MISS" else "${hudStats.ratingLabel.uppercase()} ${hudStats.combo}x"
            drawContext.canvas.nativeCanvas.drawText(txt, centerX, h * 0.48f + hopY, hudTextPaint)
            hudTextPaint.alpha = 255
          }

          if (hudStats.combo > 0 && (popup.detectedIndividualDigitsCount > 0 || (popup.isSheetReady && popup.detectedDigitsCount > 0))) {
            val digitsStr = hudStats.combo.toString().padStart(3, '0')
            val stepDigit = 34f * unitScale
            val startX = popCx - ((digitsStr.length - 1) * stepDigit) / 2f
            digitsStr.forEachIndexed { idx, ch ->
              val d = ch.digitToInt()
              val dImg = popup.digitPngImageBitmaps[d]
              if (dImg != null) {
                drawIndividualSpriteCompose(
                  img = dImg,
                  cx = startX + idx * stepDigit,
                  cy = popCy + 54f * unitScale,
                  targetHeight = 44f * unitScale,
                  alpha = popAlpha,
                )
              } else if (popup.isSheetReady && popup.imageBitmap != null) {
                val dSub = popup.frameForDigit(d, age)
                if (dSub != null) {
                  drawSparrowSpriteCompose(
                    sheet = popup.imageBitmap,
                    sub = dSub,
                    cx = startX + idx * stepDigit,
                    cy = popCy + 54f * unitScale,
                    targetSize = 48f * unitScale,
                    angleDeg = 0f,
                    scaleX = 1f,
                    scaleY = 1f,
                    alpha = popAlpha,
                    colorFilter = null,
                  )
                }
              }
            }
          }
        }
      }

      // 5. Event Camera Flash
      if (songEffects.flashAlpha > 0.01f) {
        drawRect(
          color = Color.White.copy(alpha = songEffects.flashAlpha),
          topLeft = Offset.Zero,
          size = Size(w, h),
        )
      }
    }

    // Top HUD strip inside preview
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .align(Alignment.TopCenter)
        .padding(horizontal = 10.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (showOpponent) {
        val oppLabel = songEffects.oppIconOverride?.uppercase() ?: chart.player2.uppercase()
        Text(
          text = "P2: $oppLabel",
          style = MaterialTheme.typography.labelSmall,
          color = FnfMagenta,
        )
      } else {
        Box(modifier = Modifier)
      }
      Text(
        text = buildString {
          val banner = songEffects.bannerText
          if (banner != null) {
            append(banner)
          } else {
            append(if (showTransparencyGrid) "ALPHA" else "SOLID")
            if (middlescroll) append(" | MID")
            if (hudStats != null && customHud.showScoreText) {
              append(String.format(Locale.US, " | %d | %s", hudStats.score, hudStats.ratingLabel))
            }
            if (noteskin?.isReady == true) append(" | SKIN")
            if (customSplash?.isReady == true) append(" | SPLASH")
          }
        },
        style = MaterialTheme.typography.labelSmall,
        color = if (songEffects.bannerText != null) FnfYellow else FnfTextMuted,
      )
      if (showPlayer) {
        val bfLabel = songEffects.bfIconOverride?.uppercase() ?: chart.player1.uppercase()
        Text(
          text = "P1: $bfLabel",
          style = MaterialTheme.typography.labelSmall,
          color = FnfCyan,
        )
      } else {
        Box(modifier = Modifier)
      }
    }
  }
}

private fun DrawScope.drawIndividualSpriteCompose(
  img: ImageBitmap,
  cx: Float,
  cy: Float,
  targetHeight: Float,
  alpha: Float = 1f,
) {
  val aspect = img.width.toFloat() / img.height.coerceAtLeast(1).toFloat()
  val drawH = targetHeight.roundToInt().coerceAtLeast(1)
  val drawW = (targetHeight * aspect).roundToInt().coerceAtLeast(1)
  drawImage(
    image = img,
    srcOffset = IntOffset.Zero,
    srcSize = IntSize(img.width, img.height),
    dstOffset = IntOffset((cx - drawW / 2f).roundToInt(), (cy - drawH / 2f).roundToInt()),
    dstSize = IntSize(drawW, drawH),
    alpha = alpha.coerceIn(0f, 1f),
  )
}

private fun DrawScope.drawHealthIconCompose(
  img: ImageBitmap,
  cx: Float,
  cy: Float,
  targetSize: Float,
  isLosing: Boolean,
  isWinning: Boolean = false,
  forceSingleFrame: Boolean = false,
) {
  val frameCount = when {
    forceSingleFrame -> 1
    img.width >= img.height * 2.65 -> 3
    img.width >= img.height * 1.75 -> 2
    else -> 1
  }
  val frameW = (img.width / frameCount).coerceAtLeast(1)
  val frameIdx = when {
    frameCount == 3 && isWinning -> 2
    frameCount >= 2 && isLosing -> 1
    else -> 0
  }
  val srcX = frameIdx * frameW
  val aspect = frameW.toFloat() / img.height.coerceAtLeast(1).toFloat()
  val drawH = targetSize.roundToInt().coerceAtLeast(1)
  val drawW = (targetSize * aspect).roundToInt().coerceAtLeast(1)
  drawImage(
    image = img,
    srcOffset = IntOffset(srcX.coerceIn(0, img.width - 1), 0),
    srcSize = IntSize(frameW.coerceIn(1, img.width - srcX.coerceIn(0, img.width - 1)), img.height.coerceIn(1, img.height)),
    dstOffset = IntOffset((cx - drawW / 2f).roundToInt(), (cy - drawH / 2f).roundToInt()),
    dstSize = IntSize(drawW, drawH),
  )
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
