package com.example.data

import com.example.model.FnfChart
import com.example.model.FnfEngineFormat
import com.example.model.FnfNote
import com.example.model.FnfSection
import com.example.model.FnfSongEvent
import com.example.model.ModchartEvent
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private class MultiJsonReader(private val src: String) {
  private var pos = 0

  fun parseValue(): Any? {
    skipWhitespace()
    if (pos >= src.length) error("Unexpected end of JSON")
    return when (src[pos]) {
      '{' -> parseObject()
      '[' -> parseArray()
      '"' -> parseString()
      't', 'f' -> parseBoolean()
      'n' -> parseNull()
      '-', in '0'..'9' -> parseNumber()
      else -> error("Unexpected character '${src[pos]}' at index $pos")
    }
  }

  private fun parseObject(): Map<String, Any?> {
    expect('{')
    val map = LinkedHashMap<String, Any?>()
    skipWhitespace()
    if (peek('}')) {
      pos++
      return map
    }
    while (true) {
      skipWhitespace()
      val key = parseString()
      skipWhitespace()
      expect(':')
      val value = parseValue()
      map[key] = value
      skipWhitespace()
      when {
        peek(',') -> pos++
        peek('}') -> {
          pos++
          return map
        }
        else -> error("Expected ',' or '}' in object at index $pos")
      }
    }
  }

  private fun parseArray(): List<Any?> {
    expect('[')
    val list = ArrayList<Any?>()
    skipWhitespace()
    if (peek(']')) {
      pos++
      return list
    }
    while (true) {
      list.add(parseValue())
      skipWhitespace()
      when {
        peek(',') -> pos++
        peek(']') -> {
          pos++
          return list
        }
        else -> error("Expected ',' or ']' in array at index $pos")
      }
    }
  }

  private fun parseString(): String {
    expect('"')
    val sb = StringBuilder()
    while (pos < src.length) {
      val ch = src[pos++]
      when (ch) {
        '"' -> return sb.toString()
        '\\' -> {
          if (pos >= src.length) error("Unterminated escape in string")
          when (val esc = src[pos++]) {
            '"', '\\', '/' -> sb.append(esc)
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            'u' -> {
              if (pos + 4 > src.length) error("Invalid unicode escape")
              val code = src.substring(pos, pos + 4).toInt(16)
              sb.append(code.toChar())
              pos += 4
            }
            else -> sb.append(esc)
          }
        }
        else -> sb.append(ch)
      }
    }
    error("Unterminated string")
  }

  private fun parseBoolean(): Boolean {
    return if (src.startsWith("true", pos)) {
      pos += 4
      true
    } else if (src.startsWith("false", pos)) {
      pos += 5
      false
    } else {
      error("Invalid boolean at index $pos")
    }
  }

  private fun parseNull(): Any? {
    if (src.startsWith("null", pos)) {
      pos += 4
      return null
    }
    error("Invalid null at index $pos")
  }

  private fun parseNumber(): Double {
    val start = pos
    if (src[pos] == '-') pos++
    while (pos < src.length && src[pos] in '0'..'9') pos++
    if (pos < src.length && src[pos] == '.') {
      pos++
      while (pos < src.length && src[pos] in '0'..'9') pos++
    }
    if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
      pos++
      if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
      while (pos < src.length && src[pos] in '0'..'9') pos++
    }
    return src.substring(start, pos).toDouble()
  }

  private fun skipWhitespace() {
    while (pos < src.length && src[pos].isWhitespace()) pos++
  }

  private fun peek(c: Char): Boolean = pos < src.length && src[pos] == c

  private fun expect(c: Char) {
    if (pos >= src.length || src[pos] != c) error("Expected '$c' at index $pos")
    pos++
  }
}

@Suppress("UNCHECKED_CAST")
private fun Any?.asObj(): Map<String, Any?>? = this as? Map<String, Any?>

private fun Any?.asList(): List<Any?>? = this as? List<Any?>

private fun Map<String, Any?>.str(key: String, default: String = ""): String =
  (this[key] as? String)?.ifBlank { default } ?: default

private fun Map<String, Any?>.dbl(key: String, default: Double = 0.0): Double =
  (this[key] as? Number)?.toDouble() ?: default

private fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean =
  (this[key] as? Boolean) ?: default

data class VSliceMetadata(
  val songName: String,
  val bpm: Float,
  val player1: String,
  val player2: String,
  val gfVersion: String,
  val stage: String,
  val timeChanges: List<Pair<Double, Float>>,
)

object MultiEngineChartCodec {

  fun parseChart(
    rawJson: String,
    preferredDifficulty: String? = null,
    vSliceMetadata: VSliceMetadata? = null,
  ): Result<FnfChart> = runCatching {
    val cleaned = rawJson.trim().removePrefix("\uFEFF")
    val root = MultiJsonReader(cleaned).parseValue().asObj()
      ?: error("Chart JSON root must be an object.")

    // 1. Codename Engine detection: codenameChart == true OR strumLines array
    if (root.bool("codenameChart", false) || root["strumLines"].asList() != null) {
      return@runCatching parseCodenameChart(root)
    }

    // 2. V-Slice / P-Slice V-Slice format detection: notes is a Map<Difficulty, Array>
    val notesAsMap = root["notes"].asObj()
    if (notesAsMap != null) {
      return@runCatching parseVSliceChart(root, notesAsMap, preferredDifficulty, vSliceMetadata)
    }

    // 3. Psych / P-Slice / Kade / Forever / Nightmare section-based chart
    parseSectionBasedChart(root)
  }

