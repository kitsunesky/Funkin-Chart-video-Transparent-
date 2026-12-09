package com.example.model

import java.util.UUID
import kotlin.math.roundToInt

enum class FnfDirection(val label: String, val shortLabel: String, val index: Int) {
  LEFT("Left", "L", 0),
  DOWN("Down", "D", 1),
  UP("Up", "U", 2),
  RIGHT("Right", "R", 3);

  companion object {
    fun fromLane(lane: Int): FnfDirection = entries[lane.mod(4)]
  }
}

enum class NoteTypeOption(val psychValue: String, val displayLabel: String) {
  NORMAL("", "Normal"),
  ALT_ANIM("Alt Animation", "Alt Anim"),
  HURT("Hurt Note", "Hurt Note"),
  NO_ANIM("No Animation", "No Anim"),
  GF_SING("GF Sing", "GF Sing");

  companion object {
    fun fromRaw(raw: String): NoteTypeOption =
      entries.firstOrNull { it.psychValue.equals(raw.trim(), ignoreCase = true) } ?: NORMAL
  }
}

data class FnfNote(
  val id: String = UUID.randomUUID().toString(),
  val strumTimeMs: Double,
  /** Unified 8-lane index: 0..3 = Opponent (L,D,U,R), 4..7 = Player (L,D,U,R). */
  val lane: Int,
  val sustainLengthMs: Double = 0.0,
  val noteType: String = "",
) {
  val isPlayerSide: Boolean
    get() = lane in 4..7

  val direction: FnfDirection
    get() = FnfDirection.fromLane(lane)
}

data class FnfSection(
  val index: Int,
  val sectionBeats: Float = 4f,
  val lengthInSteps: Int = 16,
  val mustHitSection: Boolean = true,
  val changeBpm: Boolean = false,
  val bpm: Float = 120f,
  val altAnim: Boolean = false,
  val notes: List<FnfNote> = emptyList(),
) {
  val stepCount: Int
    get() = if (sectionBeats > 0f) (sectionBeats * 4f).roundToInt().coerceAtLeast(1)
    else lengthInSteps.coerceAtLeast(1)
}

enum class FnfEngineFormat(val label: String, val shortLabel: String) {
  PSYCH("Psych Engine", "Psych"),
  V_SLICE("V-Slice (Base)", "V-Slice"),
  P_SLICE("P-Slice", "P-Slice"),
  CODENAME("Codename Engine", "Codename"),
  KADE("Kade Engine", "Kade"),
  FOREVER("Forever Engine", "Forever"),
  NIGHTMARE("Nightmare Engine", "Nightmare"),
}

data class FnfSongEvent(
  val id: String = UUID.randomUUID().toString(),
  val timeMs: Double,
  val eventName: String,
  val value1: String = "",
  val value2: String = "",
)

enum class FnfEventPreset(val eventName: String, val defaultVal1: String, val defaultVal2: String) {
  ADD_CAMERA_ZOOM("Add Camera Zoom", "0.03", "0.04"),
  HEY("Hey!", "Both", ""),
  PLAY_ANIMATION("Play Animation", "hey", "bf"),
  CAMERA_FLASH("Camera Flash", "1.0", "FFFFFF"),
  SCREEN_SHAKE("Screen Shake", "0.02", "0.35"),
  CHANGE_CHARACTER("Change Character", "dad", "pico"),
  SET_GF_SPEED("Set GF Speed", "2", ""),
}

