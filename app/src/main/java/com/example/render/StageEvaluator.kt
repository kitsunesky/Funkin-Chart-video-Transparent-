package com.example.render

import com.example.model.FnfChart
import com.example.model.FnfNote
import com.example.model.NoteTypeOption
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class LaneHitState(
  val isPressed: Boolean = false,
  val isHolding: Boolean = false,
  val hitStartMs: Double = 0.0,
  val isHurt: Boolean = false,
)

data class SplashVisualState(
  val active: Boolean = false,
  val progress: Float = 0f,
  val isHolding: Boolean = false,
  val isHurt: Boolean = false,
)

data class StageEventEffects(
  val camZoom: Float = 1f,
  val shakeX: Float = 0f,
  val shakeY: Float = 0f,
  val flashAlpha: Float = 0f,
  val bannerText: String? = null,
)

object StageEvaluator {

  fun evaluateLaneHit(
    lane: Int,
    allNotes: List<FnfNote>,
    timeMs: Double,
  ): LaneHitState {
    var bestHold: FnfNote? = null
    var bestTap: FnfNote? = null

    for (note in allNotes) {
      if (note.lane != lane) continue
      val endMs = note.strumTimeMs + note.sustainLengthMs
      if (note.sustainLengthMs > 10.0) {
        if (timeMs >= note.strumTimeMs - 8.0 && timeMs <= endMs) {
          bestHold = note
        }
      } else {
        val dt = timeMs - note.strumTimeMs
        if (dt >= -8.0 && dt <= 170.0) {
          bestTap = note
        }
      }
    }

    val chosen = bestHold ?: bestTap ?: return LaneHitState()
    return LaneHitState(
      isPressed = true,
      isHolding = bestHold != null,
      hitStartMs = chosen.strumTimeMs,
      isHurt = NoteTypeOption.fromRaw(chosen.noteType) == NoteTypeOption.HURT,
    )
  }

  fun evaluateLaneSplash(
    lane: Int,
    allNotes: List<FnfNote>,
    timeMs: Double,
  ): SplashVisualState {
    var latestNote: FnfNote? = null
    var activeHold: FnfNote? = null

    for (note in allNotes) {
      if (note.lane != lane) continue
      val dt = timeMs - note.strumTimeMs
      if (dt >= -8.0 && dt <= 310.0) {
        latestNote = note
      }
      if (note.sustainLengthMs > 10.0 && timeMs >= note.strumTimeMs - 8.0 && timeMs <= note.strumTimeMs + note.sustainLengthMs) {
        activeHold = note
      }
    }

    if (latestNote != null) {
      val dt = (timeMs - latestNote.strumTimeMs).coerceAtLeast(0.0)
      return SplashVisualState(
        active = true,
        progress = (dt / 310.0).toFloat().coerceIn(0f, 1f),
        isHolding = activeHold != null,
        isHurt = NoteTypeOption.fromRaw(latestNote.noteType) == NoteTypeOption.HURT,
      )
    }

    if (activeHold != null) {
      val cycle = ((timeMs - activeHold.strumTimeMs).coerceAtLeast(0.0) % 150.0) / 150.0
      return SplashVisualState(
        active = true,
        progress = cycle.toFloat().coerceIn(0f, 1f),
        isHolding = true,
        isHurt = NoteTypeOption.fromRaw(activeHold.noteType) == NoteTypeOption.HURT,
      )
    }

    return SplashVisualState()
  }

