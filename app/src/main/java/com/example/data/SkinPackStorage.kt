package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.CustomNoteskin
import com.example.model.CustomRatingPopup
import com.example.model.CustomSkinPack
import com.example.model.CustomSplash
import com.example.model.FnfDirection
import com.example.model.LoadedSkinPackAssets
import com.example.model.NoteskinEnginePreset
import com.example.model.SparrowXmlParser
import com.example.render.FnfNotePalette
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object SkinPackStorage {
  private const val DIR_NAME = "skin_packs"
  const val BUILTIN_NEON_ID = "pack_builtin_neon"
  const val BUILTIN_RETRO_ID = "pack_builtin_retro"

  fun builtInPacks(): List<CustomSkinPack> = listOf(
    CustomSkinPack(
      id = BUILTIN_NEON_ID,
      name = "2021 Neon Classic",
      noteskinPreset = NoteskinEnginePreset.PSYCH,
      includesNoteskin = true,
      includesSplash = true,
      includesRatingPopup = true,
      includesDigits = true,
      assetSummary = "Noteskin + Splash + 5 Ratings + 0-9 Digits",
      isBuiltIn = true,
      updatedAtLabel = "Built-in",
    ),
    CustomSkinPack(
      id = BUILTIN_RETRO_ID,
      name = "Pixel Retro Pack",
      noteskinPreset = NoteskinEnginePreset.KADE,
      includesNoteskin = true,
      includesSplash = true,
      includesRatingPopup = true,
      includesDigits = true,
      assetSummary = "Pixel Noteskin + Square Burst + 5 Ratings + 0-9 Digits",
      isBuiltIn = true,
      updatedAtLabel = "Built-in",
    ),
  )

  fun listLocalUserPacks(context: Context): List<CustomSkinPack> {
    val root = File(context.filesDir, DIR_NAME)
    if (!root.exists() || !root.isDirectory) return emptyList()
    return root.listFiles()
      ?.filter { it.isDirectory }
      ?.mapNotNull { dir ->
        val metaFile = File(dir, "meta.json")
        if (!metaFile.exists()) return@mapNotNull null
        runCatching {
          val obj = JSONObject(metaFile.readText())
          val presetName = obj.optString("noteskinPreset", NoteskinEnginePreset.AUTO.name)
          val preset = NoteskinEnginePreset.entries.firstOrNull { it.name == presetName } ?: NoteskinEnginePreset.AUTO
          CustomSkinPack(
            id = dir.name,
            name = obj.optString("name", dir.name),
            noteskinPreset = preset,
            includesNoteskin = obj.optBoolean("includesNoteskin", false),
            includesSplash = obj.optBoolean("includesSplash", false),
            includesRatingPopup = obj.optBoolean("includesRatingPopup", false),
            includesDigits = obj.optBoolean("includesDigits", false),
            assetSummary = obj.optString("assetSummary", "Custom Skin Pack"),
            isBuiltIn = false,
            updatedAtLabel = obj.optString("updatedAtLabel", "Saved locally"),
          )
        }.getOrNull()
      }
      ?.sortedByDescending { it.updatedAtLabel }
      .orEmpty()
  }

  fun sanitizePackId(rawName: String): String {
    val slug = rawName.lowercase()
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
      .take(28)
      .ifBlank { "pack" }
    val stamp = (System.currentTimeMillis() % 1_000_000L).toString()
    return "pack_${slug}_$stamp"
  }

  fun buildAssetSummary(
    noteskin: CustomNoteskin,
    splash: CustomSplash,
    popup: CustomRatingPopup,
  ): String {
    val parts = mutableListOf<String>()
    if (noteskin.bitmap != null || noteskin.rawXml != null) parts += "Noteskin"
    if (splash.bitmap != null || splash.rawXml != null) parts += "Splash"
    val ratingCnt = listOf(
      popup.sickPngBitmap,
      popup.goodPngBitmap,
      popup.badPngBitmap,
      popup.shitPngBitmap,
      popup.missPngBitmap,
    ).count { it != null }
    if (ratingCnt > 0) parts += "$ratingCnt Ratings"
    else if (popup.bitmap != null || popup.rawXml != null) parts += "Rating Sheet"
    if (popup.detectedIndividualDigitsCount > 0) parts += "${popup.detectedIndividualDigitsCount} Digits"
    return if (parts.isEmpty()) "HUD Color & Font Pack" else parts.joinToString(" + ")
  }

  fun savePack(
    context: Context,
    packId: String,
    packName: String,
    noteskin: CustomNoteskin,
    splash: CustomSplash,
    ratingPopup: CustomRatingPopup,
  ): CustomSkinPack {
    val cleanId = packId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80).ifBlank { sanitizePackId(packName) }
    val cleanName = packName.trim().take(80).ifBlank { "Custom Skin Pack" }
    val packDir = File(File(context.filesDir, DIR_NAME), cleanId).apply { mkdirs() }

    noteskin.bitmap?.let { writePng(File(packDir, "noteskin.png"), it) }
    noteskin.rawXml?.let { File(packDir, "noteskin.xml").writeText(it) }

    splash.bitmap?.let { writePng(File(packDir, "splash.png"), it) }
    splash.rawXml?.let { File(packDir, "splash.xml").writeText(it) }

    ratingPopup.bitmap?.let { writePng(File(packDir, "rating_sheet.png"), it) }
    ratingPopup.rawXml?.let { File(packDir, "rating_sheet.xml").writeText(it) }

    ratingPopup.sickPngBitmap?.let { writePng(File(packDir, "rating_sick.png"), it) }
    ratingPopup.goodPngBitmap?.let { writePng(File(packDir, "rating_good.png"), it) }
    ratingPopup.badPngBitmap?.let { writePng(File(packDir, "rating_bad.png"), it) }
    ratingPopup.shitPngBitmap?.let { writePng(File(packDir, "rating_shit.png"), it) }
    ratingPopup.missPngBitmap?.let { writePng(File(packDir, "rating_miss.png"), it) }

    val savedDigits = JSONArray()
    for (d in 0..9) {
      ratingPopup.digitPngBitmaps[d]?.let { bmp ->
        writePng(File(packDir, "digit_$d.png"), bmp)
        savedDigits.put(d)
      }
    }

    val includesNoteskin = noteskin.bitmap != null && noteskin.rawXml != null
    val includesSplash = splash.bitmap != null && splash.rawXml != null
    val includesRatingPopup = ratingPopup.isReady
    val includesDigits = ratingPopup.detectedIndividualDigitsCount > 0 || ratingPopup.detectedDigitsCount > 0
    val summary = buildAssetSummary(noteskin, splash, ratingPopup)
    val stamp = java.text.SimpleDateFormat("MMM dd HH:mm", java.util.Locale.US).format(java.util.Date())

    val metaJson = JSONObject().apply {
      put("id", cleanId)
      put("name", cleanName)
      put("noteskinPreset", noteskin.enginePreset.name)
      put("includesNoteskin", includesNoteskin)
      put("includesSplash", includesSplash)
      put("includesRatingPopup", includesRatingPopup)
      put("includesDigits", includesDigits)
      put("assetSummary", summary)
      put("updatedAtLabel", stamp)
      put("noteskinSheetName", noteskin.sheetName ?: "NOTE_assets.png")
      put("noteskinXmlName", noteskin.xmlName ?: "NOTE_assets.xml")
      put("splashSheetName", splash.sheetName ?: "noteSplashes.png")
      put("splashXmlName", splash.xmlName ?: "noteSplashes.xml")
      put("ratingSheetName", ratingPopup.sheetName ?: "ratings.png")
      put("ratingXmlName", ratingPopup.xmlName ?: "ratings.xml")
      put("digits", savedDigits)
    }
    File(packDir, "meta.json").writeText(metaJson.toString(2))

    return CustomSkinPack(
      id = cleanId,
      name = cleanName,
      noteskinPreset = noteskin.enginePreset,
      includesNoteskin = includesNoteskin,
      includesSplash = includesSplash,
      includesRatingPopup = includesRatingPopup,
      includesDigits = includesDigits,
      assetSummary = summary,
      isBuiltIn = false,
      updatedAtLabel = stamp,
    )
  }

  fun loadPackAssets(context: Context, packId: String): LoadedSkinPackAssets? {
    if (packId == BUILTIN_NEON_ID) return createBuiltInNeonPack()
    if (packId == BUILTIN_RETRO_ID) return createBuiltInRetroPack()

    val packDir = File(File(context.filesDir, DIR_NAME), packId)
    val metaFile = File(packDir, "meta.json")
    if (!metaFile.exists()) return null

    return runCatching {
      val meta = JSONObject(metaFile.readText())
      val preset = NoteskinEnginePreset.entries.firstOrNull {
        it.name == meta.optString("noteskinPreset", NoteskinEnginePreset.AUTO.name)
      } ?: NoteskinEnginePreset.AUTO

      val nsBmp = readPng(File(packDir, "noteskin.png"))
      val nsXml = File(packDir, "noteskin.xml").takeIf { it.exists() }?.readText()
      val nsAtlas = nsXml?.let { SparrowXmlParser.parse(it, preset).getOrNull() }
      val noteskin = CustomNoteskin(
        sheetName = meta.optString("noteskinSheetName", "NOTE_assets.png").takeIf { nsBmp != null },
        xmlName = meta.optString("noteskinXmlName", "NOTE_assets.xml").takeIf { nsXml != null },
        rawXml = nsXml,
        enginePreset = preset,
        bitmap = nsBmp,
        imageBitmap = nsBmp?.asImageBitmap(),
        atlas = nsAtlas,
        enabled = nsBmp != null && nsAtlas != null,
      )

      val spBmp = readPng(File(packDir, "splash.png"))
      val spXml = File(packDir, "splash.xml").takeIf { it.exists() }?.readText()
      val spParsed = spXml?.let { SparrowXmlParser.parseSplash(it).getOrNull() }
      val splash = CustomSplash(
        sheetName = meta.optString("splashSheetName", "noteSplashes.png").takeIf { spBmp != null },
        xmlName = meta.optString("splashXmlName", "noteSplashes.xml").takeIf { spXml != null },
        rawXml = spXml,
        bitmap = spBmp,
        imageBitmap = spBmp?.asImageBitmap(),
        byDirection = spParsed?.first.orEmpty(),
        totalFrames = spParsed?.second ?: 0,
        enabled = spBmp != null && (spParsed?.first?.isNotEmpty() == true),
      )

      val rsBmp = readPng(File(packDir, "rating_sheet.png"))
      val rsXml = File(packDir, "rating_sheet.xml").takeIf { it.exists() }?.readText()
      val parsedSheet = rsXml?.let { SparrowXmlParser.parseRatingPopup(it).getOrNull() } ?: CustomRatingPopup()

      val sickBmp = readPng(File(packDir, "rating_sick.png"))
      val goodBmp = readPng(File(packDir, "rating_good.png"))
      val badBmp = readPng(File(packDir, "rating_bad.png"))
      val shitBmp = readPng(File(packDir, "rating_shit.png"))
      val missBmp = readPng(File(packDir, "rating_miss.png"))

      val digitNames = HashMap<Int, String>()
      val digitBmps = HashMap<Int, Bitmap>()
      val digitImgs = HashMap<Int, androidx.compose.ui.graphics.ImageBitmap>()
      for (d in 0..9) {
        readPng(File(packDir, "digit_$d.png"))?.let { bmp ->
          digitNames[d] = "num$d.png"
          digitBmps[d] = bmp
          digitImgs[d] = bmp.asImageBitmap()
        }
      }

      val ratingPopup = parsedSheet.copy(
        sheetName = meta.optString("ratingSheetName", "ratings.png").takeIf { rsBmp != null },
        xmlName = meta.optString("ratingXmlName", "ratings.xml").takeIf { rsXml != null },
        bitmap = rsBmp,
        imageBitmap = rsBmp?.asImageBitmap(),
        sickPngName = if (sickBmp != null) "sick.png" else null,
        sickPngBitmap = sickBmp,
        sickPngImageBitmap = sickBmp?.asImageBitmap(),
        goodPngName = if (goodBmp != null) "good.png" else null,
        goodPngBitmap = goodBmp,
        goodPngImageBitmap = goodBmp?.asImageBitmap(),
        badPngName = if (badBmp != null) "bad.png" else null,
        badPngBitmap = badBmp,
        badPngImageBitmap = badBmp?.asImageBitmap(),
        shitPngName = if (shitBmp != null) "shit.png" else null,
        shitPngBitmap = shitBmp,
        shitPngImageBitmap = shitBmp?.asImageBitmap(),
        missPngName = if (missBmp != null) "miss.png" else null,
        missPngBitmap = missBmp,
        missPngImageBitmap = missBmp?.asImageBitmap(),
        digitPngNames = digitNames,
        digitPngBitmaps = digitBmps,
        digitPngImageBitmaps = digitImgs,
        enabled = true,
      )

      val pack = CustomSkinPack(
        id = packId,
        name = meta.optString("name", packId),
        noteskinPreset = preset,
        includesNoteskin = meta.optBoolean("includesNoteskin", noteskin.isReady),
        includesSplash = meta.optBoolean("includesSplash", splash.isReady),
        includesRatingPopup = meta.optBoolean("includesRatingPopup", ratingPopup.isReady),
        includesDigits = meta.optBoolean("includesDigits", digitBmps.isNotEmpty()),
        assetSummary = meta.optString("assetSummary", "Custom Skin Pack"),
        isBuiltIn = false,
        updatedAtLabel = meta.optString("updatedAtLabel", "Saved locally"),
      )

      LoadedSkinPackAssets(
        pack = pack,
        noteskin = noteskin,
        splash = splash,
        ratingPopup = ratingPopup,
      )
    }.getOrNull()
  }

  fun deleteLocalPack(context: Context, packId: String): Boolean {
    if (packId == BUILTIN_NEON_ID || packId == BUILTIN_RETRO_ID) return false
    val dir = File(File(context.filesDir, DIR_NAME), packId)
    return if (dir.exists()) dir.deleteRecursively() else false
  }

  private fun writePng(file: File, bmp: Bitmap) {
    FileOutputStream(file).use { out ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
  }

  private fun readPng(file: File): Bitmap? {
    if (!file.exists()) return null
    val opts = BitmapFactory.Options().apply {
      inPreferredConfig = Bitmap.Config.ARGB_8888
      inMutable = false
    }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
  }

  // Procedural Complete Pack Generators (Noteskin PNG+XML + Splash PNG+XML + 5 Ratings + 0..9 Digits)
  private fun createBuiltInNeonPack(): LoadedSkinPackAssets =
    buildProceduralPack(
      pack = builtInPacks()[0],
      pixelStyle = false,
      palette = mapOf(
        FnfDirection.LEFT to 0xFFD946EF.toInt(),
        FnfDirection.DOWN to 0xFF00F5FF.toInt(),
        FnfDirection.UP to 0xFF39FF14.toInt(),
        FnfDirection.RIGHT to 0xFFFF2E63.toInt(),
      ),
    )

  private fun createBuiltInRetroPack(): LoadedSkinPackAssets =
    buildProceduralPack(
      pack = builtInPacks()[1],
      pixelStyle = true,
      palette = mapOf(
        FnfDirection.LEFT to 0xFFA855F7.toInt(),
        FnfDirection.DOWN to 0xFF38BDF8.toInt(),
        FnfDirection.UP to 0xFF4ADE80.toInt(),
        FnfDirection.RIGHT to 0xFFFB7185.toInt(),
      ),
    )

  private fun buildProceduralPack(
    pack: CustomSkinPack,
    pixelStyle: Boolean,
    palette: Map<FnfDirection, Int>,
  ): LoadedSkinPackAssets {
    val cell = 96
    val dirs = FnfDirection.entries
    // Sheet layout: 4 rows (dirs) x 5 columns (idle, confirm, note, holdPiece, holdEnd)
    val sheet = Bitmap.createBitmap(cell * 5, cell * 4, Bitmap.Config.ARGB_8888)
    val c = Canvas(sheet)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG.takeIf { !pixelStyle } ?: 0).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG.takeIf { !pixelStyle } ?: 0).apply {
      style = Paint.Style.STROKE
      strokeJoin = Paint.Join.ROUND
    }
    val xml = StringBuilder("<TextureAtlas imagePath=\"noteskin.png\">\n")

    val path = Path()
    val inner = Path()
    FnfNotePalette.UP_ARROW_POINTS.forEachIndexed { idx, (px, py) ->
      if (idx == 0) {
        path.moveTo(px, py)
        inner.moveTo(px * 0.65f, py * 0.65f)
      } else {
        path.lineTo(px, py)
        inner.lineTo(px * 0.65f, py * 0.65f)
      }
    }
    path.close()
    inner.close()

    dirs.forEachIndexed { row, dir ->
      val colColor = palette[dir] ?: 0xFFFFFFFF.toInt()
      val dirName = dir.name.lowercase()
      val colorName = when (dir) {
        FnfDirection.LEFT -> "purple"
        FnfDirection.DOWN -> "blue"
        FnfDirection.UP -> "green"
        FnfDirection.RIGHT -> "red"
      }
      val rot = FnfNotePalette.rotationForDirection(dir)
      val cy = row * cell + cell / 2f

      fun drawArrowCell(colIdx: Int, mainColor: Int, edgeColor: Int, glow: Boolean, emptyReceptor: Boolean) {
        val cx = colIdx * cell + cell / 2f
        c.save()
        c.translate(cx, cy)
        c.rotate(rot)
        val radius = if (glow) cell * 0.41f else cell * 0.36f
        c.scale(radius, radius)
        if (pixelStyle) {
          fill.color = mainColor
          c.drawRect(-0.72f, -0.72f, 0.72f, 0.72f, fill)
          fill.color = Color.WHITE
          fill.alpha = if (emptyReceptor) 90 else 210
          c.drawRect(-0.35f, -0.35f, 0.35f, 0.35f, fill)
          fill.alpha = 255
        } else {
          fill.color = mainColor
          c.drawPath(path, fill)
          fill.color = Color.WHITE
          fill.alpha = if (glow) 180 else if (emptyReceptor) 75 else 115
          c.drawPath(inner, fill)
          fill.alpha = 255
          stroke.color = edgeColor
          stroke.strokeWidth = 0.14f
          c.drawPath(path, stroke)
        }
        c.restore()
      }

      // Col 0: Idle receptor
      drawArrowCell(0, 0xFF2B2D3C.toInt(), 0xFF9EA5C0.toInt(), glow = false, emptyReceptor = true)
      xml.append("  <SubTexture name=\"arrow${dirName.uppercase()}0000\" x=\"0\" y=\"${row * cell}\" width=\"$cell\" height=\"$cell\" frameX=\"0\" frameY=\"0\" frameWidth=\"$cell\" frameHeight=\"$cell\"/>\n")

      // Col 1: Confirm receptor
      drawArrowCell(1, colColor, Color.WHITE, glow = true, emptyReceptor = false)
      xml.append("  <SubTexture name=\"$dirName confirm0000\" x=\"$cell\" y=\"${row * cell}\" width=\"$cell\" height=\"$cell\" frameX=\"0\" frameY=\"0\" frameWidth=\"$cell\" frameHeight=\"$cell\"/>\n")

      // Col 2: Note arrow
      drawArrowCell(2, colColor, Color.BLACK, glow = false, emptyReceptor = false)
      xml.append("  <SubTexture name=\"${colorName}0000\" x=\"${cell * 2}\" y=\"${row * cell}\" width=\"$cell\" height=\"$cell\" frameX=\"0\" frameY=\"0\" frameWidth=\"$cell\" frameHeight=\"$cell\"/>\n")

      // Col 3: Hold piece
      val holdCx = cell * 3 + cell / 2f
      fill.color = colColor
      fill.alpha = 220
      c.drawRect(holdCx - 16f, row * cell + 6f, holdCx + 16f, row * cell + cell - 6f, fill)
      fill.color = Color.WHITE
      fill.alpha = 110
      c.drawRect(holdCx - 6f, row * cell + 6f, holdCx + 6f, row * cell + cell - 6f, fill)
      fill.alpha = 255
      xml.append("  <SubTexture name=\"$colorName hold piece0000\" x=\"${cell * 3 + 24}\" y=\"${row * cell + 6}\" width=\"48\" height=\"${cell - 12}\" frameX=\"0\" frameY=\"0\" frameWidth=\"48\" frameHeight=\"${cell - 12}\"/>\n")

      // Col 4: Hold end
      val endCx = cell * 4 + cell / 2f
      val rect = RectF(endCx - 16f, row * cell + 8f, endCx + 16f, row * cell + cell - 14f)
      fill.color = colColor
      fill.alpha = 225
      if (pixelStyle) c.drawRect(rect, fill) else c.drawRoundRect(rect, 16f, 16f, fill)
      fill.alpha = 255
      xml.append("  <SubTexture name=\"$colorName hold end0000\" x=\"${cell * 4 + 24}\" y=\"${row * cell + 8}\" width=\"48\" height=\"${cell - 22}\" frameX=\"0\" frameY=\"0\" frameWidth=\"48\" frameHeight=\"${cell - 22}\"/>\n")
    }
    xml.append("</TextureAtlas>")

    val rawNoteskinXml = xml.toString()
    val parsedAtlas = SparrowXmlParser.parse(rawNoteskinXml, pack.noteskinPreset).getOrNull()
    val noteskin = CustomNoteskin(
      sheetName = "${pack.id}_noteskin.png",
      xmlName = "${pack.id}_noteskin.xml",
      rawXml = rawNoteskinXml,
      enginePreset = pack.noteskinPreset,
      bitmap = sheet,
      imageBitmap = sheet.asImageBitmap(),
      atlas = parsedAtlas,
      enabled = true,
    )

    // Splash sheet: 4 rows (dirs) x 4 frames
    val spSize = 128
    val splashSheet = Bitmap.createBitmap(spSize * 4, spSize * 4, Bitmap.Config.ARGB_8888)
    val sc = Canvas(splashSheet)
    val spXml = StringBuilder("<TextureAtlas imagePath=\"splash.png\">\n")
    dirs.forEachIndexed { row, dir ->
      val colColor = palette[dir] ?: 0xFFFFFFFF.toInt()
      val colorName = when (dir) {
        FnfDirection.LEFT -> "purple"
        FnfDirection.DOWN -> "blue"
        FnfDirection.UP -> "green"
        FnfDirection.RIGHT -> "red"
      }
      for (frame in 0..3) {
        val p = frame / 3f
        val cx = frame * spSize + spSize / 2f
        val cy = row * spSize + spSize / 2f
        val alpha = ((1f - p * 0.72f) * 255f).toInt().coerceIn(40, 255)
        stroke.color = colColor
        stroke.alpha = alpha
        stroke.strokeWidth = (8f * (1f - p * 0.5f)).coerceAtLeast(2f)
        val r = 20f + p * 34f
        if (pixelStyle) {
          sc.drawRect(cx - r, cy - r, cx + r, cy + r, stroke)
        } else {
          sc.drawCircle(cx, cy, r, stroke)
        }
        for (k in 0 until 6) {
          val ang = k * (PI * 2.0 / 6.0) + p * 0.6
          val dist = 16f + p * 38f
          val px = cx + cos(ang).toFloat() * dist
          val py = cy + sin(ang).toFloat() * dist
          fill.color = if (k % 2 == 0) colColor else Color.WHITE
          fill.alpha = alpha
          if (pixelStyle) sc.drawRect(px - 6f, py - 6f, px + 6f, py + 6f, fill)
          else sc.drawCircle(px, py, 6f * (1f - p * 0.45f), fill)
        }
        fill.alpha = 255
        stroke.alpha = 255
        val idxStr = frame.toString().padStart(4, '0')
        spXml.append("  <SubTexture name=\"note splash $colorName $idxStr\" x=\"${frame * spSize}\" y=\"${row * spSize}\" width=\"$spSize\" height=\"$spSize\" frameX=\"0\" frameY=\"0\" frameWidth=\"$spSize\" frameHeight=\"$spSize\"/>\n")
      }
    }
    spXml.append("</TextureAtlas>")
    val rawSplashXml = spXml.toString()
    val parsedSplash = SparrowXmlParser.parseSplash(rawSplashXml).getOrNull()
    val splash = CustomSplash(
      sheetName = "${pack.id}_splash.png",
      xmlName = "${pack.id}_splash.xml",
      rawXml = rawSplashXml,
      bitmap = splashSheet,
      imageBitmap = splashSheet.asImageBitmap(),
      byDirection = parsedSplash?.first.orEmpty(),
      totalFrames = parsedSplash?.second ?: 16,
      enabled = true,
    )

    // Individual Rating PNGs + Score Digit PNGs
    val typeface = if (pixelStyle) Typeface.MONOSPACE else Typeface.SANS_SERIF
    fun badgeBitmap(label: String, textColor: Int, outlineColor: Int, w: Int = 220, h: Int = 88): Bitmap {
      val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val bc = Canvas(bmp)
      val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = Typeface.create(typeface, Typeface.BOLD)
        textSize = 46f
        textAlign = Paint.Align.CENTER
        style = Paint.Style.FILL
      }
      val outPaint = Paint(txtPaint).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f
        color = outlineColor
      }
      val yPos = h * 0.68f
      bc.drawText(label, w / 2f, yPos, outPaint)
      txtPaint.color = textColor
      bc.drawText(label, w / 2f, yPos, txtPaint)
      return bmp
    }

    val sickBmp = badgeBitmap("SICK!!", if (pixelStyle) 0xFF38BDF8.toInt() else 0xFF00FFFF.toInt(), Color.BLACK)
    val goodBmp = badgeBitmap("GOOD!", 0xFF4ADE80.toInt(), Color.BLACK)
    val badBmp = badgeBitmap("BAD", 0xFFFACC15.toInt(), Color.BLACK)
    val shitBmp = badgeBitmap("SHIT", 0xFFD946EF.toInt(), Color.BLACK)
    val missBmp = badgeBitmap("MISS", 0xFFFF2B56.toInt(), Color.BLACK)

    val dNames = HashMap<Int, String>()
    val dBmps = HashMap<Int, Bitmap>()
    val dImgs = HashMap<Int, androidx.compose.ui.graphics.ImageBitmap>()
    for (d in 0..9) {
      val bmp = badgeBitmap(
        label = d.toString(),
        textColor = if (pixelStyle) 0xFFFACC15.toInt() else Color.WHITE,
        outlineColor = Color.BLACK,
        w = 64,
        h = 84,
      )
      dNames[d] = "num$d.png"
      dBmps[d] = bmp
      dImgs[d] = bmp.asImageBitmap()
    }

    val ratingPopup = CustomRatingPopup(
      enabled = true,
      sickPngName = "sick.png",
      sickPngBitmap = sickBmp,
      sickPngImageBitmap = sickBmp.asImageBitmap(),
      goodPngName = "good.png",
      goodPngBitmap = goodBmp,
      goodPngImageBitmap = goodBmp.asImageBitmap(),
      badPngName = "bad.png",
      badPngBitmap = badBmp,
      badPngImageBitmap = badBmp.asImageBitmap(),
      shitPngName = "shit.png",
      shitPngBitmap = shitBmp,
      shitPngImageBitmap = shitBmp.asImageBitmap(),
      missPngName = "miss.png",
      missPngBitmap = missBmp,
      missPngImageBitmap = missBmp.asImageBitmap(),
      digitPngNames = dNames,
      digitPngBitmaps = dBmps,
      digitPngImageBitmaps = dImgs,
    )

    return LoadedSkinPackAssets(
      pack = pack,
      noteskin = noteskin,
      splash = splash,
      ratingPopup = ratingPopup,
    )
  }
}
