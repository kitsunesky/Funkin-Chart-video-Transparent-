package com.example.data

import com.example.model.FnfChart
import com.example.model.FnfNote
import com.example.model.FnfSection
import com.example.model.FnfSongEvent
import com.example.model.ModchartBehavior
import com.example.model.ModchartEasing
import com.example.model.ModchartEvent
import com.example.model.ModchartTarget

data class FnfStarterBundle(
  val id: String,
  val label: String,
  val chart: FnfChart,
  val modchartEvents: List<ModchartEvent>,
)

object SampleFnfCharts {

  fun starterBundles(): List<FnfStarterBundle> =
    listOf(
      buildFreshBeat(),
      buildBopeeboPractice(),
      buildBallisticModchart(),
    )

  private fun buildFreshBeat(): FnfStarterBundle {
    val bpm = 120f
    val stepMs = FnfChart.stepCrochetMs(bpm)
    val oppPattern = listOf(
      0 to 0.0, 2 to 0.0, 1 to stepMs * 2, 3 to 0.0,
      4 to 0.0, 6 to 0.0, 5 to 0.0, 7 to stepMs * 2,
      8 to 0.0, 10 to 0.0, 11 to 0.0, 12 to stepMs * 3,
    )
    val bfPattern = listOf(
      0 to 0.0, 2 to 0.0, 1 to stepMs * 2, 3 to 0.0,
      4 to 0.0, 5 to 0.0, 6 to 0.0, 7 to 0.0,
      8 to 0.0, 10 to stepMs * 2, 12 to 0.0, 14 to stepMs * 2,
    )

    val sections = (0 until 4).map { secIdx ->
      val mustHit = secIdx % 2 == 1
      val secStart = secIdx * 16 * stepMs
      val notes = if (!mustHit) {
        oppPattern.mapIndexed { idx, (step, sus) ->
          val dir = idx % 4
          FnfNote(strumTimeMs = secStart + step * stepMs, lane = dir, sustainLengthMs = sus)
        }
      } else {
        bfPattern.mapIndexed { idx, (step, sus) ->
          val dir = (idx * 3 + 1) % 4
          FnfNote(strumTimeMs = secStart + step * stepMs, lane = dir + 4, sustainLengthMs = sus)
        }
      }
      FnfSection(
        index = secIdx,
        sectionBeats = 4f,
        lengthInSteps = 16,
        mustHitSection = mustHit,
        bpm = bpm,
        notes = notes,
      )
    }

    return FnfStarterBundle(
      id = "fresh_beat",
      label = "Fresh Beat (120 BPM)",
      chart = FnfChart(
        songName = "Fresh Beat",
        bpm = bpm,
        speed = 2.4f,
        player1 = "bf",
        player2 = "dad",
        sections = sections,
        events = listOf(
          FnfSongEvent(timeMs = stepMs * 16, eventName = "Add Camera Zoom", value1 = "0.04", value2 = "0.04"),
          FnfSongEvent(timeMs = stepMs * 32, eventName = "Hey!", value1 = "Both", value2 = ""),
        ),
      ),
      modchartEvents = listOf(
        ModchartEvent(
          name = "Intro Wave",
          target = ModchartTarget.ALL,
          startStep = 16f,
          endStep = 48f,
          easing = ModchartEasing.SINE_IN_OUT,
          behavior = ModchartBehavior.ACTIVE_WINDOW,
          waveAmpY = 20f,
          waveSpeed = 1.25f,
        ),
      ),
    )
  }

  private fun buildBopeeboPractice(): FnfStarterBundle {
    val bpm = 100f
    val stepMs = FnfChart.stepCrochetMs(bpm)
    val sections = (0 until 4).map { secIdx ->
      val mustHit = secIdx % 2 == 1
      val secStart = secIdx * 16 * stepMs
      val laneBase = if (mustHit) 4 else 0
      val notes = listOf(0, 2, 4, 6, 8, 10, 12).mapIndexed { i, st ->
        val dir = i % 4
        val sus = if (st == 12) stepMs * 3 else 0.0
        FnfNote(
          strumTimeMs = secStart + st * stepMs,
          lane = laneBase + dir,
          sustainLengthMs = sus,
          noteType = if (st == 12) "Alt Animation" else "",
        )
      }
      FnfSection(
        index = secIdx,
        sectionBeats = 4f,
        lengthInSteps = 16,
        mustHitSection = mustHit,
        bpm = bpm,
        notes = notes,
      )
    }

    return FnfStarterBundle(
      id = "bopeebo_practice",
      label = "Bopeebo Warmup (100 BPM)",
      chart = FnfChart(
        songName = "Bopeebo Warmup",
        bpm = bpm,
        speed = 2.0f,
        player1 = "bf",
        player2 = "dad",
        sections = sections,
      ),
      modchartEvents = emptyList(),
    )
  }

  private fun buildBallisticModchart(): FnfStarterBundle {
    val bpm = 165f
    val stepMs = FnfChart.stepCrochetMs(bpm)
    val sections = (0 until 4).map { secIdx ->
      val mustHit = secIdx >= 2
      val secStart = secIdx * 16 * stepMs
      val laneBase = if (mustHit) 4 else 0
      val notes = (0 until 16 step 2).mapIndexed { idx, st ->
        val dir = listOf(0, 1, 2, 3, 2, 1, 0, 3)[idx % 8]
        FnfNote(
          strumTimeMs = secStart + st * stepMs,
          lane = laneBase + dir,
          sustainLengthMs = if (st == 14) stepMs * 2 else 0.0,
        )
      }
      FnfSection(
        index = secIdx,
        sectionBeats = 4f,
        lengthInSteps = 16,
        mustHitSection = mustHit,
        bpm = bpm,
        notes = notes,
      )
    }

    return FnfStarterBundle(
      id = "ballistic_mod",
      label = "Modchart Showcase (165 BPM)",
      chart = FnfChart(
        songName = "Modchart Showcase",
        bpm = bpm,
        speed = 3.1f,
        player1 = "bf",
        player2 = "whitty",
        sections = sections,
        events = listOf(
          FnfSongEvent(timeMs = stepMs * 32, eventName = "Camera Flash", value1 = "0.7", value2 = "FFFFFF"),
          FnfSongEvent(timeMs = stepMs * 48, eventName = "Screen Shake", value1 = "0.02", value2 = "0.35"),
        ),
      ),
      modchartEvents = listOf(
        ModchartEvent(
          name = "Opp Ghost Sway",
          target = ModchartTarget.OPPONENT,
          startStep = 0f,
          endStep = 32f,
          easing = ModchartEasing.SINE_IN_OUT,
          behavior = ModchartBehavior.ACTIVE_WINDOW,
          drunkAmp = 28f,
          waveAmpY = 18f,
          waveSpeed = 1.8f,
          alpha = 0.72f,
        ),
        ModchartEvent(
          name = "360 Drop",
          target = ModchartTarget.PLAYER,
          startStep = 28f,
          endStep = 36f,
          easing = ModchartEasing.BACK_OUT,
          behavior = ModchartBehavior.TWEEN_HOLD,
          angleDeg = 360f,
          scaleX = 1.12f,
          scaleY = 1.12f,
        ),
        ModchartEvent(
          name = "Finisher Bounce",
          target = ModchartTarget.ALL,
          startStep = 36f,
          endStep = 64f,
          easing = ModchartEasing.ELASTIC_OUT,
          behavior = ModchartBehavior.ACTIVE_WINDOW,
          waveAmpX = 22f,
          waveAmpY = 26f,
          waveSpeed = 2.2f,
        ),
      ),
    )
  }
}
