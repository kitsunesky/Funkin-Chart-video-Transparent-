package com.example.model

import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.floor

enum class NoteskinEnginePreset(val label: String) {
  AUTO("Auto (All Engines)"),
  PSYCH("Psych / P-Slice"),
  V_SLICE("V-Slice"),
  CODENAME("Codename"),
  KADE("Kade"),
  FOREVER("Forever"),
  NIGHTMARE("Nightmare"),
}

data class SparrowSubTexture(
  val name: String,
  val x: Int,
  val y: Int,
  val width: Int,
  val height: Int,
  val frameX: Int = 0,
  val frameY: Int = 0,
  val frameWidth: Int = width,
  val frameHeight: Int = height,
  val rotated: Boolean = false,
)

data class DirectionSpriteSet(
  val idleReceptor: List<SparrowSubTexture> = emptyList(),
  val pressReceptor: List<SparrowSubTexture> = emptyList(),
  val confirmReceptor: List<SparrowSubTexture> = emptyList(),
  val noteArrow: List<SparrowSubTexture> = emptyList(),
  val holdPiece: List<SparrowSubTexture> = emptyList(),
  val holdEnd: List<SparrowSubTexture> = emptyList(),
)

data class ParsedNoteskinAtlas(
  val subTextures: List<SparrowSubTexture>,
  val byDirection: Map<FnfDirection, DirectionSpriteSet>,
  val imagePathHint: String? = null,
  val enginePreset: NoteskinEnginePreset = NoteskinEnginePreset.AUTO,
) {
  val detectedNoteCount: Int
    get() = FnfDirection.entries.count { byDirection[it]?.noteArrow?.isNotEmpty() == true }

  val detectedReceptorCount: Int
    get() = FnfDirection.entries.count { byDirection[it]?.idleReceptor?.isNotEmpty() == true }

  val detectedConfirmCount: Int
    get() = FnfDirection.entries.count { byDirection[it]?.confirmReceptor?.isNotEmpty() == true }

  val detectedHoldCount: Int
    get() = FnfDirection.entries.count { byDirection[it]?.holdPiece?.isNotEmpty() == true }

  val hasMinimumSprites: Boolean
    get() = detectedNoteCount > 0 || detectedReceptorCount > 0
}

data class CustomNoteskin(
  val sheetName: String? = null,
  val xmlName: String? = null,
  val rawXml: String? = null,
  val enginePreset: NoteskinEnginePreset = NoteskinEnginePreset.AUTO,
  val bitmap: Bitmap? = null,
  val imageBitmap: ImageBitmap? = null,
  val atlas: ParsedNoteskinAtlas? = null,
  val enabled: Boolean = true,
) {
  val isReady: Boolean
    get() = enabled && bitmap != null && imageBitmap != null && atlas != null && atlas.hasMinimumSprites

  fun spriteSetFor(direction: FnfDirection): DirectionSpriteSet? = atlas?.byDirection?.get(direction)

  fun frameAt(frames: List<SparrowSubTexture>, timeMs: Double, fps: Float = 24f): SparrowSubTexture? {
    if (frames.isEmpty()) return null
    if (frames.size == 1) return frames[0]
    val idx = floor((timeMs / 1000.0) * fps).toInt().mod(frames.size)
    return frames[idx]
  }

  companion object {
    fun createWithBitmap(
      sheetName: String,
      bitmap: Bitmap,
      existing: CustomNoteskin,
    ): CustomNoteskin =
      existing.copy(
        sheetName = sheetName,
        bitmap = bitmap,
        imageBitmap = bitmap.asImageBitmap(),
        enabled = true,
      )
  }
}

