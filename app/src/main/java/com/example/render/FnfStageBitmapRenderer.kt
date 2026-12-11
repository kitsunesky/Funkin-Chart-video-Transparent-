package com.example.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.example.modchart.ModchartEngine
import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomSplash
import com.example.model.FnfChart
import com.example.model.FnfDirection
import com.example.model.FnfNote
import com.example.model.ModchartEvent
import com.example.model.NoteTypeOption
import com.example.model.SparrowSubTexture
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object FnfNotePalette {
  const val LEFT_PURPLE = 0xFFC24B99.toInt()
  const val DOWN_CYAN = 0xFF00FFFF.toInt()
  const val UP_GREEN = 0xFF12FA05.toInt()
  const val RIGHT_RED = 0xFFF9393F.toInt()
  const val HURT_CRIMSON = 0xFF6A040F.toInt()
  const val HURT_EDGE = 0xFFFF1E38.toInt()
  const val RECEPTOR_STROKE = 0xFF8C92AC.toInt()
  const val RECEPTOR_FILL = 0xFF2B2D3C.toInt()
  const val HEALTH_OPP = 0xFFAF66CE.toInt()
  const val HEALTH_BF = 0xFF31B0D1.toInt()

  fun colorForDirection(dir: FnfDirection): Int =
    when (dir) {
      FnfDirection.LEFT -> LEFT_PURPLE
      FnfDirection.DOWN -> DOWN_CYAN
      FnfDirection.UP -> UP_GREEN
      FnfDirection.RIGHT -> RIGHT_RED
    }

  val UP_ARROW_POINTS =
    listOf(
      0.0f to -0.88f,
      0.86f to 0.02f,
      0.40f to 0.02f,
      0.40f to 0.84f,
      -0.40f to 0.84f,
      -0.40f to 0.02f,
      -0.86f to 0.02f,
    )

  fun rotationForDirection(dir: FnfDirection): Float =
    when (dir) {
      FnfDirection.LEFT -> -90f
      FnfDirection.DOWN -> 180f
      FnfDirection.UP -> 0f
      FnfDirection.RIGHT -> 90f
    }
}