  fun parseVSliceMetadata(rawJson: String): Result<VSliceMetadata> = runCatching {
    val cleaned = rawJson.trim().removePrefix("\uFEFF")
    val root = MultiJsonReader(cleaned).parseValue().asObj()
      ?: error("Metadata JSON root must be an object.")
    val songName = root.str("songName", root.str("song", "V-Slice Song"))
    val playData = root["playData"].asObj()
    val chars = playData?.get("characters").asObj()
    val player1 = chars?.str("player", "bf") ?: "bf"
    val player2 = chars?.str("opponent", "dad") ?: "dad"
    val gfVersion = chars?.str("girlfriend", "gf") ?: "gf"
    val stage = playData?.str("stage", "mainStage") ?: "stage"

    val rawChanges = root["timeChanges"].asList().orEmpty()
    val changes = rawChanges.mapNotNull { item ->
      val obj = item.asObj() ?: return@mapNotNull null
      val t = obj.dbl("t", 0.0)
      val bpm = obj.dbl("bpm", 120.0).toFloat().coerceAtLeast(20f)
      t to bpm
    }.sortedBy { it.first }
    val initialBpm = changes.firstOrNull()?.second ?: 120f

    VSliceMetadata(
      songName = songName,
      bpm = initialBpm,
      player1 = player1,
      player2 = player2,
      gfVersion = gfVersion,
      stage = stage,
      timeChanges = changes,
    )
  }

  private fun parseCodenameChart(root: Map<String, Any?>): FnfChart {
    val bpm = root.dbl("bpm", 120.0).toFloat().coerceAtLeast(20f)
    val speed = root.dbl("scrollSpeed", root.dbl("speed", 2.4)).toFloat().coerceIn(0.2f, 10f)
    val stage = root.str("stage", "stage")
    val noteTypes = root["noteTypes"].asList().orEmpty().mapNotNull { it as? String }

    val strumLines = root["strumLines"].asList().orEmpty()
    var player1 = "bf"
    var player2 = "dad"
    var gfVersion = "gf"
    val collectedNotes = mutableListOf<FnfNote>()

    for ((sIdx, lineAny) in strumLines.withIndex()) {
      val line = lineAny.asObj() ?: continue
      val typeNum = line.dbl("type", sIdx.toDouble()).roundToInt()
      val posStr = line.str("position", "").lowercase()
      val chars = line["characters"].asList().orEmpty().mapNotNull { it as? String }
      val firstChar = chars.firstOrNull()

      val isPlayer = when {
        posStr == "boyfriend" || posStr == "player" -> true
        posStr == "opponent" || posStr == "dad" -> false
        typeNum == 1 -> true
        typeNum == 0 -> false
        else -> sIdx == 1
      }
      if (isPlayer && firstChar != null) player1 = firstChar
      if (!isPlayer && typeNum == 0 && firstChar != null) player2 = firstChar
      if (typeNum == 2 && firstChar != null) gfVersion = firstChar

      // Skip extra non-4k GF vocal lines if both Opp and BF are populated, or map 0..3
      val rawNotes = line["notes"].asList().orEmpty()
      for (nAny in rawNotes) {
        val nObj = nAny.asObj() ?: continue
        val time = nObj.dbl("time", nObj.dbl("t", 0.0))
        val id = nObj.dbl("id", nObj.dbl("d", 0.0)).roundToInt().mod(4)
        val sLen = nObj.dbl("sLen", nObj.dbl("l", 0.0)).coerceAtLeast(0.0)
        val rawType = nObj["type"] ?: nObj["n"]
        val resolvedType = when (rawType) {
          is String -> rawType
          is Number -> {
            val idx = rawType.toInt()
            if (idx in 1..noteTypes.size) noteTypes[idx - 1]
            else if (idx == 0) ""
            else noteTypes.getOrNull(idx) ?: ""
          }
          else -> ""
        }
        val unifiedLane = if (isPlayer) id + 4 else id
        collectedNotes.add(
          FnfNote(
            strumTimeMs = time,
            lane = unifiedLane,
            sustainLengthMs = sLen,
            noteType = resolvedType,
          )
        )
      }
    }

    val codenameEvents = root["events"].asList().orEmpty().mapNotNull { item ->
      val obj = item.asObj() ?: return@mapNotNull null
      val t = obj.dbl("time", obj.dbl("t", 0.0))
      val name = obj.str("name", obj.str("e", "Custom Event"))
      val params = obj["params"].asList().orEmpty()
      val v1 = params.getOrNull(0)?.toString() ?: ""
      val v2 = params.getOrNull(1)?.toString() ?: ""
      FnfSongEvent(timeMs = t, eventName = name, value1 = v1, value2 = v2)
    }.sortedBy { it.timeMs }

    val sections = sliceNotesIntoSections(collectedNotes, bpm)
    return FnfChart(
      songName = root.str("song", root.str("songName", "Codename Chart")),
      bpm = bpm,
      speed = speed,
      needsVoices = true,
      player1 = player1,
      player2 = player2,
      gfVersion = gfVersion,
      stage = stage,
      sourceEngine = FnfEngineFormat.CODENAME,
      sections = sections,
      events = codenameEvents,
    )
  }