data class CustomSplash(
  val sheetName: String? = null,
  val xmlName: String? = null,
  val rawXml: String? = null,
  val bitmap: Bitmap? = null,
  val imageBitmap: ImageBitmap? = null,
  val byDirection: Map<FnfDirection, List<SparrowSubTexture>> = emptyMap(),
  val totalFrames: Int = 0,
  val enabled: Boolean = true,
) {
  val detectedDirectionCount: Int
    get() = FnfDirection.entries.count { byDirection[it]?.isNotEmpty() == true }

  val isReady: Boolean
    get() = enabled && bitmap != null && imageBitmap != null && detectedDirectionCount > 0

  fun splashFrameAt(direction: FnfDirection, progress: Float): SparrowSubTexture? {
    val frames = byDirection[direction].orEmpty()
      .ifEmpty { FnfDirection.entries.firstNotNullOfOrNull { byDirection[it]?.takeIf { l -> l.isNotEmpty() } }.orEmpty() }
    if (frames.isEmpty()) return null
    val idx = (progress.coerceIn(0f, 0.999f) * frames.size).toInt().coerceIn(0, frames.lastIndex)
    return frames[idx]
  }
}

enum class IconBopStyle(val label: String) {
  CLASSIC("Classic Pulse"),
  PSYCH_TILT("Psych Tilt"),
  SNAP("Sharp Snap"),
  SINE("Smooth Wave"),
}

data class CustomRatingPopup(
  val sheetName: String? = null,
  val xmlName: String? = null,
  val rawXml: String? = null,
  val bitmap: Bitmap? = null,
  val imageBitmap: ImageBitmap? = null,
  val sick: List<SparrowSubTexture> = emptyList(),
  val good: List<SparrowSubTexture> = emptyList(),
  val bad: List<SparrowSubTexture> = emptyList(),
  val shit: List<SparrowSubTexture> = emptyList(),
  val miss: List<SparrowSubTexture> = emptyList(),
  val digits: Map<Int, List<SparrowSubTexture>> = emptyMap(),
  val totalFrames: Int = 0,
  val enabled: Boolean = true,
  // Individual PNG slots per rating popup (including miss)
  val sickPngName: String? = null,
  val sickPngBitmap: Bitmap? = null,
  val sickPngImageBitmap: ImageBitmap? = null,
  val goodPngName: String? = null,
  val goodPngBitmap: Bitmap? = null,
  val goodPngImageBitmap: ImageBitmap? = null,
  val badPngName: String? = null,
  val badPngBitmap: Bitmap? = null,
  val badPngImageBitmap: ImageBitmap? = null,
  val shitPngName: String? = null,
  val shitPngBitmap: Bitmap? = null,
  val shitPngImageBitmap: ImageBitmap? = null,
  val missPngName: String? = null,
  val missPngBitmap: Bitmap? = null,
  val missPngImageBitmap: ImageBitmap? = null,
  // Individual PNG slots per score/combo digit (0..9)
  val digitPngNames: Map<Int, String> = emptyMap(),
  val digitPngBitmaps: Map<Int, Bitmap> = emptyMap(),
  val digitPngImageBitmaps: Map<Int, ImageBitmap> = emptyMap(),
) {
  val detectedRatingsCount: Int
    get() = listOf(sick, good, bad, shit, miss).count { it.isNotEmpty() }

  val detectedDigitsCount: Int
    get() = (0..9).count { digits[it]?.isNotEmpty() == true }

  val detectedIndividualRatingsCount: Int
    get() = listOf(sickPngBitmap, goodPngBitmap, badPngBitmap, shitPngBitmap, missPngBitmap).count { it != null }

  val detectedIndividualDigitsCount: Int
    get() = (0..9).count { digitPngBitmaps[it] != null }

  val isSheetReady: Boolean
    get() = enabled && bitmap != null && imageBitmap != null && (detectedRatingsCount > 0 || detectedDigitsCount > 0)

  val isReady: Boolean
    get() = enabled && (isSheetReady || detectedIndividualRatingsCount > 0 || detectedIndividualDigitsCount > 0)

  fun individualRatingBitmap(label: String): Bitmap? {
    val key = label.lowercase()
    return when {
      key.contains("miss") -> missPngBitmap ?: shitPngBitmap
      key.contains("sick") || key.contains("ready") -> sickPngBitmap
      key.contains("good") -> goodPngBitmap
      key.contains("bad") -> badPngBitmap
      else -> shitPngBitmap
    }
  }

  fun individualRatingImageBitmap(label: String): ImageBitmap? {
    val key = label.lowercase()
    return when {
      key.contains("miss") -> missPngImageBitmap ?: shitPngImageBitmap
      key.contains("sick") || key.contains("ready") -> sickPngImageBitmap
      key.contains("good") -> goodPngImageBitmap
      key.contains("bad") -> badPngImageBitmap
      else -> shitPngImageBitmap
    }
  }

  fun frameForRating(label: String, ageMs: Double): SparrowSubTexture? {
    val key = label.lowercase()
    val preferred = when {
      key.contains("miss") -> miss.ifEmpty { shit }
      key.contains("sick") || key.contains("ready") -> sick
      key.contains("good") -> good
      key.contains("bad") -> bad
      else -> shit
    }
    val frames = preferred.ifEmpty {
      listOf(sick, good, bad, shit, miss).firstOrNull { it.isNotEmpty() }.orEmpty()
    }
    if (frames.isEmpty()) return null
    val idx = floor((ageMs.coerceAtLeast(0.0) / 1000.0) * 24.0).toInt().mod(frames.size)
    return frames[idx]
  }

  fun frameForDigit(digit: Int, ageMs: Double): SparrowSubTexture? {
    val frames = digits[digit].orEmpty()
    if (frames.isEmpty()) return null
    val idx = floor((ageMs.coerceAtLeast(0.0) / 1000.0) * 24.0).toInt().mod(frames.size)
    return frames[idx]
  }
}

