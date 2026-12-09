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
  val noteAlphaMult: FloatArray = FloatArray(8) { 1f },
  val notesVisible: BooleanArray = BooleanArray(8) { true },
)

data class HudStats(
  val hp: Float = 1.0f,
  val combo: Int = 0,
  val score: Int = 0,
  val misses: Int = 0,
  val accuracyPct: Float = 100f,
  val ratingLabel: String = "Sick!!",
  val lastHitAgeMs: Double = 9999.0,
)

/**
 * Continuous analytical integral of visual scroll velocity so notes never stutter, lag, or
 * teleport when Change Scroll Speed or Change BPM events trigger.
 *
 * Position S(t) satisfies dS/dt = 0.45 * speed(t), so distance between target note time
 * and current playhead time is simply S(noteTimeMs) - S(currentTimeMs), guaranteed 0 at hit!
 */
class ScrollTimeline(
  baseSpeed: Float,
  segments: List<SpeedSegment>,
) {
  data class SpeedSegment(
    val startMs: Double,
    val endMs: Double,
    val startSpeed: Double,
    val endSpeed: Double,
    val baseIntegral: Double,
  )

  private val baseSpd = baseSpeed.coerceIn(0.2f, 10f).toDouble()
  private val segs: List<SpeedSegment> = segments

  fun speedAt(timeMs: Double): Double {
    if (segs.isEmpty() || timeMs <= 0.0) return baseSpd
    for (seg in segs) {
      if (timeMs < seg.startMs) break
      if (timeMs <= seg.endMs) {
        val dur = (seg.endMs - seg.startMs)
        if (dur <= 0.001) return seg.endSpeed
        val u = ((timeMs - seg.startMs) / dur).coerceIn(0.0, 1.0)
        val smooth = (1.0 - cos(PI * u)) * 0.5
        return seg.startSpeed + (seg.endSpeed - seg.startSpeed) * smooth
      }
    }
    val last = segs.last()
    return if (timeMs >= last.endMs) last.endSpeed else baseSpd
  }

  /** Continuous pixel-normalized scroll distance S(t) in base reference pixels (multiply by unitScale). */
  fun integralAt(timeMs: Double): Double {
    if (segs.isEmpty()) return 0.45 * baseSpd * timeMs
    val first = segs.first()
    if (timeMs <= first.startMs) return 0.45 * baseSpd * timeMs

    var prevEndMs = first.startMs
    var prevSpeed = baseSpd
    var accum = 0.45 * baseSpd * first.startMs

    for (seg in segs) {
      if (timeMs <= seg.startMs) {
        return accum + 0.45 * prevSpeed * (timeMs - prevEndMs)
      }
      // Constant hold gap from previous segment end to this segment start
      if (seg.startMs > prevEndMs) {
        accum += 0.45 * prevSpeed * (seg.startMs - prevEndMs)
      }
      val dur = (seg.endMs - seg.startMs).coerceAtLeast(0.0)
      if (timeMs <= seg.endMs && dur > 0.001) {
        val u = ((timeMs - seg.startMs) / dur).coerceIn(0.0, 1.0)
        // Exact integral of v0 + (v1 - v0) * (1 - cos(pi * u)) / 2
        val rampArea = dur * (
          seg.startSpeed * u +
            (seg.endSpeed - seg.startSpeed) * (u * 0.5 - sin(PI * u) / (2.0 * PI))
          )
        return accum + 0.45 * rampArea
      }
      // Entire segment elapsed
      accum += 0.45 * dur * ((seg.startSpeed + seg.endSpeed) * 0.5)
      prevEndMs = seg.endMs
      prevSpeed = seg.endSpeed
    }

    return accum + 0.45 * prevSpeed * (timeMs - prevEndMs)
  }

  fun offsetPx(targetTimeMs: Double, currentTimeMs: Double, unitScale: Float): Float =
    ((integralAt(targetTimeMs) - integralAt(currentTimeMs)) * unitScale).toFloat()

  companion object {
    fun fromChart(chart: FnfChart): ScrollTimeline {
      val base = chart.speed.coerceIn(0.2f, 10f).toDouble()
      val speedEvents = chart.events
        .filter {
          it.eventName.equals("Change Scroll Speed", ignoreCase = true) ||
            it.eventName.equals("Scroll Speed", ignoreCase = true)
        }
        .sortedBy { it.timeMs }

      if (speedEvents.isEmpty()) {
        return ScrollTimeline(chart.speed, emptyList())
      }

      val built = ArrayList<SpeedSegment>(speedEvents.size)
      var currentSpeed = base
      var accum = 0.0
      var prevTime = 0.0

      for (ev in speedEvents) {
        val t0 = ev.timeMs.coerceAtLeast(prevTime)
        val rawVal = ev.value1.trim().toDoubleOrNull() ?: 1.0
        // Values <= 4.0 act cleanly as Psych multiplier (e.g. 1.5x); > 4.0 clamped safely
        val targetSpeed = (base * rawVal).coerceIn(0.35, 9.0)
        val tweenSec = ev.value2.trim().toDoubleOrNull()?.coerceIn(0.0, 8.0) ?: 0.35
        val t1 = t0 + tweenSec * 1000.0

        accum += 0.45 * currentSpeed * (t0 - prevTime)
        built.add(
          SpeedSegment(
            startMs = t0,
            endMs = t1,
            startSpeed = currentSpeed,
            endSpeed = targetSpeed,
            baseIntegral = accum,
          )
        )
        accum += 0.45 * (t1 - t0) * ((currentSpeed + targetSpeed) * 0.5)
        currentSpeed = targetSpeed
        prevTime = t1
      }

      return ScrollTimeline(chart.speed, built)
    }
  }
}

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
    val stats = evaluateHudStats(allNotes, timeMs)
    return stats.hp to stats.combo
  }

  fun evaluateHudStats(
    allNotes: List<FnfNote>,
    timeMs: Double,
  ): HudStats {
    var hp = 1.0f
    var combo = 0
    var score = 0
    var misses = 0
    var lastHitAge = 9999.0

    for (note in allNotes) {
      if (note.strumTimeMs > timeMs) break
      val isHurt = NoteTypeOption.fromRaw(note.noteType) == NoteTypeOption.HURT
      if (note.lane >= 4) {
        lastHitAge = minOf(lastHitAge, (timeMs - note.strumTimeMs).coerceAtLeast(0.0))
        if (isHurt) {
          hp = (hp - 0.28f).coerceAtLeast(0.05f)
          combo = 0
          misses++
          score = (score - 100).coerceAtLeast(0)
        } else {
          val holdBonus = if (note.sustainLengthMs > 10.0) {
            val heldFrac = ((timeMs - note.strumTimeMs) / note.sustainLengthMs).coerceIn(0.0, 1.0).toFloat()
            score += (heldFrac * 150f).toInt()
            0.04f * heldFrac
          } else {
            0f
          }
          hp = (hp + 0.045f + holdBonus).coerceAtMost(1.96f)
          combo++
          score += 350
        }
      } else {
        if (hp > 0.3f) {
          hp = (hp - 0.015f).coerceAtLeast(0.3f)
        }
      }
    }
    val totalJudged = combo + misses
    val acc = if (totalJudged == 0) 100f else (combo.toFloat() / totalJudged.toFloat()) * 100f
    val rating = when {
      misses == 0 && combo == 0 -> "Ready"
      misses == 0 -> "Sick!!"
      acc >= 90f -> "Good!"
      acc >= 75f -> "Bad"
      else -> "Clear"
    }
    return HudStats(
      hp = hp,
      combo = combo,
      score = score,
      misses = misses,
      accuracyPct = acc,
      ratingLabel = rating,
      lastHitAgeMs = lastHitAge,
    )
  }

  private fun parseTargetLanesMask(raw: String): List<Int> {
    val clean = raw.trim().lowercase()
    return when {
      clean == "opp" || clean == "opponent" || clean == "p2" -> listOf(0, 1, 2, 3)
      clean == "player" || clean == "bf" || clean == "p1" -> listOf(4, 5, 6, 7)
      clean == "all" || clean.isEmpty() -> (0..7).toList()
      else -> {
        val parsed = clean.split(',', ' ').mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n in 0..7 } }.distinct()
        parsed.ifEmpty { (0..7).toList() }
      }
    }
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
    val noteAlphaMult = FloatArray(8) { 1f }
    val notesVisible = BooleanArray(8) { true }

    for (ev in chart.events) {
      val dt = timeMs - ev.timeMs
      if (dt < 0.0) continue
      val key = ev.eventName.lowercase()

      // Persistent state events (visibility & opacity) apply from ev.timeMs onward
      if (key.contains("visibility")) {
        val lanes = parseTargetLanesMask(ev.value1)
        val vis = !(ev.value2.equals("false", true) || ev.value2.equals("0", true) || ev.value2.equals("hide", true) || ev.value2.equals("invisible", true))
        for (l in lanes) {
          notesVisible[l] = vis
        }
      } else if (key.contains("opacity") || key.contains("alpha")) {
        val lanes = parseTargetLanesMask(ev.value1)
        val alphaVal = ev.value2.trim().toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
        for (l in lanes) {
          noteAlphaMult[l] = alphaVal
        }
      }

      if (dt > 1200.0) continue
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
      noteAlphaMult = noteAlphaMult,
      notesVisible = notesVisible,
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
