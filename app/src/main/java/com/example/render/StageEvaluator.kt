package com.example.render

import com.example.model.CustomHudConfig
import com.example.model.FnfChart
import com.example.model.FnfNote
import com.example.model.HealthDrainConfig
import com.example.model.IconBopStyle
import com.example.model.NoteTypeOption
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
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
  val oppIconOverride: String? = null,
  val bfIconOverride: String? = null,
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
    healthDrain: HealthDrainConfig = HealthDrainConfig(),
  ): HudStats {
    val startHp = healthDrain.startingHealth.coerceIn(0.05f, 1.96f)
    var hp = startHp
    var combo = 0
    var hits = 0
    var score = 0
    var misses = 0
    var lastHitAge = 9999.0
    var lastRating = "Ready"
    val drainActive = healthDrain.enabled
    val oppDrainActive = drainActive && healthDrain.opponentDrainEnabled
    val floorHp = healthDrain.opponentDrainFloor.coerceIn(0.05f, 1.96f)

    for (note in allNotes) {
      if (note.strumTimeMs > timeMs) break
      val isHurt = NoteTypeOption.fromRaw(note.noteType) == NoteTypeOption.HURT
      if (note.lane >= 4) {
        lastHitAge = minOf(lastHitAge, (timeMs - note.strumTimeMs).coerceAtLeast(0.0))
        if (isHurt) {
          if (drainActive) {
            hp = (hp - healthDrain.missPenalty.coerceIn(0f, 1.8f)).coerceAtLeast(0.05f)
          }
          combo = 0
          misses++
          score = (score - 100).coerceAtLeast(0)
          lastRating = "Miss"
        } else {
          val heldFrac = if (note.sustainLengthMs > 10.0) {
            ((timeMs - note.strumTimeMs) / note.sustainLengthMs).coerceIn(0.0, 1.0).toFloat()
          } else {
            0f
          }
          if (note.sustainLengthMs > 10.0) {
            score += (heldFrac * 150f).toInt()
          }
          if (drainActive) {
            val holdBonus = if (note.sustainLengthMs > 10.0) {
              healthDrain.holdGainBonus.coerceIn(0f, 0.5f) * heldFrac
            } else {
              0f
            }
            val gain = healthDrain.playerGainPerHit.coerceIn(0f, 0.8f) + holdBonus
            hp = (hp + gain).coerceAtMost(1.96f)
          }
          combo++
          hits++
          score += 350
          lastRating = "Sick!!"
        }
      } else if (oppDrainActive && !isHurt) {
        val holdFrac = if (note.sustainLengthMs > 10.0) {
          ((timeMs - note.strumTimeMs) / note.sustainLengthMs).coerceIn(0.0, 1.0).toFloat()
        } else {
          0f
        }
        val oppDrain = healthDrain.opponentDrainPerHit.coerceIn(0f, 0.5f) +
          (if (note.sustainLengthMs > 10.0) healthDrain.opponentDrainPerHold.coerceIn(0f, 0.5f) * holdFrac else 0f)
        if (oppDrain > 0f && hp > floorHp) {
          hp = (hp - oppDrain).coerceAtLeast(floorHp)
        }
      }
    }
    if (!drainActive) {
      hp = startHp
    }
    val totalJudged = hits + misses
    val acc = if (totalJudged == 0) 100f else (hits.toFloat() / totalJudged.toFloat()) * 100f
    return HudStats(
      hp = hp,
      combo = combo,
      score = score,
      misses = misses,
      accuracyPct = acc,
      ratingLabel = lastRating,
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
    var oppIconOverride: String? = null
    var bfIconOverride: String? = null

    for (ev in chart.events) {
      val dt = timeMs - ev.timeMs
      if (dt < 0.0) continue
      val key = ev.eventName.lowercase()

      // Persistent state events apply from ev.timeMs onward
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
      } else if (key.contains("change icon") || key.contains("change health icon") || key == "swap icon") {
        val side = ev.value1.trim().lowercase()
        val token = ev.value2.trim()
        val resolved = if (token.isBlank() || token.equals("default", true) || token.equals("reset", true) || token.equals("main", true)) {
          null
        } else {
          token
        }
        when {
          side == "bf" || side == "p1" || side == "player" || side == "boyfriend" -> bfIconOverride = resolved
          side == "both" || side == "all" -> {
            oppIconOverride = resolved
            bfIconOverride = resolved
          }
          else -> oppIconOverride = resolved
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
      oppIconOverride = oppIconOverride,
      bfIconOverride = bfIconOverride,
    )
  }

  /** Computes (centerX, scaleMult, alphaMult) for each lane 0..7 supporting smooth Middlescroll blend. */
  fun laneGeometryBlended(
    lane: Int,
    width: Float,
    laneSpacing: Float,
    middlescrollBlend: Float,
    showOpponent: Boolean,
    showPlayer: Boolean,
  ): Triple<Float, Float, Float> {
    val local = lane % 4
    val isPlayer = lane >= 4
    val t = middlescrollBlend.coerceIn(0f, 1f)

    val oppCenterX = if (showPlayer) width * 0.27f else width * 0.5f
    val bfCenterX = if (showOpponent) width * 0.73f else width * 0.5f
    val sideX = (if (isPlayer) bfCenterX else oppCenterX) + (local - 1.5f) * laneSpacing

    val midX: Float
    val midScale: Float
    val midAlpha: Float
    if (isPlayer) {
      midX = width * 0.5f + (local - 1.5f) * laneSpacing
      midScale = 1f
      midAlpha = 1f
    } else {
      val oppScale = 0.72f
      val oppSpacing = laneSpacing * oppScale
      midX = if (local < 2) {
        width * 0.13f + (local - 0.5f) * oppSpacing
      } else {
        width * 0.87f + (local - 2.5f) * oppSpacing
      }
      midScale = oppScale
      midAlpha = 0.42f
    }

    return Triple(
      sideX + (midX - sideX) * t,
      1f + (midScale - 1f) * t,
      1f + (midAlpha - 1f) * t,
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
  ): Triple<Float, Float, Float> =
    laneGeometryBlended(
      lane = lane,
      width = width,
      laneSpacing = laneSpacing,
      middlescrollBlend = if (middlescroll) 1f else 0f,
      showOpponent = showOpponent,
      showPlayer = showPlayer,
    )

  data class IconBopTransform(
    val scale: Float,
    val oppTiltDeg: Float,
    val bfTiltDeg: Float,
  )

  fun computeIconBop(
    timeMs: Double,
    effectiveBpm: Float,
    hud: CustomHudConfig,
  ): IconBopTransform {
    val beats = hud.iconBopBeats.coerceIn(1, 4)
    val intervalMs = (FnfChart.beatCrochetMs(effectiveBpm) * beats).coerceAtLeast(120.0)
    val safeTime = timeMs.coerceAtLeast(0.0)
    val beatIdx = floor(safeTime / intervalMs).toInt()
    val frac = ((safeTime % intervalMs) / intervalMs).toFloat().coerceIn(0f, 1f)
    val env = when (hud.iconBopStyle) {
      IconBopStyle.CLASSIC -> (1f - frac).coerceIn(0f, 1f)
      IconBopStyle.PSYCH_TILT -> (1f - frac).coerceIn(0f, 1f).pow(1.6f)
      IconBopStyle.SNAP -> if (frac < 0.25f) 1f - frac / 0.25f else 0f
      IconBopStyle.SINE -> ((cos(frac * PI) + 1.0) * 0.5).toFloat()
    }
    val strength = hud.iconBopStrength.coerceIn(0f, 0.7f)
    val scale = 1f + strength * env
    val altSign = if (beatIdx % 2 == 0) 1f else -1f
    val tilt = hud.iconBopTiltDeg.coerceIn(0f, 30f) * env * altSign
    return IconBopTransform(
      scale = scale,
      oppTiltDeg = -tilt,
      bfTiltDeg = tilt,
    )
  }

  fun resolveCharacterColorArgb(token: String?, fallbackArgb: Int): Int {
    val key = token?.trim()?.lowercase().orEmpty()
    if (key.isEmpty()) return fallbackArgb
    return when {
      key.contains("pico") -> 0xFFB7D855.toInt()
      key.contains("mom") -> 0xFFD8558E.toInt()
      key.contains("spooky") || key.contains("skid") || key.contains("pump") -> 0xFFD57E00.toInt()
      key.contains("senpai") -> 0xFFFFAA6F.toInt()
      key.contains("spirit") -> 0xFFFF3C6E.toInt()
      key.contains("tank") -> 0xFF565864.toInt()
      key.contains("gf") || key.contains("girlfriend") -> 0xFFA5004D.toInt()
      key.contains("dad") || key.contains("daddy") -> 0xFFAF66CE.toInt()
      key.contains("bf") || key.contains("boyfriend") -> 0xFF31B0D1.toInt()
      key.contains("gold") || key.contains("alt") -> 0xFFFFCC33.toInt()
      else -> fallbackArgb
    }
  }
}
