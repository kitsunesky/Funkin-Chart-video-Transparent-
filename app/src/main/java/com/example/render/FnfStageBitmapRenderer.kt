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
import com.example.modchart.ModchartEngine
import com.example.model.CustomNoteskin
import com.example.model.FnfChart
import com.example.model.FnfDirection
import com.example.model.ModchartEvent
import com.example.model.NoteTypeOption
import com.example.model.SparrowSubTexture
import kotlin.math.abs

object FnfNotePalette {
  const val LEFT_PURPLE = 0xFFC24B99.toInt()
  const val DOWN_CYAN = 0xFF00FFFF.toInt()
  const val UP_GREEN = 0xFF12FA05.toInt()
  const val RIGHT_RED = 0xFFF9393F.toInt()
  const val HURT_CRIMSON = 0xFF6A040F.toInt()
  const val HURT_EDGE = 0xFFFF1E38.toInt()
  const val RECEPTOR_STROKE = 0xFF8C92AC.toInt()
  const val RECEPTOR_FILL = 0xFF2B2D3C.toInt()

  fun colorForDirection(dir: FnfDirection): Int =
    when (dir) {
      FnfDirection.LEFT -> LEFT_PURPLE
      FnfDirection.DOWN -> DOWN_CYAN
      FnfDirection.UP -> UP_GREEN
      FnfDirection.RIGHT -> RIGHT_RED
    }