  /** Computes 0..2 FNF health (1.0 = 50% balanced) and current combo at timeMs. */
  fun evaluateHealthAndCombo(
    allNotes: List<FnfNote>,
    timeMs: Double,
  ): Pair<Float, Int> {
    var hp = 1.0f
    var combo = 0
    for (note in allNotes) {
      if (note.strumTimeMs > timeMs) break
      val isHurt = NoteTypeOption.fromRaw(note.noteType) == NoteTypeOption.HURT
      if (note.lane >= 4) {
        if (isHurt) {
          hp = (hp - 0.28f).coerceAtLeast(0.05f)
          combo = 0
        } else {
          val holdBonus = if (note.sustainLengthMs > 10.0) {
            val heldFrac = ((timeMs - note.strumTimeMs) / note.sustainLengthMs).coerceIn(0.0, 1.0).toFloat()
            0.04f * heldFrac
          } else {
            0f
          }
          hp = (hp + 0.045f + holdBonus).coerceAtMost(1.96f)
          combo++
        }
      } else {
        // Opponent notes gently pressure health toward center/left, capped safely
        if (hp > 0.3f) {
          hp = (hp - 0.015f).coerceAtLeast(0.3f)
        }
      }
    }
    return hp to combo
  }

  fun evaluateSongEvents(
    chart: FnfChart,
    timeMs: Double,
  ): StageEventEffects {
    var zoomAdd = 0f
    var shakeX = 0f
    var shakeY = 0f
    var flashAlpha = 0f
    var banner: String? = null

    for (ev in chart.events) {
      val dt = timeMs - ev.timeMs
      if (dt < 0.0 || dt > 1200.0) continue
      val key = ev.eventName.lowercase()
      when {
        key.contains("zoom") && dt <= 360.0 -> {
          val mag = ev.value1.toFloatOrNull()?.coerceIn(0.01f, 0.25f) ?: 0.04f
          val decay = (1.0 - dt / 360.0).toFloat()
          zoomAdd += mag * decay * 2.2f
        }
        key.contains("flash") && dt <= 420.0 -> {
          val alphaBase = ev.value1.toFloatOrNull()?.coerceIn(0.1f, 1.0f) ?: 0.7f
          flashAlpha = maxOf(flashAlpha, alphaBase * (1.0 - dt / 420.0).toFloat())
        }
        key.contains("shake") && dt <= 420.0 -> {
          val amp = (ev.value1.toFloatOrNull()?.coerceIn(0.005f, 0.1f) ?: 0.02f) * 320f
          val decay = (1.0 - dt / 420.0).toFloat()
          shakeX += sin(timeMs * 0.09).toFloat() * amp * decay
          shakeY += cos(timeMs * 0.11).toFloat() * amp * decay
        }
      }
      if (dt <= 950.0) {
        val extra = listOf(ev.value1, ev.value2).filter { it.isNotBlank() }.joinToString(" / ")
        banner = if (extra.isNotEmpty()) "${ev.eventName.uppercase()}: $extra" else ev.eventName.uppercase()
      }
    }

    return StageEventEffects(
      camZoom = (1f + zoomAdd).coerceIn(0.95f, 1.28f),
      shakeX = shakeX,
      shakeY = shakeY,
      flashAlpha = flashAlpha.coerceIn(0f, 0.85f),
      bannerText = banner,
    )
  }

  /** Computes (centerX, scaleMult, alphaMult) for each lane 0..7 supporting Middlescroll. */
  fun laneGeometry(
    lane: Int,
    width: Float,
    laneSpacing: Float,
    middlescroll: Boolean,
    showOpponent: Boolean,
    showPlayer: Boolean,
  ): Triple<Float, Float, Float> {
    val local = lane % 4
    val isPlayer = lane >= 4
    if (!middlescroll) {
      val oppCenterX = if (showPlayer) width * 0.27f else width * 0.5f
      val bfCenterX = if (showOpponent) width * 0.73f else width * 0.5f
      val cx = if (isPlayer) bfCenterX else oppCenterX
      return Triple(cx + (local - 1.5f) * laneSpacing, 1f, 1f)
    }

    // Middlescroll: Player strums centered at width * 0.5; Opponent split softly left/right
    return if (isPlayer) {
      Triple(width * 0.5f + (local - 1.5f) * laneSpacing, 1f, 1f)
    } else {
      val oppScale = 0.72f
      val oppSpacing = laneSpacing * oppScale
      val x = if (local < 2) {
        width * 0.13f + (local - 0.5f) * oppSpacing
      } else {
        width * 0.87f + (local - 2.5f) * oppSpacing
      }
      Triple(x, oppScale, 0.42f)
    }
  }
}