  private fun parseVSliceChart(
    root: Map<String, Any?>,
    notesByDiff: Map<String, Any?>,
    preferredDifficulty: String?,
    metadata: VSliceMetadata?,
  ): FnfChart {
    val diffs = notesByDiff.keys.toList().ifEmpty { listOf("hard") }
    val chosenDiff = when {
      preferredDifficulty != null && notesByDiff.containsKey(preferredDifficulty) -> preferredDifficulty
      notesByDiff.containsKey("hard") -> "hard"
      notesByDiff.containsKey("normal") -> "normal"
      else -> diffs.first()
    }

    val speedObj = root["scrollSpeed"].asObj()
    val speed = when {
      speedObj != null -> speedObj.dbl(chosenDiff, speedObj.dbl("default", 2.4)).toFloat()
      root["scrollSpeed"] is Number -> root.dbl("scrollSpeed", 2.4).toFloat()
      else -> 2.4f
    }.coerceIn(0.2f, 10f)

    val bpm = metadata?.bpm ?: root.dbl("bpm", 120.0).toFloat().coerceAtLeast(20f)
    val rawNotes = notesByDiff[chosenDiff].asList().orEmpty()
    val notes = rawNotes.mapNotNull { item ->
      val obj = item.asObj() ?: return@mapNotNull null
      val time = obj.dbl("t", obj.dbl("time", 0.0))
      val rawD = obj.dbl("d", obj.dbl("id", 0.0)).roundToInt().mod(8)
      val len = obj.dbl("l", obj.dbl("sLen", 0.0)).coerceAtLeast(0.0)
      val kind = obj.str("k", "")
      // V-Slice: 0..3 = Player, 4..7 = Opponent
      val unifiedLane = if (rawD < 4) rawD + 4 else rawD - 4
      FnfNote(
        strumTimeMs = time,
        lane = unifiedLane,
        sustainLengthMs = len,
        noteType = kind,
      )
    }.sortedBy { it.strumTimeMs }

    val vsliceEvents = root["events"].asList().orEmpty().mapNotNull { item ->
      val obj = item.asObj() ?: return@mapNotNull null
      val t = obj.dbl("t", 0.0)
      val name = obj.str("e", "Add Camera Zoom")
      val vObj = obj["v"].asObj()
      val v1 = vObj?.str("value1", vObj.str("target", vObj.str("num", ""))) ?: (obj["v"]?.toString() ?: "")
      val v2 = vObj?.str("value2", vObj.str("char", "")) ?: ""
      FnfSongEvent(timeMs = t, eventName = name, value1 = v1, value2 = v2)
    }.sortedBy { it.timeMs }

    val sections = sliceNotesIntoSections(notes, bpm)
    val versionStr = root.str("version", "")
    val isPSlice = root.containsKey("song") || versionStr.contains("p", ignoreCase = true)

    return FnfChart(
      songName = metadata?.songName ?: root.str("songName", root.str("song", "V-Slice Chart")),
      bpm = bpm,
      speed = speed,
      needsVoices = true,
      player1 = metadata?.player1 ?: "bf",
      player2 = metadata?.player2 ?: "dad",
      gfVersion = metadata?.gfVersion ?: "gf",
      stage = metadata?.stage ?: "stage",
      sourceEngine = if (isPSlice) FnfEngineFormat.P_SLICE else FnfEngineFormat.V_SLICE,
      activeDifficulty = chosenDiff,
      availableDifficulties = diffs,
      sections = sections,
      events = vsliceEvents,
    )
  }