enum class HealthDrainPreset(val label: String) {
  STANDARD("Standard FNF"),
  HARD_DRAIN("Hard Drain"),
  FAIR_TRADE("Fair Trade"),
  TRAINING_NO_DRAIN("No Drain"),
}

data class HealthDrainConfig(
  val enabled: Boolean = true,
  val opponentDrainEnabled: Boolean = true,
  val playerGainPerHit: Float = 0.045f,
  val holdGainBonus: Float = 0.04f,
  val opponentDrainPerHit: Float = 0.015f,
  val opponentDrainPerHold: Float = 0.008f,
  val missPenalty: Float = 0.28f,
  val opponentDrainFloor: Float = 0.30f,
  val startingHealth: Float = 1.0f,
) {
  companion object {
    fun fromPreset(preset: HealthDrainPreset): HealthDrainConfig =
      when (preset) {
        HealthDrainPreset.STANDARD -> HealthDrainConfig()
        HealthDrainPreset.HARD_DRAIN -> HealthDrainConfig(
          enabled = true,
          opponentDrainEnabled = true,
          playerGainPerHit = 0.032f,
          holdGainBonus = 0.028f,
          opponentDrainPerHit = 0.032f,
          opponentDrainPerHold = 0.018f,
          missPenalty = 0.38f,
          opponentDrainFloor = 0.14f,
          startingHealth = 1.0f,
        )
        HealthDrainPreset.FAIR_TRADE -> HealthDrainConfig(
          enabled = true,
          opponentDrainEnabled = true,
          playerGainPerHit = 0.045f,
          holdGainBonus = 0.04f,
          opponentDrainPerHit = 0.022f,
          opponentDrainPerHold = 0.012f,
          missPenalty = 0.24f,
          opponentDrainFloor = 0.22f,
          startingHealth = 1.0f,
        )
        HealthDrainPreset.TRAINING_NO_DRAIN -> HealthDrainConfig(
          enabled = false,
          opponentDrainEnabled = false,
          playerGainPerHit = 0.045f,
          holdGainBonus = 0.04f,
          opponentDrainPerHit = 0f,
          opponentDrainPerHold = 0f,
          missPenalty = 0f,
          opponentDrainFloor = 1.0f,
          startingHealth = 1.0f,
        )
      }
  }
}

enum class StatsFontPreset(val label: String) {
  DEFAULT_MONO("FNF Mono"),
  BOLD_SANS("Bold Sans"),
  SERIF_CLASSIC("Classic Serif"),
  CUSTOM_FILE("Custom Font"),
}