data class FnfChart(
  val songName: String = "Fresh Beat",
  val bpm: Float = 120f,
  val speed: Float = 2.4f,
  val needsVoices: Boolean = true,
  val player1: String = "bf",
  val player2: String = "dad",
  val gfVersion: String = "gf",
  val stage: String = "stage",
  val sourceEngine: FnfEngineFormat = FnfEngineFormat.PSYCH,
  val activeDifficulty: String = "hard",
  val availableDifficulties: List<String> = listOf("hard"),
  val sections: List<FnfSection> = emptyList(),
  val events: List<FnfSongEvent> = emptyList(),
) {
  fun allNotesSorted(): List<FnfNote> =
    sections.flatMap { it.notes }.sortedBy { it.strumTimeMs }

  fun sectionStartTimesMs(): List<Double> {
    val starts = ArrayList<Double>(sections.size)
    var currentTime = 0.0
    var activeBpm = bpm.coerceAtLeast(1f)
    for (section in sections) {
      starts.add(currentTime)
      if (section.changeBpm && section.bpm > 0f) {
        activeBpm = section.bpm
      }
      val stepMs = stepCrochetMs(activeBpm)
      currentTime += section.stepCount * stepMs
    }
    return starts
  }

  fun totalDurationMs(): Double {
    val starts = sectionStartTimesMs()
    var lastSectionEnd = 0.0
    if (sections.isNotEmpty()) {
      var activeBpm = bpm.coerceAtLeast(1f)
      for (section in sections) {
        if (section.changeBpm && section.bpm > 0f) {
          activeBpm = section.bpm
        }
        lastSectionEnd += section.stepCount * stepCrochetMs(activeBpm)
      }
    }
    val maxNoteEnd =
      allNotesSorted().maxOfOrNull { it.strumTimeMs + it.sustainLengthMs + 1500.0 } ?: 0.0
    return maxOf(lastSectionEnd, maxNoteEnd, 4000.0)
  }

  fun effectiveBpmAt(timeMs: Double): Float {
    val starts = sectionStartTimesMs()
    var activeBpm = bpm.coerceAtLeast(1f)
    for (i in sections.indices) {
      if (starts[i] <= timeMs + 0.001) {
        if (sections[i].changeBpm && sections[i].bpm > 0f) {
          activeBpm = sections[i].bpm
        }
      } else {
        break
      }
    }
    return activeBpm
  }

  fun timeToStep(timeMs: Double): Double {
    if (sections.isEmpty()) return timeMs / stepCrochetMs(bpm.coerceAtLeast(1f))
    var curTime = 0.0
    var curStep = 0.0
    var activeBpm = bpm.coerceAtLeast(1f)
    for (section in sections) {
      if (section.changeBpm && section.bpm > 0f) {
        activeBpm = section.bpm
      }
      val stepMs = stepCrochetMs(activeBpm)
      val secDuration = section.stepCount * stepMs
      if (timeMs <= curTime + secDuration) {
        return curStep + ((timeMs - curTime) / stepMs).coerceAtLeast(0.0)
      }
      curTime += secDuration
      curStep += section.stepCount
    }
    val tailStepMs = stepCrochetMs(activeBpm)
    return curStep + (timeMs - curTime) / tailStepMs
  }

  fun stepToTime(targetStep: Double): Double {
    if (sections.isEmpty()) return targetStep * stepCrochetMs(bpm.coerceAtLeast(1f))
    var curTime = 0.0
    var curStep = 0.0
    var activeBpm = bpm.coerceAtLeast(1f)
    for (section in sections) {
      if (section.changeBpm && section.bpm > 0f) {
        activeBpm = section.bpm
      }
      val stepMs = stepCrochetMs(activeBpm)
      if (targetStep <= curStep + section.stepCount) {
        return curTime + (targetStep - curStep).coerceAtLeast(0.0) * stepMs
      }
      curTime += section.stepCount * stepMs
      curStep += section.stepCount
    }
    return curTime + (targetStep - curStep) * stepCrochetMs(activeBpm)
  }

  fun sectionIndexAtTime(timeMs: Double): Int {
    val starts = sectionStartTimesMs()
    var idx = 0
    for (i in starts.indices) {
      if (starts[i] <= timeMs + 0.5) idx = i else break
    }
    return idx
  }

  companion object {
    fun stepCrochetMs(bpm: Float): Double = (60_000.0 / bpm.coerceAtLeast(1f)) / 4.0
    fun beatCrochetMs(bpm: Float): Double = 60_000.0 / bpm.coerceAtLeast(1f)
  }
}

enum class ModchartTarget(val label: String) {
  ALL("All Strums"),
  OPPONENT("Opponent (0-3)"),
  PLAYER("Player (4-7)"),
  LANE_0("Opp Left"),
  LANE_1("Opp Down"),
  LANE_2("Opp Up"),
  LANE_3("Opp Right"),
  LANE_4("BF Left"),
  LANE_5("BF Down"),
  LANE_6("BF Up"),
  LANE_7("BF Right");

  fun matchesLane(lane: Int): Boolean =
    when (this) {
      ALL -> true
      OPPONENT -> lane in 0..3
      PLAYER -> lane in 4..7
      LANE_0 -> lane == 0
      LANE_1 -> lane == 1
      LANE_2 -> lane == 2
      LANE_3 -> lane == 3
      LANE_4 -> lane == 4
      LANE_5 -> lane == 5
      LANE_6 -> lane == 6
      LANE_7 -> lane == 7
    }
}

enum class ModchartEasing(val label: String, val psychLuaName: String) {
  LINEAR("Linear", "linear"),
  SINE_IN_OUT("SineInOut", "sineInOut"),
  QUAD_OUT("QuadOut", "quadOut"),
  CUBIC_IN_OUT("CubicInOut", "cubeInOut"),
  BACK_OUT("BackOut", "backOut"),
  ELASTIC_OUT("ElasticOut", "elasticOut"),
  BOUNCE_OUT("BounceOut", "bounceOut"),
}

enum class ModchartBehavior(val label: String) {
  ACTIVE_WINDOW("Active Window"),
  TWEEN_HOLD("Tween & Hold"),
  PING_PONG("Ping-Pong Pulse"),
}

data class ModchartEvent(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "Strum Mod",
  val target: ModchartTarget = ModchartTarget.ALL,
  val startStep: Float = 0f,
  val endStep: Float = 16f,
  val easing: ModchartEasing = ModchartEasing.SINE_IN_OUT,
  val behavior: ModchartBehavior = ModchartBehavior.ACTIVE_WINDOW,
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  val waveAmpX: Float = 0f,
  val waveAmpY: Float = 0f,
  val waveSpeed: Float = 1.5f,
  val drunkAmp: Float = 0f,
  val angleDeg: Float = 0f,
  val scaleX: Float = 1f,
  val scaleY: Float = 1f,
  val alpha: Float = 1f,
)

data class LaneTransform(
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  val angleDeg: Float = 0f,
  val scaleX: Float = 1f,
  val scaleY: Float = 1f,
  val alpha: Float = 1f,
)

enum class ExportFormat(val label: String) {
  WEBM_ALPHA("WebM Alpha"),
  PNG_ZIP("PNG Sequence ZIP"),
  BOTH("Both WebM + PNG ZIP"),
}

enum class ExportResolution(val label: String, val width: Int, val height: Int) {
  HD_720("1280 x 720 (720p)", 1280, 720),
  FHD_1080("1920 x 1080 (1080p)", 1920, 1080),
  STRUM_STRIP("1280 x 480 (Strum Crop)", 1280, 480),
}

enum class ChartWorkspaceTab(val label: String) {
  GRID("Grid"),
  EVENTS("Events"),
  MODCHART("Mods"),
  NOTESKIN("Skin"),
  SECTION("Sec"),
  SONG("Song"),
  EXPORT("Export"),
}