  /** Normalized unit arrow polygon facing UP (rotated per direction). */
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
    noteskin: CustomNoteskin? = null,
  ): Bitmap {
    bitmap.eraseColor(Color.TRANSPARENT)

    val unitScale = (width / 1280f).coerceAtMost(height / 720f).coerceAtLeast(0.45f)
    val noteRadius = 46f * unitScale
    val spriteTargetPx = 108f * unitScale
    val laneSpacing = 112f * unitScale
    val strumY = if (downscroll) height - 120f * unitScale else 120f * unitScale
    val scrollSign = if (downscroll) -1f else 1f
    val pxPerMs = 0.45f * chart.speed.coerceAtLeast(0.5f) * unitScale

    val oppCenterX = if (showPlayer) width * 0.27f else width * 0.5f
    val bfCenterX = if (showOpponent) width * 0.73f else width * 0.5f

    val currentStep = chart.timeToStep(timeMs)
    val allNotes = chart.allNotesSorted()
    val skinBitmap = if (noteskin?.isReady == true) noteskin.bitmap else null

    fun laneBaseX(lane: Int): Float {
      val local = lane % 4
      val groupCenter = if (lane < 4) oppCenterX else bfCenterX
      return groupCenter + (local - 1.5f) * laneSpacing
    }

    // 1. Draw strum receptors
    for (lane in 0..7) {
      if (lane < 4 && !showOpponent) continue
      if (lane >= 4 && !showPlayer) continue

      val transform = ModchartEngine.evaluateLaneTransform(lane, timeMs, currentStep, events)
      if (transform.alpha <= 0.01f) continue

      val dir = FnfDirection.fromLane(lane)
      val baseX = laneBaseX(lane) + transform.offsetX * unitScale
      val baseY = strumY + transform.offsetY * unitScale

      val hitActive = allNotes.any {
        it.lane == lane &&
          (abs(it.strumTimeMs - timeMs) < 95.0 ||
            (it.sustainLengthMs > 0.0 &&
              timeMs >= it.strumTimeMs &&
              timeMs <= it.strumTimeMs + it.sustainLengthMs))
      }

      val alphaInt = (transform.alpha * 255f).toInt().coerceIn(0, 255)
      val dirSet = noteskin?.spriteSetFor(dir)
      val receptorSub = if (skinBitmap != null && dirSet != null) {
        if (hitActive) {
          noteskin.frameAt(dirSet.confirmReceptor, timeMs)
            ?: noteskin.frameAt(dirSet.pressReceptor, timeMs)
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
          targetSize = spriteTargetPx,
          angleDeg = transform.angleDeg,
          scaleX = transform.scaleX,
          scaleY = transform.scaleY,
          alphaInt = alphaInt,
          isHurt = false,
        )
      } else {
        val dirColor = FnfNotePalette.colorForDirection(dir)
        canvas.save()
        canvas.translate(baseX, baseY)
        canvas.rotate(transform.angleDeg + FnfNotePalette.rotationForDirection(dir))
        val popScale = if (hitActive) 1.12f else 1f
        canvas.scale(
          noteRadius * transform.scaleX * popScale,
          noteRadius * transform.scaleY * popScale,
        )

        fillPaint.color = if (hitActive) dirColor else FnfNotePalette.RECEPTOR_FILL
        fillPaint.alpha = if (hitActive) alphaInt else (alphaInt * 0.72f).toInt()
        canvas.drawPath(arrowPath, fillPaint)

        strokePaint.color = if (hitActive) Color.WHITE else FnfNotePalette.RECEPTOR_STROKE
        strokePaint.alpha = alphaInt
        strokePaint.strokeWidth = 0.14f
        canvas.drawPath(arrowPath, strokePaint)

        if (hitActive) {
          highlightPaint.alpha = (alphaInt * 0.45f).toInt()
          canvas.drawPath(innerPath, highlightPaint)
        }
        canvas.restore()
      }
    }

    // 2. Draw hold tails & tap notes within visible scroll window
    val maxLookAheadMs = (height / pxPerMs) + 600.0
    for (note in allNotes) {
      if (note.lane < 4 && !showOpponent) continue
      if (note.lane >= 4 && !showPlayer) continue

      val noteEndMs = note.strumTimeMs + note.sustainLengthMs
      if (noteEndMs < timeMs - 260.0 || note.strumTimeMs > timeMs + maxLookAheadMs) continue

      val transform = ModchartEngine.evaluateLaneTransform(note.lane, timeMs, currentStep, events)
      if (transform.alpha <= 0.01f) continue

      val dir = note.direction
      val isHurt = NoteTypeOption.fromRaw(note.noteType) == NoteTypeOption.HURT
      val mainColor = if (isHurt) FnfNotePalette.HURT_CRIMSON else FnfNotePalette.colorForDirection(dir)
      val edgeColor = if (isHurt) FnfNotePalette.HURT_EDGE else Color.BLACK
      val alphaInt = (transform.alpha * 255f).toInt().coerceIn(0, 255)

      val headTime = maxOf(note.strumTimeMs, timeMs)
      val dyHead = (headTime - timeMs).toFloat() * pxPerMs * scrollSign
      val noteX = laneBaseX(note.lane) + transform.offsetX * unitScale
      val noteY = strumY + transform.offsetY * unitScale + dyHead

      val dirSet = noteskin?.spriteSetFor(dir)

      // Sustain hold bar
      if (note.sustainLengthMs > 10.0 && noteEndMs > timeMs) {
        val tailDy = (noteEndMs - timeMs).toFloat() * pxPerMs * scrollSign
        val tailY = strumY + transform.offsetY * unitScale + tailDy
        val topY = minOf(noteY, tailY)
        val bottomY = maxOf(noteY, tailY)

        val pieceSub = if (skinBitmap != null && dirSet != null) dirSet.holdPiece.firstOrNull() else null
        val endSub = if (skinBitmap != null && dirSet != null) dirSet.holdEnd.firstOrNull() else null

        if (skinBitmap != null && pieceSub != null) {
          val holdW = 34f * unitScale * transform.scaleX
          val halfW = holdW / 2f
          val endCapH = if (endSub != null) (endSub.height.toFloat() / endSub.width.coerceAtLeast(1)) * holdW else 0f
          val bodyTop = if (downscroll) topY + endCapH else topY
          val bodyBottom = if (downscroll) bottomY else (bottomY - endCapH).coerceAtLeast(bodyTop)

          spritePaint.alpha = (alphaInt * 0.85f).toInt()
          spritePaint.colorFilter = if (isHurt) hurtFilter else null

          srcRect.set(pieceSub.x, pieceSub.y, pieceSub.x + pieceSub.width, pieceSub.y + pieceSub.height)
          dstRect.set(noteX - halfW, bodyTop, noteX + halfW, bodyBottom)
          canvas.drawBitmap(skinBitmap, srcRect, dstRect, spritePaint)

          if (endSub != null && endCapH > 1f) {
            srcRect.set(endSub.x, endSub.y, endSub.x + endSub.width, endSub.y + endSub.height)
            canvas.save()
            if (downscroll) {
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
          val halfHoldW = 14f * unitScale * transform.scaleX
          holdPaint.color = mainColor
          holdPaint.alpha = (alphaInt * 0.68f).toInt()
          tailRect.set(noteX - halfHoldW, topY, noteX + halfHoldW, bottomY)
          canvas.drawRoundRect(tailRect, halfHoldW, halfHoldW, holdPaint)

          strokePaint.color = edgeColor
          strokePaint.alpha = (alphaInt * 0.75f).toInt()
          strokePaint.strokeWidth = 3f * unitScale
          canvas.drawRoundRect(tailRect, halfHoldW, halfHoldW, strokePaint)
        }
      }

      // Draw note head
      if (note.strumTimeMs >= timeMs - 85.0) {
        val rawNoteDy = (note.strumTimeMs - timeMs).toFloat() * pxPerMs * scrollSign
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
            targetSize = spriteTargetPx,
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
          canvas.scale(noteRadius * transform.scaleX, noteRadius * transform.scaleY)

          fillPaint.color = mainColor
          fillPaint.alpha = alphaInt
          canvas.drawPath(arrowPath, fillPaint)

          highlightPaint.alpha = (alphaInt * 0.32f).toInt()
          canvas.drawPath(innerPath, highlightPaint)

          strokePaint.color = edgeColor
          strokePaint.alpha = alphaInt
          strokePaint.strokeWidth = 0.14f
          canvas.drawPath(arrowPath, strokePaint)
          canvas.restore()
        }
      }
    }

    return bitmap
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
      // Sparrow rotated="true" stores sprite rotated 90 deg CCW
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