enum class RatingComboAnimStyle(val label: String) {
  CLASSIC_HOP("Classic Hop"),
  ELASTIC_POP("Elastic Pop"),
  SWIRL_SPIRAL("Swirl Spiral"),
  SHAKE_SLAM("Shake Slam"),
  FLOAT_DRIFT("Float Drift"),
  ZOOM_SNAP("Zoom Snap"),
  WAVE_CASCADE("Wave Cascade"),
  FLIP_SPIN("Flip Spin"),
  GRAVITY_ARC("Gravity Arc"),
  GLITCH_JITTER("Glitch Jitter"),
  SLIDE_LEFT("Slide Left"),
  BOUNCE_DROP("Bounce Drop"),
}

data class CustomSkinPack(
  val id: String,
  val name: String,
  val noteskinPreset: NoteskinEnginePreset = NoteskinEnginePreset.AUTO,
  val includesNoteskin: Boolean = false,
  val includesSplash: Boolean = false,
  val includesRatingPopup: Boolean = false,
  val includesDigits: Boolean = false,
  val assetSummary: String = "",
  val isBuiltIn: Boolean = false,
  val updatedAtLabel: String = "Local",
)

data class LoadedSkinPackAssets(
  val pack: CustomSkinPack,
  val noteskin: CustomNoteskin,
  val splash: CustomSplash,
  val ratingPopup: CustomRatingPopup,
)