class FnfStageBitmapRenderer(
  private val width: Int,
  private val height: Int,
) {
  val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
  private val canvas = Canvas(bitmap)

  private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeJoin = Paint.Join.ROUND
    strokeCap = Paint.Cap.ROUND
  }
  private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    color = Color.WHITE
  }
  private val holdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    textAlign = Paint.Align.CENTER
    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
  }
  private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val hurtFilter = ColorMatrixColorFilter(
    ColorMatrix(
      floatArrayOf(
        1.15f, 0f, 0f, 0f, 40f,
        0f, 0.18f, 0f, 0f, 0f,
        0f, 0f, 0.22f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
      )
    )
  )

  private val arrowPath = Path()
  private val innerPath = Path()
  private val tailRect = RectF()
  private val srcRect = Rect()
  private val dstRect = RectF()

  private var cachedChartRef: FnfChart? = null
  private var cachedNotes: List<FnfNote> = emptyList()
  private var cachedScroll: ScrollTimeline? = null

  init {
    buildUnitPaths()
  }

  private fun buildUnitPaths() {
    arrowPath.reset()
    innerPath.reset()
    FnfNotePalette.UP_ARROW_POINTS.forEachIndexed { idx, (x, y) ->
      if (idx == 0) {
        arrowPath.moveTo(x, y)
        innerPath.moveTo(x * 0.68f, y * 0.68f)
      } else {
        arrowPath.lineTo(x, y)
        innerPath.lineTo(x * 0.68f, y * 0.68f)
      }
    }
    arrowPath.close()
    innerPath.close()
  }

  fun renderFrame(
    chart: FnfChart,
    events: List<ModchartEvent>,
    timeMs: Double,
    downscroll: Boolean,
    showOpponent: Boolean,
    showPlayer: Boolean,
    middlescroll: Boolean = false,
    showHealthBar: Boolean = true,
    showSplashes: Boolean = true,
    noteskin: CustomNoteskin? = null,
    customSplash: CustomSplash? = null,
    customHud: CustomHudConfig = CustomHudConfig(),
  ): Bitmap {
    bitmap.eraseColor(Color.TRANSPARENT)

    if (cachedChartRef !== chart) {
      cachedChartRef = chart
      cachedNotes = chart.allNotesSorted()
      cachedScroll = ScrollTimeline.fromChart(chart)
    }
    val allNotes = cachedNotes
    val scrollTimeline = cachedScroll ?: ScrollTimeline.fromChart(chart)

    val unitScale = (width / 1280f).coerceAtMost(height / 720f).coerceAtLeast(0.45f)
    val noteRadius = 46f * unitScale
    val spriteTargetPx = 108f * unitScale
    val laneSpacing = 112f * unitScale
    val currentStep = chart.timeToStep(timeMs)
    val layoutState = ModchartEngine.evaluateLayoutState(currentStep, downscroll, middlescroll, events)
    val effDownscroll = layoutState.downscroll
    val strumY = (120f * unitScale) + ((height - 135f * unitScale) - (120f * unitScale)) * layoutState.downscrollBlend
    val scrollSign = if (effDownscroll) -1f else 1f
    val minPxPerMs = 0.45f * scrollTimeline.speedAt(timeMs).toFloat().coerceAtLeast(0.35f) * unitScale

    val skinBitmap = if (noteskin?.isReady == true) noteskin.bitmap else null
    val splashBitmap = if (customSplash?.isReady == true) customSplash.bitmap else null
    val songEffects = StageEvaluator.evaluateSongEvents(chart, timeMs)

    canvas.save()
    canvas.translate(width / 2f + songEffects.shakeX * unitScale, height / 2f + songEffects.shakeY * unitScale)
    canvas.scale(songEffects.camZoom, songEffects.camZoom)
    canvas.translate(-width / 2f, -height / 2f)

    // 1. Draw strum receptors
    for (lane in 0..7) {
      if (lane < 4 && !showOpponent) continue
      if (lane >= 4 && !showPlayer) continue

      val (laneX, laneScaleMult, laneAlphaMult) = StageEvaluator.laneGeometryBlended(
        lane = lane,
        width = width.toFloat(),
        laneSpacing = laneSpacing,
        middlescrollBlend = layoutState.middlescrollBlend,
        showOpponent = showOpponent,
        showPlayer = showPlayer,
      )

      val transform = ModchartEngine.evaluateLaneTransform(lane, timeMs, currentStep, events)
      val effectiveAlpha = (transform.alpha * laneAlphaMult).coerceIn(0f, 1f)
      if (!transform.strumsVisible || effectiveAlpha <= 0.01f) continue

      val dir = FnfDirection.fromLane(lane)
      val baseX = laneX + transform.offsetX * unitScale
      val baseY = strumY + transform.offsetY * unitScale
      val hitState = StageEvaluator.evaluateLaneHit(lane, allNotes, timeMs)
      val alphaInt = (effectiveAlpha * 255f).toInt().coerceIn(0, 255)
      val holdPulse = if (hitState.isHolding) 1.08f + 0.06f * sin((timeMs * 0.025).toFloat()) else 1.15f
      val pressScale = if (hitState.isPressed) holdPulse else 1f

      val dirSet = noteskin?.spriteSetFor(dir)
      val animTime = if (hitState.isPressed) (timeMs - hitState.hitStartMs).coerceAtLeast(0.0) else timeMs
      val receptorSub = if (skinBitmap != null && dirSet != null) {
        if (hitState.isPressed) {
          noteskin.frameAt(dirSet.confirmReceptor, animTime)
            ?: noteskin.frameAt(dirSet.pressReceptor, animTime)
            ?: noteskin.frameAt(dirSet.idleReceptor, timeMs)
        } else {
          noteskin.frameAt(dirSet.idleReceptor, timeMs)
        }
      } else {
        null
      }

      if (skinBitmap != null && receptorSub != null) {
        drawSparrowSprite(
          sheet = skinBitmap,
          sub = receptorSub,
          cx = baseX,
          cy = baseY,
          targetSize = spriteTargetPx * laneScaleMult * pressScale,
          angleDeg = transform.angleDeg,
          scaleX = transform.scaleX,
          scaleY = transform.scaleY,
          alphaInt = alphaInt,
          isHurt = false,
        )
      } else {
        val dirColor = if (hitState.isHurt) FnfNotePalette.HURT_EDGE else FnfNotePalette.colorForDirection(dir)
        canvas.save()
        canvas.translate(baseX, baseY)
        canvas.rotate(transform.angleDeg + FnfNotePalette.rotationForDirection(dir))
        canvas.scale(
          noteRadius * laneScaleMult * transform.scaleX * pressScale,
          noteRadius * laneScaleMult * transform.scaleY * pressScale,
        )

        fillPaint.color = if (hitState.isPressed) dirColor else FnfNotePalette.RECEPTOR_FILL
        fillPaint.alpha = if (hitState.isPressed) alphaInt else (alphaInt * 0.72f).toInt()
        canvas.drawPath(arrowPath, fillPaint)

        strokePaint.color = if (hitState.isPressed) Color.WHITE else FnfNotePalette.RECEPTOR_STROKE
        strokePaint.alpha = alphaInt
        strokePaint.strokeWidth = 0.14f
        canvas.drawPath(arrowPath, strokePaint)

        if (hitState.isPressed) {
          highlightPaint.alpha = (alphaInt * 0.55f).toInt()
          canvas.drawPath(innerPath, highlightPaint)
        }
        canvas.restore()
      }
    }

    // 2. Draw hold tails & tap notes using smooth ScrollTimeline integral
    val maxLookAheadMs = (height / minPxPerMs.coerceAtLeast(0.15f)) + 1600.0
    for (note in allNotes) {
      if (note.lane < 4 && !showOpponent) continue
      if (note.lane >= 4 && !showPlayer) continue

      val noteEndMs = note.strumTimeMs + note.sustainLengthMs
      if (noteEndMs < timeMs - 260.0 || note.strumTimeMs > timeMs + maxLookAheadMs) continue
      if (!songEffects.notesVisible[note.lane]) continue

      val (laneX, laneScaleMult, laneAlphaMult) = StageEvaluator.laneGeometryBlended(
        lane = note.lane,
        width = width.toFloat(),
        laneSpacing = laneSpacing,
        middlescrollBlend = layoutState.middlescrollBlend,
        showOpponent = showOpponent,
        showPlayer = showPlayer,
      )

      val transform = ModchartEngine.evaluateLaneTransform(note.lane, timeMs, currentStep, events)
      val effectiveAlpha = (transform.noteAlpha * songEffects.noteAlphaMult[note.lane] * laneAlphaMult).coerceIn(0f, 1f)
      if (!transform.notesVisible || effectiveAlpha <= 0.01f) continue

      val dir = note.direction
      val isHurt = NoteTypeOption.fromRaw(note.noteType) == NoteTypeOption.HURT
      val mainColor = if (isHurt) FnfNotePalette.HURT_CRIMSON else FnfNotePalette.colorForDirection(dir)
      val edgeColor = if (isHurt) FnfNotePalette.HURT_EDGE else Color.BLACK
      val alphaInt = (effectiveAlpha * 255f).toInt().coerceIn(0, 255)

      val headTime = maxOf(note.strumTimeMs, timeMs)
      val dyHead = scrollTimeline.offsetPx(headTime, timeMs, unitScale) * scrollSign
      val noteX = laneX + transform.offsetX * unitScale
      val noteY = strumY + transform.offsetY * unitScale + dyHead

      val dirSet = noteskin?.spriteSetFor(dir)

      // Sustain hold bar (clipped cleanly at receptor while holding!)
      if (note.sustainLengthMs > 10.0 && noteEndMs > timeMs) {
        val tailDy = scrollTimeline.offsetPx(noteEndMs, timeMs, unitScale) * scrollSign
        val tailY = strumY + transform.offsetY * unitScale + tailDy
        val topY = minOf(noteY, tailY)
        val bottomY = maxOf(noteY, tailY)
        val totalSpan = (bottomY - topY).coerceAtLeast(1f)

        val pieceSub = if (skinBitmap != null && dirSet != null) dirSet.holdPiece.firstOrNull() else null
        val endSub = if (skinBitmap != null && dirSet != null) dirSet.holdEnd.firstOrNull() else null

        if (skinBitmap != null && pieceSub != null) {
          val holdW = 36f * unitScale * laneScaleMult * transform.scaleX
          val halfW = holdW / 2f
          val rawEndH = if (endSub != null) (endSub.height.toFloat() / endSub.width.coerceAtLeast(1)) * holdW else 0f
          val endCapH = minOf(rawEndH, totalSpan)
          val bodyTop = if (effDownscroll) topY + endCapH else topY
          val bodyBottom = if (effDownscroll) bottomY else (bottomY - endCapH).coerceAtLeast(bodyTop)

          spritePaint.alpha = (alphaInt * 0.88f).toInt()
          spritePaint.colorFilter = if (isHurt) hurtFilter else null

          if (bodyBottom > bodyTop + 1f) {
            srcRect.set(pieceSub.x, pieceSub.y, pieceSub.x + pieceSub.width, pieceSub.y + pieceSub.height)
            dstRect.set(noteX - halfW, bodyTop, noteX + halfW, bodyBottom)
            canvas.drawBitmap(skinBitmap, srcRect, dstRect, spritePaint)
          }

          if (endSub != null && endCapH > 1f) {
            srcRect.set(endSub.x, endSub.y, endSub.x + endSub.width, endSub.y + endSub.height)
            canvas.save()
            if (effDownscroll) {
              dstRect.set(noteX - halfW, topY, noteX + halfW, topY + endCapH)
              canvas.scale(1f, -1f, noteX, topY + endCapH / 2f)
            } else {
              dstRect.set(noteX - halfW, bottomY - endCapH, noteX + halfW, bottomY)
            }
            canvas.drawBitmap(skinBitmap, srcRect, dstRect, spritePaint)
            canvas.restore()
          }
          spritePaint.colorFilter = null
        } else {
          val halfHoldW = 16f * unitScale * laneScaleMult * transform.scaleX
          holdPaint.color = mainColor
          holdPaint.alpha = (alphaInt * 0.76f).toInt()
          tailRect.set(noteX - halfHoldW, topY, noteX + halfHoldW, bottomY)
          canvas.drawRoundRect(tailRect, halfHoldW, halfHoldW, holdPaint)

          highlightPaint.alpha = (alphaInt * 0.35f).toInt()
          tailRect.set(noteX - halfHoldW * 0.4f, topY + 2f, noteX + halfHoldW * 0.4f, (bottomY - 2f).coerceAtLeast(topY + 2f))
          canvas.drawRoundRect(tailRect, halfHoldW * 0.4f, halfHoldW * 0.4f, highlightPaint)

          strokePaint.color = edgeColor
          strokePaint.alpha = (alphaInt * 0.82f).toInt()
          strokePaint.strokeWidth = 2.5f * unitScale
          tailRect.set(noteX - halfHoldW, topY, noteX + halfHoldW, bottomY)
          canvas.drawRoundRect(tailRect, halfHoldW, halfHoldW, strokePaint)
        }
      }

      // Draw note head until strummed
      if (note.strumTimeMs >= timeMs - 15.0) {
        val rawNoteDy = scrollTimeline.offsetPx(note.strumTimeMs, timeMs, unitScale) * scrollSign
        val headY = strumY + transform.offsetY * unitScale + rawNoteDy
        val noteSub = if (skinBitmap != null && dirSet != null) {
          noteskin.frameAt(dirSet.noteArrow, timeMs)
        } else {
          null
        }

        if (skinBitmap != null && noteSub != null) {
          drawSparrowSprite(
            sheet = skinBitmap,
            sub = noteSub,
            cx = noteX,
            cy = headY,
            targetSize = spriteTargetPx * laneScaleMult,
            angleDeg = transform.angleDeg,
            scaleX = transform.scaleX,
            scaleY = transform.scaleY,
            alphaInt = alphaInt,
            isHurt = isHurt,
          )
        } else {
          canvas.save()
          canvas.translate(noteX, headY)
          canvas.rotate(transform.angleDeg + FnfNotePalette.rotationForDirection(dir))
          canvas.scale(noteRadius * laneScaleMult * transform.scaleX, noteRadius * laneScaleMult * transform.scaleY)

          fillPaint.color = mainColor
          fillPaint.alpha = alphaInt
          canvas.drawPath(arrowPath, fillPaint)

          highlightPaint.alpha = (alphaInt * 0.36f).toInt()
          canvas.drawPath(innerPath, highlightPaint)

          strokePaint.color = edgeColor
          strokePaint.alpha = alphaInt
          strokePaint.strokeWidth = 0.14f
          canvas.drawPath(arrowPath, strokePaint)
          canvas.restore()
        }
      }
    }

    // 3. Draw Custom or Vector Note Splashes & Hold Sparks
    if (showSplashes) {
      for (lane in 0..7) {
        if (lane < 4 && !showOpponent) continue
        if (lane >= 4 && !showPlayer) continue

        val splash = StageEvaluator.evaluateLaneSplash(lane, allNotes, timeMs)
        if (!splash.active) continue

        val (laneX, laneScaleMult, laneAlphaMult) = StageEvaluator.laneGeometryBlended(
          lane = lane,
          width = width.toFloat(),
          laneSpacing = laneSpacing,
          middlescrollBlend = layoutState.middlescrollBlend,
          showOpponent = showOpponent,
          showPlayer = showPlayer,
        )
        val transform = ModchartEngine.evaluateLaneTransform(lane, timeMs, currentStep, events)
        val effectiveAlpha = (transform.alpha * laneAlphaMult).coerceIn(0f, 1f)
        if (!transform.strumsVisible || effectiveAlpha <= 0.01f) continue

        val dir = FnfDirection.fromLane(lane)
        val cx = laneX + transform.offsetX * unitScale
        val cy = strumY + transform.offsetY * unitScale
        val p = splash.progress
        val fade = (1f - p).coerceIn(0f, 1f) * effectiveAlpha

        val splashSub = if (splashBitmap != null && customSplash != null) {
          customSplash.splashFrameAt(dir, p)
        } else {
          null
        }

        if (splashBitmap != null && splashSub != null) {
          drawSparrowSprite(
            sheet = splashBitmap,
            sub = splashSub,
            cx = cx,
            cy = cy,
            targetSize = spriteTargetPx * 2.15f * laneScaleMult,
            angleDeg = transform.angleDeg,
            scaleX = transform.scaleX,
            scaleY = transform.scaleY,
            alphaInt = (fade.coerceAtLeast(0.15f) * 255f).toInt().coerceIn(0, 255),
            isHurt = splash.isHurt,
          )
        } else {
          val dirColor = if (splash.isHurt) FnfNotePalette.HURT_EDGE else FnfNotePalette.colorForDirection(dir)
          val ringR = (36f + p * 54f) * unitScale * laneScaleMult
          strokePaint.color = dirColor
          strokePaint.alpha = (fade * 220f).toInt().coerceIn(0, 255)
          strokePaint.strokeWidth = (8f * (1f - p * 0.7f)) * unitScale
          canvas.drawCircle(cx, cy, ringR, strokePaint)

          highlightPaint.alpha = (fade * 140f).toInt().coerceIn(0, 255)
          canvas.drawCircle(cx, cy, (28f + p * 18f) * unitScale * laneScaleMult, highlightPaint)

          val sparkCount = 6
          val dist = (24f + p * 68f) * unitScale * laneScaleMult
          val sparkR = (8.5f * (1f - p * 0.55f)) * unitScale * laneScaleMult
          for (k in 0 until sparkCount) {
            val ang = (k * (2.0 * PI / sparkCount)) + (lane * 0.4) + (if (splash.isHolding) p * 1.2 else 0.0)
            val sx = cx + cos(ang).toFloat() * dist
            val sy = cy + sin(ang).toFloat() * dist
            fillPaint.color = if (k % 2 == 0) dirColor else Color.WHITE
            fillPaint.alpha = (fade * 255f).toInt().coerceIn(0, 255)
            canvas.drawCircle(sx, sy, sparkR, fillPaint)
          }
        }
      }
    }

    canvas.restore()

    // 4. Optional Custom 2021 FNF Health Bar, Icons, Time Bar, Score & Rating HUD
    if (showHealthBar) {
      drawCustomHudOverlay(chart, allNotes, timeMs, effDownscroll, unitScale, customHud, songEffects)
    }

    // 5. Event Flash & Event Banner
    if (songEffects.flashAlpha > 0.01f) {
      fillPaint.color = Color.WHITE
      fillPaint.alpha = (songEffects.flashAlpha * 255f).toInt().coerceIn(0, 220)
      canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
    }
    val banner = songEffects.bannerText
    if (banner != null) {
      textPaint.textSize = 20f * unitScale
      textPaint.color = 0xFFF9D423.toInt()
      val bannerY = if (effDownscroll) height - 30f * unitScale else 36f * unitScale
      canvas.drawText(banner, width / 2f, bannerY, textPaint)
    }

    return bitmap
  }

  private fun formatClock(ms: Double): String {
    val totalSec = (ms / 1000.0).toInt().coerceAtLeast(0)
    return "${totalSec / 60}:${String.format(Locale.US, "%02d", totalSec % 60)}"
  }

  private fun drawCustomHudOverlay(
    chart: FnfChart,
    allNotes: List<FnfNote>,
    timeMs: Double,
    downscroll: Boolean,
    unitScale: Float,
    hud: CustomHudConfig,
    songEffects: StageEventEffects,
  ) {
    val stats = StageEvaluator.evaluateHudStats(allNotes, timeMs, hud.healthDrain)
    val fontScale = hud.statsFontScale.coerceIn(0.6f, 1.8f)
    val statsTypeface = hud.resolveTypeface()
    val defaultTypeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    val oppBarCol = StageEvaluator.resolveCharacterColorArgb(songEffects.oppIconOverride, hud.oppBarColorArgb)
    val bfBarCol = StageEvaluator.resolveCharacterColorArgb(songEffects.bfIconOverride, hud.bfBarColorArgb)
    val barW = (560f * unitScale * hud.healthBarLengthScale.coerceIn(0.35f, 1.85f)).coerceIn(100f, width * 0.94f)
    val barH = 18f * unitScale * hud.healthBarHeightScale.coerceIn(0.5f, 2.2f)
    val centerX = width / 2f
    val barY = if (downscroll) 48f * unitScale else height - 62f * unitScale
    val left = centerX - barW / 2f
    val right = centerX + barW / 2f
    val oppRatio = (1f - stats.hp / 2f).coerceIn(0.03f, 0.97f)
    val splitX = left + barW * oppRatio

    // Song Time Bar
    if (hud.showTimeBar) {
      val totalMs = chart.totalDurationMs()
      val frac = (timeMs / totalMs).toFloat().coerceIn(0f, 1f)
      val tbW = 300f * unitScale
      val tbH = 14f * unitScale
      val tbLeft = centerX - tbW / 2f
      val tbY = if (downscroll) height - 36f * unitScale else 22f * unitScale

      fillPaint.color = Color.BLACK
      fillPaint.alpha = 215
      tailRect.set(tbLeft - 3f * unitScale, tbY - 3f * unitScale, tbLeft + tbW + 3f * unitScale, tbY + tbH + 3f * unitScale)
      canvas.drawRoundRect(tailRect, 8f * unitScale, 8f * unitScale, fillPaint)

      fillPaint.color = bfBarCol
      fillPaint.alpha = 255
      tailRect.set(tbLeft, tbY, tbLeft + tbW * frac, tbY + tbH)
      canvas.drawRoundRect(tailRect, 6f * unitScale, 6f * unitScale, fillPaint)

      textPaint.typeface = statsTypeface
      textPaint.textSize = 11f * unitScale * fontScale.coerceAtMost(1.35f)
      textPaint.color = hud.statsFontColorArgb
      canvas.drawText(
        "${chart.songName.uppercase()}  ${formatClock(timeMs)} / ${formatClock(totalMs)}",
        centerX,
        tbY + tbH - 2.5f * unitScale,
        textPaint,
      )
      textPaint.typeface = defaultTypeface
    }

    // Black Health Bar frame
    fillPaint.color = Color.BLACK
    fillPaint.alpha = 235
    tailRect.set(left - 4f * unitScale, barY - 4f * unitScale, right + 4f * unitScale, barY + barH + 4f * unitScale)
    canvas.drawRoundRect(tailRect, 6f * unitScale, 6f * unitScale, fillPaint)

    // Opp & BF fills
    fillPaint.color = oppBarCol
    fillPaint.alpha = 255
    canvas.drawRect(left, barY, splitX, barY + barH, fillPaint)

    fillPaint.color = bfBarCol
    canvas.drawRect(splitX, barY, right, barY + barH, fillPaint)

    // Beat bump & tilt for icons
    val bop = StageEvaluator.computeIconBop(timeMs, chart.effectiveBpmAt(timeMs), hud)
    val iconCenterY = barY + barH / 2f
    val iconScaleMult = hud.iconSizeScale.coerceIn(0.45f, 2.4f)
    val iconSize = 68f * unitScale * iconScaleMult * bop.scale
    val iconGap = 30f * unitScale * iconScaleMult.coerceAtLeast(0.8f)

    val oppLosing = stats.hp >= 1.6f
    val oppWinning = stats.hp <= 0.4f
    val bfLosing = stats.hp <= 0.4f
    val bfWinning = stats.hp >= 1.6f

    // Opponent icon (supports Change Icon override, separate win/lose, or 2/3-frame strip)
    val p2X = splitX - iconGap
    val oppCustom = when {
      songEffects.oppIconOverride != null && hud.oppAltIconBitmap != null -> hud.oppAltIconBitmap to true
      oppWinning && hud.oppWinningIconBitmap != null -> hud.oppWinningIconBitmap to true
      oppLosing && hud.oppLosingIconBitmap != null -> hud.oppLosingIconBitmap to true
      else -> hud.oppIconBitmap to false
    }
    canvas.save()
    canvas.rotate(bop.oppTiltDeg, p2X, iconCenterY)
    if (oppCustom.first != null && (songEffects.oppIconOverride == null || hud.oppAltIconBitmap != null)) {
      drawHealthIconBitmap(
        bmp = oppCustom.first!!,
        cx = p2X,
        cy = iconCenterY,
        targetSize = iconSize,
        isLosing = if (oppCustom.second) false else oppLosing,
        isWinning = if (oppCustom.second) false else oppWinning,
        forceSingleFrame = oppCustom.second,
      )
    } else {
      val iconR = 22f * unitScale * iconScaleMult * bop.scale
      fillPaint.color = oppBarCol
      canvas.drawCircle(p2X, iconCenterY, iconR, fillPaint)
      strokePaint.color = Color.BLACK
      strokePaint.alpha = 255
      strokePaint.strokeWidth = 3f * unitScale
      canvas.drawCircle(p2X, iconCenterY, iconR, strokePaint)
      textPaint.textSize = 13f * unitScale * iconScaleMult
      textPaint.color = Color.BLACK
      val p2Text = (songEffects.oppIconOverride ?: chart.player2).take(3).uppercase()
      canvas.drawText(p2Text, p2X, iconCenterY + 5f * unitScale * iconScaleMult, textPaint)
    }
    canvas.restore()

    // Player icon
    val p1X = splitX + iconGap
    val bfCustom = when {
      songEffects.bfIconOverride != null && hud.bfAltIconBitmap != null -> hud.bfAltIconBitmap to true
      bfWinning && hud.bfWinningIconBitmap != null -> hud.bfWinningIconBitmap to true
      bfLosing && hud.bfLosingIconBitmap != null -> hud.bfLosingIconBitmap to true
      else -> hud.bfIconBitmap to false
    }
    canvas.save()
    canvas.rotate(bop.bfTiltDeg, p1X, iconCenterY)
    if (bfCustom.first != null && (songEffects.bfIconOverride == null || hud.bfAltIconBitmap != null)) {
      drawHealthIconBitmap(
        bmp = bfCustom.first!!,
        cx = p1X,
        cy = iconCenterY,
        targetSize = iconSize,
        isLosing = if (bfCustom.second) false else bfLosing,
        isWinning = if (bfCustom.second) false else bfWinning,
        forceSingleFrame = bfCustom.second,
      )
    } else {
      val iconR = 22f * unitScale * iconScaleMult * bop.scale
      fillPaint.color = bfBarCol
      canvas.drawCircle(p1X, iconCenterY, iconR, fillPaint)
      strokePaint.color = Color.BLACK
      strokePaint.alpha = 255
      strokePaint.strokeWidth = 3f * unitScale
      canvas.drawCircle(p1X, iconCenterY, iconR, strokePaint)
      textPaint.textSize = 13f * unitScale * iconScaleMult
      textPaint.color = Color.BLACK
      val p1Text = (songEffects.bfIconOverride ?: chart.player1).take(3).uppercase()
      canvas.drawText(p1Text, p1X, iconCenterY + 5f * unitScale * iconScaleMult, textPaint)
    }
    canvas.restore()

    val popup = hud.customRatingPopup

    // Score & Rating strip (supports individual 0..9 score PNG digits or classic text)
    if (hud.showScoreText) {
      if (popup.enabled && popup.detectedIndividualDigitsCount > 0) {
        val scoreDigits = stats.score.toString()
        val digitStep = 22f * unitScale
        val scoreY = barY + barH + 24f * unitScale
        val scoreStartX = centerX - ((scoreDigits.length - 1) * digitStep) / 2f
        scoreDigits.forEachIndexed { idx, ch ->
          val dBmp = popup.digitPngBitmaps[ch.digitToInt()]
          if (dBmp != null) {
            drawIndividualBitmap(dBmp, scoreStartX + idx * digitStep, scoreY, 24f * unitScale, 255)
          }
        }
      } else {
        val prefix = if (hud.customHudTitle.isNotBlank()) "${hud.customHudTitle.trim()} | " else ""
        textPaint.typeface = statsTypeface
        textPaint.textSize = 14f * unitScale * fontScale
        textPaint.color = hud.statsFontColorArgb
        val text = "${prefix}Score: ${stats.score} | Misses: ${stats.misses} | Rating: ${stats.ratingLabel} (${stats.accuracyPct.toInt()}%)"
        canvas.drawText(text, centerX, barY + barH + 24f * unitScale, textPaint)
        textPaint.typeface = defaultTypeface
      }
    }

    // Hit Rating & Combo Popup (Individual PNGs per rating including Miss -> Sparrow XML -> Text)
    if (hud.showRatingPopup && stats.lastHitAgeMs <= 520.0 && (stats.combo > 0 || stats.ratingLabel == "Miss")) {
      val p = (stats.lastHitAgeMs / 520.0).toFloat().coerceIn(0f, 1f)
      val fade = (1f - (p - 0.55f).coerceAtLeast(0f) / 0.45f).coerceIn(0f, 1f)
      val alphaInt = (fade * 255f).toInt().coerceIn(0, 255)
      val secT = (stats.lastHitAgeMs / 1000.0).toFloat()
      val hopY = (-165f * secT + 310f * secT * secT) * unitScale
      val popCx = width * 0.56f
      val popCy = height * 0.44f + hopY

      val indBmp = if (popup.enabled) popup.individualRatingBitmap(stats.ratingLabel) else null
      if (indBmp != null) {
        drawIndividualBitmap(indBmp, popCx, popCy, 108f * unitScale, alphaInt)
      } else if (popup.isSheetReady && popup.bitmap != null) {
        val ratingSub = popup.frameForRating(stats.ratingLabel, stats.lastHitAgeMs)
        if (ratingSub != null) {
          drawSparrowSprite(
            sheet = popup.bitmap,
            sub = ratingSub,
            cx = popCx,
            cy = popCy,
            targetSize = 165f * unitScale,
            angleDeg = 0f,
            scaleX = 1f,
            scaleY = 1f,
            alphaInt = alphaInt,
            isHurt = false,
          )
        }
      } else {
        textPaint.typeface = statsTypeface
        textPaint.textSize = 26f * unitScale * fontScale
        textPaint.color = if (stats.ratingLabel == "Miss") 0xFFFF2B56.toInt() else hud.statsFontColorArgb
        textPaint.alpha = alphaInt
        val txt = if (stats.ratingLabel == "Miss") "MISS" else "${stats.ratingLabel.uppercase()}  ${stats.combo}x"
        canvas.drawText(txt, centerX, height * 0.48f + hopY, textPaint)
        textPaint.alpha = 255
        textPaint.typeface = defaultTypeface
      }

      if (stats.combo > 0 && popup.enabled && (popup.detectedIndividualDigitsCount > 0 || (popup.isSheetReady && popup.detectedDigitsCount > 0))) {
        val digitsStr = stats.combo.toString().padStart(3, '0')
        val stepDigit = 36f * unitScale
        val startX = popCx - ((digitsStr.length - 1) * stepDigit) / 2f
        digitsStr.forEachIndexed { idx, ch ->
          val d = ch.digitToInt()
          val dBmp = popup.digitPngBitmaps[d]
          if (dBmp != null) {
            drawIndividualBitmap(dBmp, startX + idx * stepDigit, popCy + 58f * unitScale, 46f * unitScale, alphaInt)
          } else if (popup.isSheetReady && popup.bitmap != null) {
            val dSub = popup.frameForDigit(d, stats.lastHitAgeMs)
            if (dSub != null) {
              drawSparrowSprite(
                sheet = popup.bitmap,
                sub = dSub,
                cx = startX + idx * stepDigit,
                cy = popCy + 58f * unitScale,
                targetSize = 52f * unitScale,
                angleDeg = 0f,
                scaleX = 1f,
                scaleY = 1f,
                alphaInt = alphaInt,
                isHurt = false,
              )
            }
          }
        }
      }
    }
  }

  private fun drawIndividualBitmap(
    bmp: Bitmap,
    cx: Float,
    cy: Float,
    targetHeight: Float,
    alphaInt: Int,
  ) {
    srcRect.set(0, 0, bmp.width, bmp.height)
    val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
    val drawH = targetHeight
    val drawW = targetHeight * aspect
    dstRect.set(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f)
    spritePaint.alpha = alphaInt.coerceIn(0, 255)
    spritePaint.colorFilter = null
    canvas.drawBitmap(bmp, srcRect, dstRect, spritePaint)
  }

  private fun drawHealthIconBitmap(
    bmp: Bitmap,
    cx: Float,
    cy: Float,
    targetSize: Float,
    isLosing: Boolean,
    isWinning: Boolean = false,
    forceSingleFrame: Boolean = false,
  ) {
    val frameCount = when {
      forceSingleFrame -> 1
      bmp.width >= bmp.height * 2.65 -> 3
      bmp.width >= bmp.height * 1.75 -> 2
      else -> 1
    }
    val frameW = (bmp.width / frameCount).coerceAtLeast(1)
    val frameIdx = when {
      frameCount == 3 && isWinning -> 2
      frameCount >= 2 && isLosing -> 1
      else -> 0
    }
    val srcX = frameIdx * frameW
    srcRect.set(srcX, 0, (srcX + frameW).coerceAtMost(bmp.width), bmp.height)
    val aspect = frameW.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
    val drawH = targetSize
    val drawW = targetSize * aspect
    dstRect.set(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f)
    spritePaint.alpha = 255
    spritePaint.colorFilter = null
    canvas.drawBitmap(bmp, srcRect, dstRect, spritePaint)
  }

  private fun drawSparrowSprite(
    sheet: Bitmap,
    sub: SparrowSubTexture,
    cx: Float,
    cy: Float,
    targetSize: Float,
    angleDeg: Float,
    scaleX: Float,
    scaleY: Float,
    alphaInt: Int,
    isHurt: Boolean,
  ) {
    val maxDim = maxOf(sub.frameWidth, sub.frameHeight).coerceAtLeast(1).toFloat()
    val normScale = targetSize / maxDim

    srcRect.set(
      sub.x.coerceIn(0, sheet.width - 1),
      sub.y.coerceIn(0, sheet.height - 1),
      (sub.x + sub.width).coerceIn(1, sheet.width),
      (sub.y + sub.height).coerceIn(1, sheet.height),
    )

    spritePaint.alpha = alphaInt
    spritePaint.colorFilter = if (isHurt) hurtFilter else null

    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(angleDeg)
    canvas.scale(scaleX * normScale, scaleY * normScale)

    val left = -sub.frameWidth / 2f - sub.frameX
    val top = -sub.frameHeight / 2f - sub.frameY
    if (sub.rotated) {
      canvas.translate(left + sub.height / 2f, top + sub.width / 2f)
      canvas.rotate(90f)
      dstRect.set(-sub.width / 2f, -sub.height / 2f, sub.width / 2f, sub.height / 2f)
    } else {
      dstRect.set(left, top, left + sub.width, top + sub.height)
    }

    canvas.drawBitmap(sheet, srcRect, dstRect, spritePaint)
    canvas.restore()
    spritePaint.colorFilter = null
  }
}
