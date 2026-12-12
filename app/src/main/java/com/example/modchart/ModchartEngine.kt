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

  private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

  data class ModchartLayoutState(
    val downscroll: Boolean,
    val downscrollBlend: Float,
    val middlescroll: Boolean,
    val middlescrollBlend: Float,
  )

  fun evaluateLayoutState(
    currentStep: Double,
    baseDownscroll: Boolean,
    baseMiddlescroll: Boolean,
    events: List<ModchartEvent>,
  ): ModchartLayoutState {
    val stepFloat = currentStep.toFloat()
    var downBlend = if (baseDownscroll) 1f else 0f
    var midBlend = if (baseMiddlescroll) 1f else 0f

    val sorted = events.sortedWith(compareBy<ModchartEvent> { it.startStep }.thenBy { it.endStep })
    for (ev in sorted) {
      if (stepFloat < ev.startStep) continue
      val span = (ev.endStep - ev.startStep).coerceAtLeast(0.01f)
      val factor: Float = when (ev.behavior) {
        ModchartBehavior.STEP_INSTANT -> 1f
        ModchartBehavior.KEYFRAME_EASE, ModchartBehavior.TWEEN_HOLD -> {
          if (stepFloat >= ev.endStep) 1f
          else applyEasing(ev.easing, ((stepFloat - ev.startStep) / span).coerceIn(0f, 1f))
        }
        ModchartBehavior.ACTIVE_WINDOW -> {
          if (stepFloat > ev.endStep) 0f
          else {
            val localT = ((stepFloat - ev.startStep) / span).coerceIn(0f, 1f)
            when {
              localT < 0.15f -> applyEasing(ev.easing, localT / 0.15f)
              localT > 0.85f -> applyEasing(ev.easing, (1f - localT) / 0.15f)
              else -> 1f
            }
          }
        }
        ModchartBehavior.PING_PONG -> {
          if (stepFloat > ev.endStep) 0f
          else {
            val half = span / 2f
            val dist = stepFloat - ev.startStep
            if (dist <= half) applyEasing(ev.easing, dist / half)
            else applyEasing(ev.easing, 1f - ((dist - half) / half))
          }
        }
      }

      when (ev.scrollMode) {
        com.example.model.ScrollOverrideMode.DOWNSCROLL -> downBlend = lerp(downBlend, 1f, factor)
        com.example.model.ScrollOverrideMode.UPSCROLL -> downBlend = lerp(downBlend, 0f, factor)
        com.example.model.ScrollOverrideMode.INHERIT -> Unit
      }
      when (ev.middlescrollMode) {
        com.example.model.MiddlescrollOverrideMode.MIDDLESCROLL -> midBlend = lerp(midBlend, 1f, factor)
        com.example.model.MiddlescrollOverrideMode.SIDESCROLL -> midBlend = lerp(midBlend, 0f, factor)
        com.example.model.MiddlescrollOverrideMode.INHERIT -> Unit
      }
    }

    val clampedDown = downBlend.coerceIn(0f, 1f)
    val clampedMid = midBlend.coerceIn(0f, 1f)
    return ModchartLayoutState(
      downscroll = clampedDown >= 0.5f,
      downscrollBlend = clampedDown,
      middlescroll = clampedMid >= 0.5f,
      middlescrollBlend = clampedMid,
    )
  }

  data class WindowModTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val widthScale: Float = 1f,
    val heightScale: Float = 1f,
    val angleDeg: Float = 0f,
    val alpha: Float = 1f,
  )

  fun evaluateWindowTransform(
    currentStep: Double,
    events: List<ModchartEvent>,
  ): WindowModTransform {
    val stepFloat = currentStep.toFloat()
    val winEvents = events.filter { it.affectWindow }
    if (winEvents.isEmpty()) return WindowModTransform()

    var kfX = 0f
    var kfY = 0f
    var kfW = 1f
    var kfH = 1f
    var kfAngle = 0f
    var kfAlpha = 1f

    val keyframeEvents = winEvents
      .filter { it.behavior == ModchartBehavior.KEYFRAME_EASE || it.behavior == ModchartBehavior.STEP_INSTANT }
      .sortedWith(compareBy<ModchartEvent> { it.startStep }.thenBy { it.endStep })

    for (kf in keyframeEvents) {
      if (stepFloat < kf.startStep) break
      val span = (kf.endStep - kf.startStep).coerceAtLeast(0.01f)
      if (kf.behavior == ModchartBehavior.STEP_INSTANT || stepFloat >= kf.endStep) {
        kfX = kf.winOffsetX
        kfY = kf.winOffsetY
        kfW = kf.winWidthScale
        kfH = kf.winHeightScale
        kfAngle = kf.winAngleDeg
        kfAlpha = kf.winAlpha
      } else {
        val rawT = ((stepFloat - kf.startStep) / span).coerceIn(0f, 1f)
        val e = applyEasing(kf.easing, rawT)
        kfX = lerp(kfX, kf.winOffsetX, e)
        kfY = lerp(kfY, kf.winOffsetY, e)
        kfW = lerp(kfW, kf.winWidthScale, e)
        kfH = lerp(kfH, kf.winHeightScale, e)
        kfAngle = lerp(kfAngle, kf.winAngleDeg, e)
        kfAlpha = lerp(kfAlpha, kf.winAlpha, e)
      }
    }

    var addX = 0f
    var addY = 0f
    var multW = 1f
    var multH = 1f
    var addAngle = 0f
    var multAlpha = 1f

    for (ev in winEvents) {
      if (ev.behavior == ModchartBehavior.KEYFRAME_EASE || ev.behavior == ModchartBehavior.STEP_INSTANT) continue
      val span = (ev.endStep - ev.startStep).coerceAtLeast(0.25f)
      val weight = when (ev.behavior) {
        ModchartBehavior.TWEEN_HOLD -> when {
          stepFloat < ev.startStep -> 0f
          stepFloat >= ev.endStep -> 1f
          else -> applyEasing(ev.easing, (stepFloat - ev.startStep) / span)
        }
        ModchartBehavior.ACTIVE_WINDOW -> {
          if (stepFloat < ev.startStep || stepFloat > ev.endStep) 0f
          else {
            val localT = ((stepFloat - ev.startStep) / span).coerceIn(0f, 1f)
            when {
              localT < 0.15f -> applyEasing(ev.easing, localT / 0.15f)
              localT > 0.85f -> applyEasing(ev.easing, (1f - localT) / 0.15f)
              else -> 1f
            }
          }
        }
        ModchartBehavior.PING_PONG -> {
          if (stepFloat < ev.startStep || stepFloat > ev.endStep) 0f
          else {
            val half = span / 2f
            val dist = stepFloat - ev.startStep
            if (dist <= half) applyEasing(ev.easing, dist / half)
            else applyEasing(ev.easing, 1f - ((dist - half) / half))
          }
        }
        else -> 0f
      }
      if (weight <= 0.0001f) continue
      addX += ev.winOffsetX * weight
      addY += ev.winOffsetY * weight
      multW *= (1f + (ev.winWidthScale - 1f) * weight)
      multH *= (1f + (ev.winHeightScale - 1f) * weight)
      addAngle += ev.winAngleDeg * weight
      multAlpha *= (1f + (ev.winAlpha - 1f) * weight)
    }

    return WindowModTransform(
      offsetX = kfX + addX,
      offsetY = kfY + addY,
      widthScale = (kfW * multW).coerceIn(0.18f, 2.2f),
      heightScale = (kfH * multH).coerceIn(0.18f, 2.2f),
      angleDeg = kfAngle + addAngle,
      alpha = (kfAlpha * multAlpha).coerceIn(0f, 1f),
    )
  }

  fun evaluateLaneTransform(
    lane: Int,
    timeMs: Double,
    currentStep: Double,
    events: List<ModchartEvent>,
  ): LaneTransform {
    val secTime = (timeMs / 1000.0).toFloat()
    val lanePhase = (lane % 4) * 0.85f + (if (lane >= 4) 1.5f else 0f)
    val stepFloat = currentStep.toFloat()

    // Track 1: Sequential Keyframe State Chain (KEYFRAME_EASE / STEP_INSTANT)
    // Interpolates smoothly FROM previous keyframe state TO next keyframe state using keyframe easing.
    var kfX = 0f
    var kfY = 0f
    var kfAngle = 0f
    var kfScaleX = 1f
    var kfScaleY = 1f
    var kfAlpha = 1f
    var kfNoteAlpha = 1f
    var kfNotesVisible = true
    var kfStrumsVisible = true

    val keyframeEvents = events
      .filter {
        it.matchesLane(lane) &&
          (it.behavior == ModchartBehavior.KEYFRAME_EASE || it.behavior == ModchartBehavior.STEP_INSTANT)
      }
      .sortedWith(compareBy<ModchartEvent> { it.startStep }.thenBy { it.endStep })

    for (kf in keyframeEvents) {
      if (stepFloat < kf.startStep) break
      val mirrorSign = if (kf.mutualMirror && lane >= 4) -1f else 1f

      val wavePhase = secTime * kf.waveSpeed * 2f * PI.toFloat() + lanePhase
      val waveX = sin(wavePhase) * kf.waveAmpX * mirrorSign
      val waveY = cos(wavePhase) * kf.waveAmpY
      val drunkX = sin(secTime * 2.4f + lane * 0.65f) * kf.drunkAmp * mirrorSign
      val drunkY = cos(secTime * 3.1f + lane * 0.9f) * (kf.drunkAmp * 0.6f)

      val targetX = kf.offsetX * mirrorSign + waveX + drunkX
      val targetY = kf.offsetY + waveY + drunkY
      val targetAngle = kf.angleDeg * mirrorSign
      val targetNoteAlpha = if (kf.notesVisible) kf.noteAlpha else 0f
      val targetStrumAlpha = if (kf.strumsVisible) kf.alpha else 0f

      val span = (kf.endStep - kf.startStep).coerceAtLeast(0.01f)
      if (kf.behavior == ModchartBehavior.STEP_INSTANT || stepFloat >= kf.endStep) {
        kfX = targetX
        kfY = targetY
        kfAngle = targetAngle
        kfScaleX = kf.scaleX
        kfScaleY = kf.scaleY
        kfAlpha = targetStrumAlpha
        kfNoteAlpha = targetNoteAlpha
        kfNotesVisible = kf.notesVisible
        kfStrumsVisible = kf.strumsVisible
      } else {
        val rawT = ((stepFloat - kf.startStep) / span).coerceIn(0f, 1f)
        val e = applyEasing(kf.easing, rawT)
        kfX = lerp(kfX, targetX, e)
        kfY = lerp(kfY, targetY, e)
        kfAngle = lerp(kfAngle, targetAngle, e)
        kfScaleX = lerp(kfScaleX, kf.scaleX, e)
        kfScaleY = lerp(kfScaleY, kf.scaleY, e)
        kfAlpha = lerp(kfAlpha, targetStrumAlpha, e)
        kfNoteAlpha = lerp(kfNoteAlpha, targetNoteAlpha, e)
        // Keep visible while interpolating opacity smoothly until target end
        if (!kf.notesVisible && rawT >= 0.999f) kfNotesVisible = false
        else if (kf.notesVisible) kfNotesVisible = true
        if (!kf.strumsVisible && rawT >= 0.999f) kfStrumsVisible = false
        else if (kf.strumsVisible) kfStrumsVisible = true
      }
    }

    // Track 2: Layered Envelope Modifiers (ACTIVE_WINDOW, TWEEN_HOLD, PING_PONG)
    var totalX = kfX
    var totalY = kfY
    var totalAngle = kfAngle
    var totalScaleX = kfScaleX
    var totalScaleY = kfScaleY
    var totalAlpha = kfAlpha
    var totalNoteAlpha = kfNoteAlpha
    var notesVis = kfNotesVisible
    var strumsVis = kfStrumsVisible

    for (event in events) {
      if (!event.matchesLane(lane)) continue
      if (event.behavior == ModchartBehavior.KEYFRAME_EASE || event.behavior == ModchartBehavior.STEP_INSTANT) {
        continue
      }
      val span = (event.endStep - event.startStep).coerceAtLeast(0.25f)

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
              when {
                localT < 0.15f -> applyEasing(event.easing, localT / 0.15f)
                localT > 0.85f -> applyEasing(event.easing, (1f - localT) / 0.15f)
                else -> 1f
              }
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
          else -> 0f
        }

      if (weight == 0f) continue

      val mirrorSign = if (event.mutualMirror && lane >= 4) -1f else 1f
      val wavePhase = secTime * event.waveSpeed * 2f * PI.toFloat() + lanePhase
      val waveX = sin(wavePhase) * event.waveAmpX * mirrorSign
      val waveY = cos(wavePhase) * event.waveAmpY
      val drunkX = sin(secTime * 2.4f + lane * 0.65f) * event.drunkAmp * mirrorSign
      val drunkY = cos(secTime * 3.1f + lane * 0.9f) * (event.drunkAmp * 0.6f)

      totalX += (event.offsetX * mirrorSign + waveX + drunkX) * weight
      totalY += (event.offsetY + waveY + drunkY) * weight
      totalAngle += event.angleDeg * mirrorSign * weight
      totalScaleX *= (1f + (event.scaleX - 1f) * weight)
      totalScaleY *= (1f + (event.scaleY - 1f) * weight)
      totalAlpha *= (1f + (event.alpha - 1f) * weight)
      totalNoteAlpha *= (1f + (event.noteAlpha - 1f) * weight)
      if (!event.notesVisible && weight >= 0.98f) notesVis = false
      if (!event.strumsVisible && weight >= 0.98f) strumsVis = false
    }

    return LaneTransform(
      offsetX = totalX,
      offsetY = totalY,
      angleDeg = totalAngle,
      scaleX = totalScaleX.coerceIn(0.05f, 8.0f),
      scaleY = totalScaleY.coerceIn(0.05f, 8.0f),
      alpha = (if (strumsVis) totalAlpha else 0f).coerceIn(0f, 1f),
      noteAlpha = (if (notesVis) totalNoteAlpha else 0f).coerceIn(0f, 1f),
      notesVisible = notesVis,
      strumsVisible = strumsVis,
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
      "Spiral Vortex" ->
        ModchartEvent(
          name = "Spiral Vortex",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 32f,
          easing = ModchartEasing.SINE_IN_OUT,
          behavior = ModchartBehavior.ACTIVE_WINDOW,
          waveAmpX = 48f,
          waveAmpY = 44f,
          waveSpeed = 2.4f,
          angleDeg = 360f,
        )
      "ZigZag Snap" ->
        ModchartEvent(
          name = "ZigZag Snap",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.BOUNCE_OUT,
          behavior = ModchartBehavior.PING_PONG,
          offsetX = 72f,
          offsetY = 36f,
        )
      "Opp to BF Side" ->
        ModchartEvent(
          name = "Opp to BF Side",
          target = ModchartTarget.OPPONENT,
          targetLanes = setOf(0, 1, 2, 3),
          startStep = safeStart,
          endStep = safeStart + 12f,
          easing = ModchartEasing.CUBIC_IN_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          offsetX = 576f,
        )
      "BF to Opp Side" ->
        ModchartEvent(
          name = "BF to Opp Side",
          target = ModchartTarget.PLAYER,
          targetLanes = setOf(4, 5, 6, 7),
          startStep = safeStart,
          endStep = safeStart + 12f,
          easing = ModchartEasing.CUBIC_IN_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          offsetX = -576f,
        )
      "Upside Flip" ->
        ModchartEvent(
          name = "Upside Flip",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.BACK_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          offsetY = 48f,
          angleDeg = 180f,
        )
      "Shrink & Fade" ->
        ModchartEvent(
          name = "Shrink & Fade",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.QUAD_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          scaleX = 0.55f,
          scaleY = 0.55f,
          noteAlpha = 0.45f,
        )
      "Pulse Zoom" ->
        ModchartEvent(
          name = "Pulse Zoom",
          target = ModchartTarget.PLAYER,
          startStep = safeStart,
          endStep = safeStart + 8f,
          easing = ModchartEasing.ELASTIC_OUT,
          behavior = ModchartBehavior.PING_PONG,
          scaleX = 1.42f,
          scaleY = 1.42f,
          noteAlpha = 0.78f,
        )
      "Split Spread" ->
        ModchartEvent(
          name = "Split Spread",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 24f,
          easing = ModchartEasing.SINE_IN_OUT,
          behavior = ModchartBehavior.ACTIVE_WINDOW,
          waveAmpX = 36f,
          waveSpeed = 1.1f,
          offsetY = -20f,
          scaleX = 0.9f,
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
          noteAlpha = 0.2f,
        )
      "Hide Opp Notes" ->
        ModchartEvent(
          name = "Hide Opp Notes",
          target = ModchartTarget.OPPONENT,
          targetLanes = setOf(0, 1, 2, 3),
          startStep = safeStart,
          endStep = safeStart + 1f,
          easing = ModchartEasing.LINEAR,
          behavior = ModchartBehavior.STEP_INSTANT,
          alpha = 1f,
          noteAlpha = 0f,
          notesVisible = false,
          strumsVisible = true,
        )
      "Show Opp Notes" ->
        ModchartEvent(
          name = "Show Opp Notes",
          target = ModchartTarget.OPPONENT,
          targetLanes = setOf(0, 1, 2, 3),
          startStep = safeStart,
          endStep = safeStart + 8f,
          easing = ModchartEasing.QUAD_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          alpha = 1f,
          noteAlpha = 1f,
          notesVisible = true,
          strumsVisible = true,
        )
      "Hide BF Notes" ->
        ModchartEvent(
          name = "Hide BF Notes",
          target = ModchartTarget.PLAYER,
          targetLanes = setOf(4, 5, 6, 7),
          startStep = safeStart,
          endStep = safeStart + 1f,
          easing = ModchartEasing.LINEAR,
          behavior = ModchartBehavior.STEP_INSTANT,
          alpha = 1f,
          noteAlpha = 0f,
          notesVisible = false,
          strumsVisible = true,
        )
      "Fade Notes 35%" ->
        ModchartEvent(
          name = "Fade Notes 35%",
          target = ModchartTarget.PLAYER,
          targetLanes = setOf(4, 5, 6, 7),
          startStep = safeStart,
          endStep = safeStart + 12f,
          easing = ModchartEasing.SINE_IN_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          alpha = 1f,
          noteAlpha = 0.35f,
          notesVisible = true,
        )
      "Keyframe Slide" ->
        ModchartEvent(
          name = "Keyframe Slide",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.BACK_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          offsetX = 64f,
          offsetY = 20f,
          angleDeg = 180f,
        )
      "Hide Strums" ->
        ModchartEvent(
          name = "Hide Strums",
          target = ModchartTarget.OPPONENT,
          targetLanes = setOf(0, 1, 2, 3),
          startStep = safeStart,
          endStep = safeStart + 1f,
          easing = ModchartEasing.LINEAR,
          behavior = ModchartBehavior.STEP_INSTANT,
          alpha = 0f,
          noteAlpha = 0.6f,
          strumsVisible = false,
          notesVisible = true,
        )
      "Reset All" ->
        ModchartEvent(
          name = "Reset All",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 8f,
          easing = ModchartEasing.QUAD_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          offsetX = 0f,
          offsetY = 0f,
          angleDeg = 0f,
          scaleX = 1f,
          scaleY = 1f,
          alpha = 1f,
          noteAlpha = 1f,
          notesVisible = true,
          strumsVisible = true,
        )
      "To Downscroll" ->
        ModchartEvent(
          name = "To Downscroll",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 1f,
          easing = ModchartEasing.LINEAR,
          behavior = ModchartBehavior.STEP_INSTANT,
          scrollMode = com.example.model.ScrollOverrideMode.DOWNSCROLL,
        )
      "To Upscroll" ->
        ModchartEvent(
          name = "To Upscroll",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 1f,
          easing = ModchartEasing.LINEAR,
          behavior = ModchartBehavior.STEP_INSTANT,
          scrollMode = com.example.model.ScrollOverrideMode.UPSCROLL,
        )
      "To Middlescroll" ->
        ModchartEvent(
          name = "To Middlescroll",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 12f,
          easing = ModchartEasing.CUBIC_IN_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          middlescrollMode = com.example.model.MiddlescrollOverrideMode.MIDDLESCROLL,
        )
      "To Sidescroll" ->
        ModchartEvent(
          name = "To Sidescroll",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 12f,
          easing = ModchartEasing.CUBIC_IN_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          middlescrollMode = com.example.model.MiddlescrollOverrideMode.SIDESCROLL,
        )
      "Mutual Mirror Squeeze" ->
        ModchartEvent(
          name = "Mutual Mirror Squeeze",
          target = ModchartTarget.ALL,
          targetLanes = (0..7).toSet(),
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.BACK_OUT,
          behavior = ModchartBehavior.PING_PONG,
          mutualMirror = true,
          offsetX = 140f,
          offsetY = -20f,
        )
      "Mutual Orbit Swap" ->
        ModchartEvent(
          name = "Mutual Orbit Swap",
          target = ModchartTarget.ALL,
          targetLanes = (0..7).toSet(),
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.CUBIC_IN_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          mutualMirror = true,
          offsetX = 576f,
          angleDeg = 180f,
        )
      "Window Orbit" ->
        ModchartEvent(
          name = "Window Orbit",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.SINE_IN_OUT,
          behavior = ModchartBehavior.PING_PONG,
          affectWindow = true,
          winOffsetX = 180f,
          winOffsetY = -80f,
          winWidthScale = 0.85f,
          winHeightScale = 0.85f,
          winAngleDeg = 8f,
        )
      "Window Squeeze Resize" ->
        ModchartEvent(
          name = "Window Squeeze Resize",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 12f,
          easing = ModchartEasing.ELASTIC_OUT,
          behavior = ModchartBehavior.PING_PONG,
          affectWindow = true,
          winWidthScale = 1.24f,
          winHeightScale = 0.68f,
        )
      "Window Shake Pop" ->
        ModchartEvent(
          name = "Window Shake Pop",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 8f,
          easing = ModchartEasing.BACK_OUT,
          behavior = ModchartBehavior.PING_PONG,
          affectWindow = true,
          winOffsetX = -60f,
          winOffsetY = -45f,
          winWidthScale = 1.15f,
          winHeightScale = 1.15f,
          winAngleDeg = -6f,
        )
      "Window Spin Shrink" ->
        ModchartEvent(
          name = "Window Spin Shrink",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 16f,
          easing = ModchartEasing.BACK_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          affectWindow = true,
          winWidthScale = 0.55f,
          winHeightScale = 0.55f,
          winAngleDeg = 360f,
        )
      "Window Corner Minimize" ->
        ModchartEvent(
          name = "Window Corner Minimize",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 12f,
          easing = ModchartEasing.CUBIC_IN_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          affectWindow = true,
          winOffsetX = 340f,
          winOffsetY = 175f,
          winWidthScale = 0.48f,
          winHeightScale = 0.48f,
          winAlpha = 0.9f,
        )
      "Window Center Reset" ->
        ModchartEvent(
          name = "Window Center Reset",
          target = ModchartTarget.ALL,
          startStep = safeStart,
          endStep = safeStart + 8f,
          easing = ModchartEasing.QUAD_OUT,
          behavior = ModchartBehavior.KEYFRAME_EASE,
          affectWindow = true,
          winOffsetX = 0f,
          winOffsetY = 0f,
          winWidthScale = 1f,
          winHeightScale = 1f,
          winAngleDeg = 0f,
          winAlpha = 1f,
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

  val presetNames = listOf(
    "Keyframe Slide",
    "Reset All",
    "Window Orbit",
    "Window Squeeze Resize",
    "Window Shake Pop",
    "Window Spin Shrink",
    "Window Corner Minimize",
    "Window Center Reset",
    "Mutual Mirror Squeeze",
    "Mutual Orbit Swap",
    "To Downscroll",
    "To Upscroll",
    "To Middlescroll",
    "To Sidescroll",
    "Opp to BF Side",
    "BF to Opp Side",
    "Spiral Vortex",
    "Upside Flip",
    "ZigZag Snap",
    "Shrink & Fade",
    "Pulse Zoom",
    "Split Spread",
    "Hide Opp Notes",
    "Show Opp Notes",
    "Hide BF Notes",
    "Fade Notes 35%",
    "Hide Strums",
    "Wave Strum",
    "Drunk Sway",
    "360 Spin Drop",
    "Beat Bounce",
    "Ghost Fade",
    "Bounce Shift",
  )
}