data class CustomHudConfig(
  val oppIconName: String? = null,
  val oppIconBitmap: Bitmap? = null,
  val oppIconImageBitmap: ImageBitmap? = null,
  val oppWinningIconName: String? = null,
  val oppWinningIconBitmap: Bitmap? = null,
  val oppWinningIconImageBitmap: ImageBitmap? = null,
  val oppLosingIconName: String? = null,
  val oppLosingIconBitmap: Bitmap? = null,
  val oppLosingIconImageBitmap: ImageBitmap? = null,
  val oppAltIconName: String? = null,
  val oppAltIconBitmap: Bitmap? = null,
  val oppAltIconImageBitmap: ImageBitmap? = null,
  val bfIconName: String? = null,
  val bfIconBitmap: Bitmap? = null,
  val bfIconImageBitmap: ImageBitmap? = null,
  val bfWinningIconName: String? = null,
  val bfWinningIconBitmap: Bitmap? = null,
  val bfWinningIconImageBitmap: ImageBitmap? = null,
  val bfLosingIconName: String? = null,
  val bfLosingIconBitmap: Bitmap? = null,
  val bfLosingIconImageBitmap: ImageBitmap? = null,
  val bfAltIconName: String? = null,
  val bfAltIconBitmap: Bitmap? = null,
  val bfAltIconImageBitmap: ImageBitmap? = null,
  val oppBarColorArgb: Int = 0xFFAF66CE.toInt(),
  val bfBarColorArgb: Int = 0xFF31B0D1.toInt(),
  val healthBarLengthScale: Float = 1.0f,
  val healthBarHeightScale: Float = 1.0f,
  val iconSizeScale: Float = 1.0f,
  val iconBopStrength: Float = 0.16f,
  val iconBopBeats: Int = 1,
  val iconBopTiltDeg: Float = 10f,
  val iconBopStyle: IconBopStyle = IconBopStyle.PSYCH_TILT,
  val showScoreText: Boolean = true,
  val showTimeBar: Boolean = true,
  val showRatingPopup: Boolean = true,
  val ratingComboAnim: RatingComboAnimStyle = RatingComboAnimStyle.CLASSIC_HOP,
  val customHudTitle: String = "",
  val customRatingPopup: CustomRatingPopup = CustomRatingPopup(),
  val healthDrain: HealthDrainConfig = HealthDrainConfig(),
  val statsFontPreset: StatsFontPreset = StatsFontPreset.DEFAULT_MONO,
  val statsFontName: String? = null,
  val statsFontPath: String? = null,
  val statsFontScale: Float = 1.0f,
  val statsFontColorArgb: Int = 0xFFFFFFFF.toInt(),
  @Transient val customTypeface: Typeface? = null,
) {
  fun resolveTypeface(): Typeface =
    when (statsFontPreset) {
      StatsFontPreset.DEFAULT_MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      StatsFontPreset.BOLD_SANS -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      StatsFontPreset.SERIF_CLASSIC -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
      StatsFontPreset.CUSTOM_FILE -> customTypeface ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
}

object SparrowXmlParser {

  private val tagRegex = Regex("<SubTexture\\b([^>]*)/?>", RegexOption.IGNORE_CASE)
  private val atlasRegex = Regex("<TextureAtlas\\b([^>]*)>", RegexOption.IGNORE_CASE)
  private val attrRegex = Regex("([A-Za-z0-9_:-]+)\\s*=\\s*\"([^\"]*)\"")

  fun parseRatingPopup(rawXml: String): Result<CustomRatingPopup> = runCatching {
    val (_, subTextures) = parseRawSubTextures(rawXml)
    val grouped = LinkedHashMap<String, MutableList<SparrowSubTexture>>()
    val normalizedGrouped = LinkedHashMap<String, MutableList<SparrowSubTexture>>()
    for (st in subTextures) {
      val prefix = st.name.replace(Regex("\\d+$"), "").trim().lowercase()
      grouped.getOrPut(prefix) { mutableListOf() }.add(st)
      val norm = prefix.replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ").trim()
      normalizedGrouped.getOrPut(norm) { mutableListOf() }.add(st)
    }
    grouped.values.forEach { list -> list.sortBy { it.name } }
    normalizedGrouped.values.forEach { list -> list.sortBy { it.name } }

    val sick = findAnim(grouped, normalizedGrouped, listOf("sick", "rating sick", "judgement sick", "marvelous"))
    val good = findAnim(grouped, normalizedGrouped, listOf("good", "rating good", "judgement good"))
    val bad = findAnim(grouped, normalizedGrouped, listOf("bad", "rating bad", "judgement bad"))
    val shit = findAnim(grouped, normalizedGrouped, listOf("shit", "rating shit", "judgement shit", "awful"))
    val miss = findAnim(grouped, normalizedGrouped, listOf("miss", "rating miss", "judgement miss"))

    val digitsMap = LinkedHashMap<Int, List<SparrowSubTexture>>()
    for (d in 0..9) {
      val digitMatches = subTextures.filter { st ->
        val raw = st.name.trim().lowercase()
        val base = raw
          .replace(Regex("(?<=\\d)\\d{4}$"), "")
          .replace(Regex("[_ -]+\\d{4}$"), "")
          .trim()
        base == "num$d" ||
          base == "num $d" ||
          base == "num_$d" ||
          base == "num-$d" ||
          base == "digit$d" ||
          base == "digit $d" ||
          base == "digit_$d" ||
          base == "combo$d" ||
          base == "combo $d" ||
          base == "combo_$d" ||
          base == "$d"
      }.sortedBy { it.name }
      if (digitMatches.isNotEmpty()) {
        digitsMap[d] = digitMatches
      }
    }

    CustomRatingPopup(
      rawXml = rawXml,
      sick = sick,
      good = good,
      bad = bad,
      shit = shit,
      miss = miss,
      digits = digitsMap,
      totalFrames = subTextures.size,
      enabled = true,
    )
  }

  fun parseSplash(rawXml: String): Result<Pair<Map<FnfDirection, List<SparrowSubTexture>>, Int>> = runCatching {
    val (_, subTextures) = parseRawSubTextures(rawXml)
    val grouped = LinkedHashMap<String, MutableList<SparrowSubTexture>>()
    val normalizedGrouped = LinkedHashMap<String, MutableList<SparrowSubTexture>>()
    for (st in subTextures) {
      val prefix = st.name.replace(Regex("\\d+$"), "").trim().lowercase()
      grouped.getOrPut(prefix) { mutableListOf() }.add(st)
      val norm = prefix.replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ").trim()
      normalizedGrouped.getOrPut(norm) { mutableListOf() }.add(st)
    }
    grouped.values.forEach { list -> list.sortBy { it.name } }
    normalizedGrouped.values.forEach { list -> list.sortBy { it.name } }

    val byDir = FnfDirection.entries.associateWith { dir ->
      val dirName = dir.name.lowercase()
      val colorName = when (dir) {
        FnfDirection.LEFT -> "purple"
        FnfDirection.DOWN -> "blue"
        FnfDirection.UP -> "green"
        FnfDirection.RIGHT -> "red"
      }
      val candidates = listOf(
        "note splash $colorName 1",
        "note splash $colorName 2",
        "note splash $colorName",
        "$colorName splash",
        "splash $colorName",
        "note splash $dirName 1",
        "note splash $dirName",
        "$dirName splash",
        "splash $dirName",
        colorName,
        dirName,
      )
      val exact = findAnim(grouped, normalizedGrouped, candidates)
      exact.ifEmpty {
        // Fallback: any splash texture if custom sheet uses generic naming
        normalizedGrouped.entries.firstOrNull { (k, v) -> k.contains("splash") && v.isNotEmpty() }?.value.orEmpty()
      }
    }
    byDir to subTextures.size
  }

  private fun parseRawSubTextures(rawXml: String): Pair<String?, List<SparrowSubTexture>> {
    val cleaned = rawXml.trim().removePrefix("\uFEFF")
    val atlasMatch = atlasRegex.find(cleaned)
      ?: error("Missing <TextureAtlas> root tag in Sparrow XML.")

    val atlasAttrs = parseAttributes(atlasMatch.groupValues[1])
    val imagePathHint = atlasAttrs["imagePath"]

    val subTextures = mutableListOf<SparrowSubTexture>()
    for (match in tagRegex.findAll(cleaned)) {
      val attrs = parseAttributes(match.groupValues[1])
      val name = attrs["name"] ?: continue
      val x = attrs["x"]?.toIntOrNull() ?: continue
      val y = attrs["y"]?.toIntOrNull() ?: continue
      val w = attrs["width"]?.toIntOrNull() ?: continue
      val h = attrs["height"]?.toIntOrNull() ?: continue
      if (w <= 0 || h <= 0) continue

      val frameX = attrs["frameX"]?.toIntOrNull() ?: 0
      val frameY = attrs["frameY"]?.toIntOrNull() ?: 0
      val frameW = attrs["frameWidth"]?.toIntOrNull() ?: w
      val frameH = attrs["frameHeight"]?.toIntOrNull() ?: h
      val rotated = attrs["rotated"].equals("true", ignoreCase = true)

      subTextures.add(
        SparrowSubTexture(
          name = name,
          x = x,
          y = y,
          width = w,
          height = h,
          frameX = frameX,
          frameY = frameY,
          frameWidth = frameW.coerceAtLeast(1),
          frameHeight = frameH.coerceAtLeast(1),
          rotated = rotated,
        )
      )
    }

    if (subTextures.isEmpty()) {
      error("No <SubTexture> entries found in Sparrow XML.")
    }
    return imagePathHint to subTextures
  }

  fun parse(
    rawXml: String,
    preset: NoteskinEnginePreset = NoteskinEnginePreset.AUTO,
  ): Result<ParsedNoteskinAtlas> = runCatching {
    val (imagePathHint, subTextures) = parseRawSubTextures(rawXml)

    val grouped = LinkedHashMap<String, MutableList<SparrowSubTexture>>()
    val normalizedGrouped = LinkedHashMap<String, MutableList<SparrowSubTexture>>()
    for (st in subTextures) {
      val prefix = st.name.replace(Regex("\\d+$"), "").trim().lowercase()
      grouped.getOrPut(prefix) { mutableListOf() }.add(st)

      val norm = prefix.replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ").trim()
      normalizedGrouped.getOrPut(norm) { mutableListOf() }.add(st)
    }
    grouped.values.forEach { list -> list.sortBy { it.name } }
    normalizedGrouped.values.forEach { list -> list.sortBy { it.name } }

    val byDirection = FnfDirection.entries.associateWith { dir ->
      resolveDirectionSet(dir, preset, grouped, normalizedGrouped)
    }

    ParsedNoteskinAtlas(
      subTextures = subTextures,
      byDirection = byDirection,
      imagePathHint = imagePathHint,
      enginePreset = preset,
    )
  }

  private fun parseAttributes(raw: String): Map<String, String> {
    val map = HashMap<String, String>()
    for (m in attrRegex.findAll(raw)) {
      map[m.groupValues[1]] = m.groupValues[2]
    }
    return map
  }

  private fun findAnim(
    grouped: Map<String, List<SparrowSubTexture>>,
    normalizedGrouped: Map<String, List<SparrowSubTexture>>,
    candidates: List<String>,
  ): List<SparrowSubTexture> {
    for (c in candidates) {
      val key = c.lowercase()
      grouped[key]?.let { if (it.isNotEmpty()) return it }
      normalizedGrouped[key]?.let { if (it.isNotEmpty()) return it }
    }
    for (c in candidates) {
      val key = c.lowercase()
      val hit = normalizedGrouped.entries.firstOrNull { (k, v) -> k.contains(key) && v.isNotEmpty() }
      if (hit != null) return hit.value
    }
    return emptyList()
  }

  private fun resolveDirectionSet(
    dir: FnfDirection,
    preset: NoteskinEnginePreset,
    grouped: Map<String, List<SparrowSubTexture>>,
    normalizedGrouped: Map<String, List<SparrowSubTexture>>,
  ): DirectionSpriteSet {
    val dirName = dir.name.lowercase() // left, down, up, right
    val colorName = when (dir) {
      FnfDirection.LEFT -> "purple"
      FnfDirection.DOWN -> "blue"
      FnfDirection.UP -> "green"
      FnfDirection.RIGHT -> "red"
    }

    val foreverIdle = listOf("static $dirName", "$dirName static", "receptor $dirName", "strum $dirName")
    val vSliceIdle = listOf("static$dirName", "arrow$dirName", "static $dirName", "receptor$dirName")
    val stdIdle = listOf("arrow$dirName", "arrow static $dirName", "$dirName static", "static $dirName", "receptor $dirName")

    val idleCandidates = when (preset) {
      NoteskinEnginePreset.FOREVER -> foreverIdle + stdIdle
      NoteskinEnginePreset.V_SLICE -> vSliceIdle + stdIdle
      else -> stdIdle + foreverIdle + vSliceIdle
    }

    val pressCandidates = listOf(
      "$dirName press",
      "press $dirName",
      "arrow$dirName press",
      "press$dirName",
      "$colorName press",
    )

    val confirmCandidates = listOf(
      "$dirName confirm",
      "confirm $dirName",
      "arrow$dirName confirm",
      "confirm$dirName",
      "$colorName confirm",
    )

    val foreverNote = listOf("note $dirName", "$dirName note", "$colorName", "$colorName alone")
    val vSliceNote = listOf("note$dirName", "$colorName", "note $dirName", "$dirName note")
    val stdNote = listOf("$colorName", "$colorName alone", "$dirName note", "note $dirName", "$dirName arrow", "arrow $dirName")

    val noteCandidates = when (preset) {
      NoteskinEnginePreset.FOREVER -> foreverNote + stdNote
      NoteskinEnginePreset.V_SLICE -> vSliceNote + stdNote
      else -> stdNote + foreverNote + vSliceNote
    }

    val holdPieceCandidates = listOf(
      "$colorName hold piece",
      "$dirName hold piece",
      "$colorName hold",
      "$dirName hold",
      "hold piece $dirName",
      "hold$dirName",
    )

    val holdEndCandidates = buildList {
      if (dir == FnfDirection.LEFT) {
        add("pruple end hold") // Classic base-game FNF typo
      }
      add("$colorName hold end")
      add("$colorName end hold")
      add("$dirName hold end")
      add("$dirName end hold")
      add("hold end $dirName")
      add("holdend$dirName")
      add("$dirName tail")
      add("$colorName tail")
    }

    return DirectionSpriteSet(
      idleReceptor = findAnim(grouped, normalizedGrouped, idleCandidates),
      pressReceptor = findAnim(grouped, normalizedGrouped, pressCandidates),
      confirmReceptor = findAnim(grouped, normalizedGrouped, confirmCandidates),
      noteArrow = findAnim(grouped, normalizedGrouped, noteCandidates),
      holdPiece = findAnim(grouped, normalizedGrouped, holdPieceCandidates),
      holdEnd = findAnim(grouped, normalizedGrouped, holdEndCandidates),
    )
  }
}