  private fun parseSectionBasedChart(root: Map<String, Any?>): FnfChart {
    val songObj = root["song"].asObj() ?: root
    val rootFormat = root.str("format", songObj.str("format", "")).lowercase()
    val hasSectionBeats = songObj["notes"].asList().orEmpty().any {
      it.asObj()?.containsKey("sectionBeats") == true
    }
    val hasForeverAssetMod = songObj.containsKey("assetModifier")
    val hasKadeFields = songObj.containsKey("chartVersion") || (!hasSectionBeats && songObj.containsKey("validScore"))

    val detectedEngine = when {
      rootFormat.contains("nightmare") || songObj.containsKey("nightmare") -> FnfEngineFormat.NIGHTMARE
      rootFormat.contains("p_slice") || rootFormat.contains("pslice") -> FnfEngineFormat.P_SLICE
      hasForeverAssetMod -> FnfEngineFormat.FOREVER
      hasKadeFields && !rootFormat.contains("psych") -> FnfEngineFormat.KADE
      else -> FnfEngineFormat.PSYCH
    }

    val songName = songObj.str("song", "Imported Chart")
    val bpm = songObj.dbl("bpm", 120.0).toFloat().coerceAtLeast(20f)
    val speed = songObj.dbl("speed", 2.4).toFloat().coerceIn(0.2f, 10f)
    val needsVoices = songObj.bool("needsVoices", true)
    val player1 = songObj.str("player1", "bf")
    val player2 = songObj.str("player2", "dad")
    val gfVersion = songObj.str("gfVersion", songObj.str("player3", "gf"))
    val stage = songObj.str("stage", "stage")

    val notesArray = songObj["notes"].asList().orEmpty()
    val parsedSections = mutableListOf<FnfSection>()
    var activeBpm = bpm

    for ((i, item) in notesArray.withIndex()) {
      val secObj = item.asObj() ?: continue
      val mustHit = secObj.bool("mustHitSection", true)
      val changeBpm = secObj.bool("changeBPM", false)
      val secBpm = secObj.dbl("bpm", activeBpm.toDouble()).toFloat().coerceAtLeast(20f)
      if (changeBpm) activeBpm = secBpm

      val sectionBeats = if (secObj.containsKey("sectionBeats")) {
        secObj.dbl("sectionBeats", 4.0).toFloat().coerceAtLeast(0.5f)
      } else {
        val steps = secObj.dbl("lengthInSteps", 16.0).roundToInt().coerceAtLeast(1)
        steps / 4f
      }
      val lengthInSteps = secObj.dbl("lengthInSteps", (sectionBeats * 4f).toDouble()).roundToInt()
      val altAnim = secObj.bool("altAnim", false)

      val rawSectionNotes = secObj["sectionNotes"].asList().orEmpty()
      val sectionNotes = mutableListOf<FnfNote>()

      for (noteItem in rawSectionNotes) {
        val arr = noteItem.asList() ?: continue
        if (arr.size < 2) continue
        val strumTime = (arr[0] as? Number)?.toDouble() ?: 0.0
        val rawNoteData = ((arr[1] as? Number)?.toDouble() ?: 0.0).roundToInt()
        if (rawNoteData < 0) continue

        val sustainLength = if (arr.size >= 3) {
          ((arr[2] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
        } else {
          0.0
        }
        val noteType = if (arr.size >= 4) {
          when (val rawVal = arr[3]) {
            is String -> rawVal
            is Number -> when (rawVal.toInt()) {
              0 -> ""
              1 -> "Alt Animation"
              2 -> "Hurt Note"
              3 -> "No Animation"
              else -> rawVal.toString()
            }
            else -> ""
          }
        } else {
          ""
        }

        val unifiedLane = psychNoteDataToUnifiedLane(rawNoteData, mustHit)
        sectionNotes.add(
          FnfNote(
            strumTimeMs = strumTime,
            lane = unifiedLane,
            sustainLengthMs = sustainLength,
            noteType = noteType,
          )
        )
      }

      parsedSections.add(
        FnfSection(
          index = i,
          sectionBeats = sectionBeats,
          lengthInSteps = lengthInSteps,
          mustHitSection = mustHit,
          changeBpm = changeBpm,
          bpm = secBpm,
          altAnim = altAnim,
          notes = sectionNotes.sortedBy { it.strumTimeMs },
        )
      )
    }

    val parsedEvents = mutableListOf<FnfSongEvent>()
    val rawEvents = (songObj["events"].asList() ?: root["events"].asList()).orEmpty()
    for (evItem in rawEvents) {
      val pair = evItem.asList() ?: continue
      if (pair.size < 2) continue
      val evTime = (pair[0] as? Number)?.toDouble() ?: 0.0
      val subList = pair[1].asList() ?: continue
      for (subItem in subList) {
        val sub = subItem.asList() ?: continue
        val evName = sub.getOrNull(0)?.toString() ?: continue
        val v1 = sub.getOrNull(1)?.toString() ?: ""
        val v2 = sub.getOrNull(2)?.toString() ?: ""
        parsedEvents.add(FnfSongEvent(timeMs = evTime, eventName = evName, value1 = v1, value2 = v2))
      }
    }

    if (parsedSections.isEmpty()) {
      parsedSections.add(FnfSection(index = 0, bpm = bpm))
    }

    return FnfChart(
      songName = songName,
      bpm = bpm,
      speed = speed,
      needsVoices = needsVoices,
      player1 = player1,
      player2 = player2,
      gfVersion = gfVersion,
      stage = stage,
      sourceEngine = detectedEngine,
      sections = parsedSections,
      events = parsedEvents.sortedBy { it.timeMs },
    )
  }

  private fun sliceNotesIntoSections(notes: List<FnfNote>, bpm: Float): List<FnfSection> {
    val sorted = notes.sortedBy { it.strumTimeMs }
    val stepMs = FnfChart.stepCrochetMs(bpm)
    val sectionDuration = 16.0 * stepMs
    val maxTime = sorted.maxOfOrNull { it.strumTimeMs + it.sustainLengthMs } ?: sectionDuration * 2
    val sectionCount = ceil(maxTime / sectionDuration).toInt().coerceAtLeast(2)

    val buckets = Array(sectionCount) { mutableListOf<FnfNote>() }
    for (note in sorted) {
      val idx = (note.strumTimeMs / sectionDuration).toInt().coerceIn(0, sectionCount - 1)
      buckets[idx].add(note)
    }

    return buckets.mapIndexed { idx, bucket ->
      val p1Count = bucket.count { it.lane >= 4 }
      val p2Count = bucket.count { it.lane < 4 }
      FnfSection(
        index = idx,
        sectionBeats = 4f,
        lengthInSteps = 16,
        mustHitSection = p1Count >= p2Count,
        bpm = bpm,
        notes = bucket,
      )
    }
  }

  fun psychNoteDataToUnifiedLane(rawNoteData: Int, mustHitSection: Boolean): Int {
    val clamped = rawNoteData.mod(8)
    return if (mustHitSection) {
      if (clamped < 4) clamped + 4 else clamped - 4
    } else {
      clamped
    }
  }

  fun unifiedLaneToPsychNoteData(unifiedLane: Int, mustHitSection: Boolean): Int {
    val clamped = unifiedLane.mod(8)
    return if (mustHitSection) {
      if (clamped >= 4) clamped - 4 else clamped + 4
    } else {
      clamped
    }
  }

  fun parseEventsJson(rawJson: String): Result<List<FnfSongEvent>> = runCatching {
    val cleaned = rawJson.trim().removePrefix("\uFEFF")
    val parsedAny = MultiJsonReader(cleaned).parseValue()
    val events = mutableListOf<FnfSongEvent>()

    fun appendEventList(list: List<Any?>) {
      for (item in list) {
        when (item) {
          is List<*> -> {
            val evTime = (item.getOrNull(0) as? Number)?.toDouble() ?: continue
            val subAny = item.getOrNull(1)
            if (subAny is List<*>) {
              for (subItem in subAny) {
                val sub = subItem.asList() ?: continue
                val evName = sub.getOrNull(0)?.toString()?.takeIf { it.isNotBlank() } ?: continue
                val v1 = sub.getOrNull(1)?.toString() ?: ""
                val v2 = sub.getOrNull(2)?.toString() ?: ""
                events.add(FnfSongEvent(timeMs = evTime, eventName = evName, value1 = v1, value2 = v2))
              }
            }
          }
          is Map<*, *> -> {
            @Suppress("UNCHECKED_CAST")
            val obj = item as Map<String, Any?>
            val t = obj.dbl("timeMs", obj.dbl("time", obj.dbl("t", 0.0)))
            val name = obj.str("eventName", obj.str("name", obj.str("e", "")))
            if (name.isBlank()) continue
            val params = obj["params"].asList()
            val vObj = obj["v"].asObj()
            val v1 = when {
              obj.containsKey("value1") -> obj.str("value1", "")
              params != null -> params.getOrNull(0)?.toString() ?: ""
              vObj != null -> vObj.str("value1", vObj.str("target", vObj.str("num", "")))
              obj["v"] != null -> obj["v"].toString()
              else -> ""
            }
            val v2 = when {
              obj.containsKey("value2") -> obj.str("value2", "")
              params != null -> params.getOrNull(1)?.toString() ?: ""
              vObj != null -> vObj.str("value2", vObj.str("char", ""))
              else -> ""
            }
            events.add(FnfSongEvent(timeMs = t, eventName = name, value1 = v1, value2 = v2))
          }
        }
      }
    }

    when (parsedAny) {
      is List<*> -> appendEventList(parsedAny)
      is Map<*, *> -> {
        @Suppress("UNCHECKED_CAST")
        val root = parsedAny as Map<String, Any?>
        val songObj = root["song"].asObj()
        val rawEvents = songObj?.get("events").asList()
          ?: root["events"].asList()
          ?: error("Missing 'events' array in events JSON.")
        appendEventList(rawEvents)
      }
      else -> error("Invalid events JSON format.")
    }

    events.sortedBy { it.timeMs }
  }

  fun exportEventsJson(chart: FnfChart): String {
    val groupedEvents = chart.events.sortedBy { it.timeMs }.groupBy { it.timeMs }
    return buildString {
      appendLine("{")
      appendLine("  \"song\": {")
      if (groupedEvents.isEmpty()) {
        appendLine("    \"events\": []")
      } else {
        appendLine("    \"events\": [")
        val entries = groupedEvents.entries.toList()
        entries.forEachIndexed { gIdx, (timeMs, evList) ->
          val subItems = evList.joinToString(", ") { ev ->
            "[\"${escapeJson(ev.eventName)}\", \"${escapeJson(ev.value1)}\", \"${escapeJson(ev.value2)}\"]"
          }
          val comma = if (gIdx < entries.lastIndex) "," else ""
          appendLine("      [${formatNum(timeMs)}, [$subItems]]$comma")
        }
        appendLine("    ]")
      }
      appendLine("  }")
      append("}")
    }
  }

  fun exportChart(chart: FnfChart, targetEngine: FnfEngineFormat): String =
    when (targetEngine) {
      FnfEngineFormat.V_SLICE -> exportVSliceChartJson(chart)
      FnfEngineFormat.CODENAME -> exportCodenameChartJson(chart)
      FnfEngineFormat.PSYCH,
      FnfEngineFormat.P_SLICE,
      FnfEngineFormat.KADE,
      FnfEngineFormat.FOREVER,
      FnfEngineFormat.NIGHTMARE -> exportSectionBasedJson(chart, targetEngine)
    }

  fun exportVSliceChartJson(chart: FnfChart): String {
    val diff = chart.activeDifficulty.ifBlank { "hard" }
    val allNotes = chart.allNotesSorted()
    val sortedEvents = chart.events.sortedBy { it.timeMs }
    val sb = StringBuilder()
    sb.appendLine("{")
    sb.appendLine("  \"version\": \"2.0.0\",")
    sb.appendLine("  \"scrollSpeed\": {")
    sb.appendLine("    \"$diff\": ${formatNum(chart.speed.toDouble())}")
    sb.appendLine("  },")
    if (sortedEvents.isEmpty()) {
      sb.appendLine("  \"events\": [],")
    } else {
      sb.appendLine("  \"events\": [")
      sortedEvents.forEachIndexed { idx, ev ->
        val comma = if (idx < sortedEvents.lastIndex) "," else ""
        sb.appendLine("    { \"t\": ${formatNum(ev.timeMs)}, \"e\": \"${escapeJson(ev.eventName)}\", \"v\": { \"value1\": \"${escapeJson(ev.value1)}\", \"value2\": \"${escapeJson(ev.value2)}\" } }$comma")
      }
      sb.appendLine("  ],")
    }
    sb.appendLine("  \"notes\": {")
    sb.appendLine("    \"$diff\": [")
    allNotes.forEachIndexed { idx, note ->
      // V-Slice: 0..3 = Player, 4..7 = Opponent
      val d = if (note.lane >= 4) note.lane - 4 else note.lane + 4
      val kindPart = if (note.noteType.isNotEmpty()) ", \"k\": \"${escapeJson(note.noteType)}\"" else ""
      val comma = if (idx < allNotes.lastIndex) "," else ""
      sb.appendLine("      { \"t\": ${formatNum(note.strumTimeMs)}, \"d\": $d, \"l\": ${formatNum(note.sustainLengthMs)}$kindPart }$comma")
    }
    sb.appendLine("    ]")
    sb.appendLine("  }")
    sb.append("}")
    return sb.toString()
  }

  fun exportVSliceMetadataJson(chart: FnfChart): String {
    val diff = chart.activeDifficulty.ifBlank { "hard" }
    return buildString {
      appendLine("{")
      appendLine("  \"version\": \"2.2.4\",")
      appendLine("  \"songName\": \"${escapeJson(chart.songName)}\",")
      appendLine("  \"artist\": \"FunkinChart Studio\",")
      appendLine("  \"charter\": \"FunkinChart\",")
      appendLine("  \"playData\": {")
      appendLine("    \"difficulties\": [\"$diff\"],")
      appendLine("    \"characters\": {")
      appendLine("      \"player\": \"${escapeJson(chart.player1)}\",")
      appendLine("      \"girlfriend\": \"${escapeJson(chart.gfVersion)}\",")
      appendLine("      \"opponent\": \"${escapeJson(chart.player2)}\"")
      appendLine("    },")
      appendLine("    \"stage\": \"${escapeJson(chart.stage)}\",")
      appendLine("    \"noteStyle\": \"funkin\"")
      appendLine("  },")
      appendLine("  \"timeChanges\": [")
      appendLine("    { \"t\": 0, \"b\": 0, \"bpm\": ${formatNum(chart.bpm.toDouble())}, \"n\": 4, \"d\": 4, \"bt\": [4, 4, 4, 4] }")
      appendLine("  ]")
      append("}")
    }
  }

  fun exportCodenameChartJson(chart: FnfChart): String {
    val allNotes = chart.allNotesSorted()
    val oppNotes = allNotes.filter { it.lane < 4 }
    val bfNotes = allNotes.filter { it.lane >= 4 }
    val customTypes = allNotes.mapNotNull { it.noteType.takeIf { t -> t.isNotEmpty() } }.distinct()

    fun appendNotesList(sb: StringBuilder, list: List<FnfNote>) {
      list.forEachIndexed { idx, note ->
        val dir = note.lane % 4
        val typeIdx = if (note.noteType.isEmpty()) 0 else customTypes.indexOf(note.noteType) + 1
        val comma = if (idx < list.lastIndex) "," else ""
        sb.appendLine("        { \"time\": ${formatNum(note.strumTimeMs)}, \"id\": $dir, \"sLen\": ${formatNum(note.sustainLengthMs)}, \"type\": $typeIdx }$comma")
      }
    }

    return buildString {
      appendLine("{")
      appendLine("  \"codenameChart\": true,")
      appendLine("  \"song\": \"${escapeJson(chart.songName)}\",")
      appendLine("  \"bpm\": ${formatNum(chart.bpm.toDouble())},")
      appendLine("  \"scrollSpeed\": ${formatNum(chart.speed.toDouble())},")
      appendLine("  \"stage\": \"${escapeJson(chart.stage)}\",")
      append("  \"noteTypes\": [")
      append(customTypes.joinToString(", ") { "\"${escapeJson(it)}\"" })
      appendLine("],")
      appendLine("  \"strumLines\": [")
      appendLine("    {")
      appendLine("      \"type\": 0,")
      appendLine("      \"position\": \"opponent\",")
      appendLine("      \"characters\": [\"${escapeJson(chart.player2)}\"],")
      appendLine("      \"notes\": [")
      appendNotesList(this, oppNotes)
      appendLine("      ]")
      appendLine("    },")
      appendLine("    {")
      appendLine("      \"type\": 1,")
      appendLine("      \"position\": \"boyfriend\",")
      appendLine("      \"characters\": [\"${escapeJson(chart.player1)}\"],")
      appendLine("      \"notes\": [")
      appendNotesList(this, bfNotes)
      appendLine("      ]")
      appendLine("    }")
      appendLine("  ],")
      val sortedEvents = chart.events.sortedBy { it.timeMs }
      if (sortedEvents.isEmpty()) {
        appendLine("  \"events\": []")
      } else {
        appendLine("  \"events\": [")
        sortedEvents.forEachIndexed { idx, ev ->
          val comma = if (idx < sortedEvents.lastIndex) "," else ""
          appendLine("    { \"time\": ${formatNum(ev.timeMs)}, \"name\": \"${escapeJson(ev.eventName)}\", \"params\": [\"${escapeJson(ev.value1)}\", \"${escapeJson(ev.value2)}\"] }$comma")
        }
        appendLine("  ]")
      }
      append("}")
    }
  }

  fun exportSectionBasedJson(chart: FnfChart, engine: FnfEngineFormat): String {
    val sb = StringBuilder()
    sb.appendLine("{")
    sb.appendLine("  \"song\": {")
    sb.appendLine("    \"song\": \"${escapeJson(chart.songName)}\",")
    sb.appendLine("    \"bpm\": ${formatNum(chart.bpm.toDouble())},")
    sb.appendLine("    \"speed\": ${formatNum(chart.speed.toDouble())},")
    sb.appendLine("    \"needsVoices\": ${chart.needsVoices},")
    sb.appendLine("    \"player1\": \"${escapeJson(chart.player1)}\",")
    sb.appendLine("    \"player2\": \"${escapeJson(chart.player2)}\",")
    if (engine == FnfEngineFormat.FOREVER) {
      sb.appendLine("    \"assetModifier\": \"base\",")
    } else {
      sb.appendLine("    \"gfVersion\": \"${escapeJson(chart.gfVersion)}\",")
      sb.appendLine("    \"stage\": \"${escapeJson(chart.stage)}\",")
    }
    if (engine == FnfEngineFormat.KADE) {
      sb.appendLine("    \"chartVersion\": \"KE1.8\",")
    }
    sb.appendLine("    \"validScore\": true,")
    sb.appendLine("    \"notes\": [")

    chart.sections.forEachIndexed { secIdx, section ->
      sb.appendLine("      {")
      sb.appendLine("        \"sectionNotes\": [")
      val sortedNotes = section.notes.sortedBy { it.strumTimeMs }
      sortedNotes.forEachIndexed { nIdx, note ->
        val noteData = unifiedLaneToPsychNoteData(note.lane, section.mustHitSection)
        val typeSuffix = when {
          note.noteType.isEmpty() -> ""
          engine == FnfEngineFormat.KADE -> {
            val intId = when {
              note.noteType.contains("Alt", true) -> 1
              note.noteType.contains("Hurt", true) -> 2
              else -> 0
            }
            if (intId > 0) ", $intId" else ""
          }
          else -> ", \"${escapeJson(note.noteType)}\""
        }
        val comma = if (nIdx < sortedNotes.lastIndex) "," else ""
        sb.appendLine(
          "          [${formatNum(note.strumTimeMs)}, $noteData, ${formatNum(note.sustainLengthMs)}$typeSuffix]$comma"
        )
      }
      sb.appendLine("        ],")
      if (engine != FnfEngineFormat.KADE) {
        sb.appendLine("        \"sectionBeats\": ${formatNum(section.sectionBeats.toDouble())},")
      }
      sb.appendLine("        \"lengthInSteps\": ${section.stepCount},")
      sb.appendLine("        \"mustHitSection\": ${section.mustHitSection},")
      sb.appendLine("        \"bpm\": ${formatNum(section.bpm.toDouble())},")
      sb.appendLine("        \"changeBPM\": ${section.changeBpm},")
      sb.appendLine("        \"altAnim\": ${section.altAnim}")
      val secComma = if (secIdx < chart.sections.lastIndex) "," else ""
      sb.appendLine("      }$secComma")
    }

    sb.appendLine("    ],")
    val groupedEvents = chart.events.sortedBy { it.timeMs }.groupBy { it.timeMs }
    if (groupedEvents.isEmpty()) {
      sb.appendLine("    \"events\": []")
    } else {
      sb.appendLine("    \"events\": [")
      val entries = groupedEvents.entries.toList()
      entries.forEachIndexed { gIdx, (timeMs, evList) ->
        val subItems = evList.joinToString(", ") { ev ->
          "[\"${escapeJson(ev.eventName)}\", \"${escapeJson(ev.value1)}\", \"${escapeJson(ev.value2)}\"]"
        }
        val comma = if (gIdx < entries.lastIndex) "," else ""
        sb.appendLine("      [${formatNum(timeMs)}, [$subItems]]$comma")
      }
      sb.appendLine("    ]")
    }
    val formatTag = when (engine) {
      FnfEngineFormat.P_SLICE -> "p_slice_v1"
      FnfEngineFormat.NIGHTMARE -> "nightmare_v1"
      FnfEngineFormat.FOREVER -> "forever_v1"
      FnfEngineFormat.KADE -> "kade_legacy"
      else -> "psych_v1"
    }
    sb.appendLine("  },")
    sb.appendLine("  \"format\": \"$formatTag\"")
    sb.append("}")
    return sb.toString()
  }

  fun exportPsychLuaModchart(chart: FnfChart, events: List<ModchartEvent>): String {
    val sb = StringBuilder()
    sb.appendLine("-- Generated by FunkinChart Studio (Psych / P-Slice / Nightmare Lua Modchart)")
    sb.appendLine("-- Song: ${chart.songName} | BPM: ${chart.bpm}")
    sb.appendLine("local defaultStrumX = {}")
    sb.appendLine("local defaultStrumY = {}")
    sb.appendLine()
    sb.appendLine("function onSongStart()")
    sb.appendLine("  for i = 0, 7 do")
    sb.appendLine("    defaultStrumX[i] = getPropertyFromGroup('strumLineNotes', i, 'x')")
    sb.appendLine("    defaultStrumY[i] = getPropertyFromGroup('strumLineNotes', i, 'y')")
    sb.appendLine("  end")
    sb.appendLine("end")
    sb.appendLine()
    sb.appendLine("local hiddenNoteLanes = {}")
    sb.appendLine("local laneNoteAlpha = {}")
    sb.appendLine()
    sb.appendLine("function onUpdatePost(elapsed)")
    sb.appendLine("  for i = 0, getProperty('notes.length') - 1 do")
    sb.appendLine("    local d = getPropertyFromGroup('notes', i, 'noteData')")
    sb.appendLine("    local m = getPropertyFromGroup('notes', i, 'mustPress')")
    sb.appendLine("    local u = m and (d + 4) or d")
    sb.appendLine("    if hiddenNoteLanes[u] == true then")
    sb.appendLine("      setPropertyFromGroup('notes', i, 'visible', false)")
    sb.appendLine("    elseif laneNoteAlpha[u] ~= nil then")
    sb.appendLine("      setPropertyFromGroup('notes', i, 'alpha', laneNoteAlpha[u])")
    sb.appendLine("    end")
    sb.appendLine("  end")
    sb.appendLine("end")
    sb.appendLine()
    sb.appendLine("function onStepHit()")
    for ((idx, ev) in events.withIndex()) {
      val lanes = (0..7).filter { ev.matchesLane(it) }
      val durSec = ((ev.endStep - ev.startStep).coerceAtLeast(1f) * (FnfChart.stepCrochetMs(chart.bpm) / 1000.0))
      val durStr = String.format(Locale.US, "%.3f", durSec)
      sb.appendLine("  if curStep == ${ev.startStep.roundToInt()} then -- ${ev.name}")
      for (lane in lanes) {
        val tag = "fc_${idx}_$lane"
        if (ev.offsetX != 0f) sb.appendLine("    noteTweenX('${tag}_x', $lane, defaultStrumX[$lane] + ${ev.offsetX}, $durStr, '${ev.easing.psychLuaName}')")
        if (ev.offsetY != 0f) sb.appendLine("    noteTweenY('${tag}_y', $lane, defaultStrumY[$lane] + ${ev.offsetY}, $durStr, '${ev.easing.psychLuaName}')")
        if (ev.angleDeg != 0f) sb.appendLine("    noteTweenAngle('${tag}_ang', $lane, ${ev.angleDeg}, $durStr, '${ev.easing.psychLuaName}')")
        if (ev.alpha != 1f || !ev.strumsVisible) {
          val targetStrumA = if (ev.strumsVisible) ev.alpha else 0f
          sb.appendLine("    noteTweenAlpha('${tag}_a', $lane, $targetStrumA, $durStr, '${ev.easing.psychLuaName}')")
        }
        if (!ev.notesVisible) {
          sb.appendLine("    hiddenNoteLanes[$lane] = true")
        } else if (ev.noteAlpha != 1f) {
          sb.appendLine("    hiddenNoteLanes[$lane] = false")
          sb.appendLine("    laneNoteAlpha[$lane] = ${ev.noteAlpha}")
        } else {
          sb.appendLine("    hiddenNoteLanes[$lane] = false")
          sb.appendLine("    laneNoteAlpha[$lane] = 1")
        }
      }
      sb.appendLine("  end")
    }
    sb.appendLine("end")
    return sb.toString()
  }

  private fun formatNum(value: Double): String {
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) asLong.toString()
    else String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
  }

  private fun escapeJson(text: String): String =
    buildString(text.length) {
      for (c in text) {
        when (c) {
          '"' -> append("\\\"")
          '\\' -> append("\\\\")
          '\n' -> append("\\n")
          '\r' -> append("\\r")
          '\t' -> append("\\t")
          else -> append(c)
        }
      }
    }
}
