package com.example.modchart

import com.example.model.LaneTransform
import com.example.model.ModchartBehavior
import com.example.model.ModchartEasing
import com.example.model.ModchartEvent
import com.example.model.ModchartTarget
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

object ModchartEngine {

  fun applyEasing(easing: ModchartEasing, rawT: Float): Float {
    val t = rawT.coerceIn(0f, 1f)
    return when (easing) {
      ModchartEasing.LINEAR -> t
      ModchartEasing.SINE_IN_OUT -> (-(cos(PI * t) - 1.0) / 2.0).toFloat()
      ModchartEasing.QUAD_OUT -> 1f - (1f - t) * (1f - t)
      ModchartEasing.CUBIC_IN_OUT ->
        if (t < 0.5f) 4f * t * t * t
        else 1f - (-2f * t + 2f).pow(3) / 2f
      ModchartEasing.BACK_OUT -> {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        1f + c3 * (t - 1f).pow(3) + c1 * (t - 1f).pow(2)
      }
      ModchartEasing.ELASTIC_OUT -> {
        if (t == 0f || t == 1f) t
        else {
          val c4 = (2.0 * PI / 3.0).toFloat()
          (2.0.pow((-10f * t).toDouble()) * sin((t * 10f - 0.75f) * c4) + 1.0).toFloat()
        }
      }
      ModchartEasing.BOUNCE_OUT -> bounceOut(t)
    }
  }

  private fun bounceOut(tInput: Float): Float {
    var t = tInput
    val n1 = 7.5625f
    val d1 = 2.75f
    return when {
      t < 1f / d1 -> n1 * t * t
      t < 2f / d1 -> {
        t -= 1.5f / d1
        n1 * t * t + 0.75f
      }
      t < 2.5f / d1 -> {
        t -= 2.25f / d1
        n1 * t * t + 0.9375f
      }
      else -> {
        t -= 2.625f / d1
        n1 * t * t + 0.984375f
      }
    }
  }

  fun evaluateLaneTransform(
    lane: Int,
    timeMs: Double,
    currentStep: Double,
    events: List<ModchartEvent>,
  ): LaneTransform {
    var totalX = 0f
    var totalY = 0f
    var totalAngle = 0f
    var totalScaleX = 1f
    var totalScaleY = 1f
    var totalAlpha = 1f

    val secTime = (timeMs / 1000.0).toFloat()
    val lanePhase = (lane % 4) * 0.85f + (if (lane >= 4) 1.5f else 0f)

    for (event in events) {
      if (!event.target.matchesLane(lane)) continue
      val span = (event.endStep - event.startStep).coerceAtLeast(0.25f)
      val stepFloat = currentStep.toFloat()

      val weight: Float =
        when (event.behavior) {
          ModchartBehavior.TWEEN_HOLD -> {
            when {
              stepFloat < event.startStep -> 0f
              stepFloat >= event.endStep -> 1f
              else -> applyEasing(event.easing, (stepFloat - event.startStep) / span)
            }
          }
          ModchartBehavior.ACTIVE_WINDOW -> {
            if (stepFloat < event.startStep || stepFloat > event.endStep) {
              0f
            } else {
              val localT = ((stepFloat - event.startStep) / span).coerceIn(0f, 1f)
              // Smooth ramp in/out across first and last 15% of window for clean loops
              val env =
                when {
                  localT < 0.15f -> applyEasing(event.easing, localT / 0.15f)
                  localT > 0.85f -> applyEasing(event.easing, (1f - localT) / 0.15f)
                  else -> 1f
                }
              env
            }
          }
          ModchartBehavior.PING_PONG -> {
            if (stepFloat < event.startStep || stepFloat > event.endStep) {
              0f
            } else {
              val half = span / 2f
              val dist = stepFloat - event.startStep
              if (dist <= half) {
                applyEasing(event.easing, dist / half)
              } else {
                applyEasing(event.easing, 1f - ((dist - half) / half))
              }
            }
          }
        }

      if (weight == 0f) continue

      val wavePhase = secTime * event.waveSpeed * 2f * PI.toFloat() + lanePhase
      val waveX = sin(wavePhase) * event.waveAmpX
      val waveY = cos(wavePhase) * event.waveAmpY
      val drunkX = sin(secTime * 2.4f + lane * 0.65f) * event.drunkAmp
      val drunkY = cos(secTime * 3.1f + lane * 0.9f) * (event.drunkAmp * 0.6f)

      totalX += (event.offsetX + waveX + drunkX) * weight
      totalY += (event.offsetY + waveY + drunkY) * weight
      totalAngle += event.angleDeg * weight
      totalScaleX *= (1f + (event.scaleX - 1f) * weight)
      totalScaleY *= (1f + (event.scaleY - 1f) * weight)
      totalAlpha *= (1f + (event.alpha - 1f) * weight)
    }

    return LaneTransform(
      offsetX = totalX,
      offsetY = totalY,
      angleDeg = totalAngle,
      scaleX = totalScaleX.coerceIn(0.1f, 3.5f),
      scaleY = totalScaleY.coerceIn(0.1f, 3.5f),
      alpha = totalAlpha.coerceIn(0f, 1f),
    )
  }

  fun createPresetEvent(presetName: String, startStep: Float): ModchartEvent {
    val safeStart = startStep.coerceAtLeast(0f)
    return when (presetName) {
      "Wave Strum" ->
        ModchartEvent(
          name = "Wave Strum",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 32f,
          easing = ModchartEasing.SINE_IN_OUT,
          behavior = ModchartBehavior.ACTIVE_WINDOW,
          waveAmpX = 18f,
          waveAmpY = 26f,
          waveSpeed = 1.6f,
        )
      "Drunk Sway" ->
        ModchartEvent(
          name = "Drunk Sway",
          target = ModchartTarget.PLAYER,
          startStep = safeStart,
          endStep = safeStart + 32f,
          easing = ModchartEasing.QUAD_OUT,
          behavior = ModchartBehavior.ACTIVE_WINDOW,
          drunkAmp = 34f,
          angleDeg = 12f,
        )
      "360 Spin Drop" ->
        ModchartEvent(
          name = "360 Spin Drop",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.BACK_OUT,
          behavior = ModchartBehavior.TWEEN_HOLD,
          angleDeg = 360f,
          offsetY = 24f,
        )
      "Beat Bounce" ->
        ModchartEvent(
          name = "Beat Bounce",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 8f,
          easing = ModchartEasing.ELASTIC_OUT,
          behavior = ModchartBehavior.PING_PONG,
          scaleX = 1.32f,
          scaleY = 0.78f,
          offsetY = -28f,
        )
      "Ghost Fade" ->
        ModchartEvent(
          name = "Ghost Fade",
          target = ModchartTarget.OPPONENT,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.CUBIC_IN_OUT,
          behavior = ModchartBehavior.PING_PONG,
          alpha = 0.2f,
        )
      else ->
        ModchartEvent(
          name = "Bounce Shift",
          target = ModchartTarget.PLAYER,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.BOUNCE_OUT,
          behavior = ModchartBehavior.TWEEN_HOLD,
          offsetX = -48f,
        )
    }
  }

  val presetNames =
    listOf("Wave Strum", "Drunk Sway", "360 Spin Drop", "Beat Bounce", "Ghost Fade", "Bounce Shift")
}
