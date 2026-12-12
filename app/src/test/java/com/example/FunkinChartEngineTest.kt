package com.example

import com.example.data.MultiEngineChartCodec
import com.example.data.PsychJsonCodec
import com.example.data.SampleFnfCharts
import com.example.data.SecretCodeUtil
import com.example.export.EncodedVp8Frame
import com.example.export.GifAlphaExporter
import com.example.export.MovAlphaExporter
import com.example.export.Mp4VideoExporter
import com.example.export.WebmEbmlMuxer
import com.example.export.WebpAlphaExporter
import com.example.modchart.ModchartEngine
import com.example.model.ExportFormat
import com.example.model.FnfChart
import com.example.model.FnfDirection
import com.example.model.FnfEngineFormat
import com.example.model.FnfNote
import com.example.model.FnfSection
import com.example.model.FnfSongEvent
import com.example.model.HealthDrainConfig
import com.example.model.HealthDrainPreset
import com.example.model.ModchartBehavior
import com.example.model.ModchartEasing
import com.example.model.ModchartEvent
import com.example.model.ModchartTarget
import com.example.model.Mp4BackgroundMode
import com.example.model.NoteskinEnginePreset
import com.example.model.RatingComboAnimStyle
import com.example.model.SparrowXmlParser
import com.example.model.WallpaperPreset
import com.example.model.WindowConfig
import com.example.render.ScrollTimeline
import com.example.render.StageEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class FunkinChartEngineTest {

  @Test
  fun `psych json parser handles mustHitSection lane mapping and note types`() {
    val sampleJson = """
      {
        "song": {
          "song": "DadBattle",
          "bpm": 180,
          "speed": 2.8,
          "needsVoices": true,
          "player1": "bf",
          "player2": "dad",
          "notes": [
            {
              "sectionNotes": [
                [0, 0, 0, ""],
                [333.3, 4, 250, "Alt Animation"],
                [500, -1, 0, "Change Character"]
              ],
              "sectionBeats": 4,
              "lengthInSteps": 16,
              "mustHitSection": true,
              "changeBPM": false,
              "bpm": 180
            },
            {
              "sectionNotes": [
                [1333.3, 1, 0, "Hurt Note"]
              ],
              "sectionBeats": 4,
              "mustHitSection": false
            }
          ]
        }
      }
    """.trimIndent()

    val parsed = PsychJsonCodec.parseChart(sampleJson).getOrThrow()
    assertEquals(FnfEngineFormat.PSYCH, parsed.sourceEngine)
    assertEquals("DadBattle", parsed.songName)
    assertEquals(180f, parsed.bpm, 0.01f)
    assertEquals(2, parsed.sections.size)

    // Section 0 mustHit=true -> noteData 0 maps to Player lane 4; noteData 4 maps to Opp lane 0; -1 ignored
    val sec0Notes = parsed.sections[0].notes
    assertEquals(2, sec0Notes.size)
    assertEquals(4, sec0Notes[0].lane)
    assertEquals(0, sec0Notes[1].lane)
    assertEquals("Alt Animation", sec0Notes[1].noteType)

    // Section 1 mustHit=false -> noteData 1 maps to Opp lane 1
    val sec1Notes = parsed.sections[1].notes
    assertEquals(1, sec1Notes.size)
    assertEquals(1, sec1Notes[0].lane)
    assertEquals("Hurt Note", sec1Notes[0].noteType)

    // Round-trip export preserves structure
    val exported = PsychJsonCodec.exportChartJson(parsed)
    val reparsed = PsychJsonCodec.parseChart(exported).getOrThrow()
    assertEquals(parsed.songName, reparsed.songName)
    assertEquals(2, reparsed.sections[0].notes.size)
    assertEquals(4, reparsed.sections[0].notes[0].lane)
  }

  @Test
  fun `v-slice chart and metadata codec parses difficulties and round-trips`() {
    val vsliceMetaJson = """
      {
        "version": "2.2.4",
        "songName": "Bopeebo",
        "playData": {
          "difficulties": ["easy", "normal", "hard"],
          "characters": {
            "player": "bf",
            "girlfriend": "gf",
            "opponent": "dad"
          },
          "stage": "mainStage"
        },
        "timeChanges": [
          { "t": 0, "bpm": 100 }
        ]
      }
    """.trimIndent()

    val vsliceChartJson = """
      {
        "version": "2.0.0",
        "scrollSpeed": {
          "normal": 1.6,
          "hard": 2.2
        },
        "notes": {
          "normal": [
            { "t": 1200, "d": 4, "l": 0 }
          ],
          "hard": [
            { "t": 0, "d": 0, "l": 150, "k": "hey" },
            { "t": 600, "d": 5, "l": 0 }
          ]
        }
      }
    """.trimIndent()

    val meta = MultiEngineChartCodec.parseVSliceMetadata(vsliceMetaJson).getOrThrow()
    assertEquals("Bopeebo", meta.songName)
    assertEquals(100f, meta.bpm, 0.01f)
    assertEquals("mainStage", meta.stage)

    val hardChart = MultiEngineChartCodec.parseChart(vsliceChartJson, preferredDifficulty = "hard", vSliceMetadata = meta).getOrThrow()
    assertEquals(FnfEngineFormat.V_SLICE, hardChart.sourceEngine)
    assertEquals("Bopeebo", hardChart.songName)
    assertEquals(100f, hardChart.bpm, 0.01f)
    assertEquals(2.2f, hardChart.speed, 0.01f)
    assertEquals("hard", hardChart.activeDifficulty)
    assertEquals(listOf("normal", "hard"), hardChart.availableDifficulties)

    val hardNotes = hardChart.allNotesSorted()
    assertEquals(2, hardNotes.size)
    // V-Slice d=0 -> player lane 4; d=5 -> opponent lane 1
    assertEquals(4, hardNotes[0].lane)
    assertEquals(150.0, hardNotes[0].sustainLengthMs, 0.01)
    assertEquals("hey", hardNotes[0].noteType)
    assertEquals(1, hardNotes[1].lane)

    val normalChart = MultiEngineChartCodec.parseChart(vsliceChartJson, preferredDifficulty = "normal", vSliceMetadata = meta).getOrThrow()
    assertEquals(1.6f, normalChart.speed, 0.01f)
    assertEquals(1, normalChart.allNotesSorted().single().lane.let { if (it == 0) 1 else 0 })

    // Export V-Slice chart + metadata and re-parse
    val exportedChart = MultiEngineChartCodec.exportChart(hardChart, FnfEngineFormat.V_SLICE)
    val exportedMeta = MultiEngineChartCodec.exportVSliceMetadataJson(hardChart)
    val reparsedMeta = MultiEngineChartCodec.parseVSliceMetadata(exportedMeta).getOrThrow()
    val reparsedChart = MultiEngineChartCodec.parseChart(exportedChart, vSliceMetadata = reparsedMeta).getOrThrow()
    assertEquals("Bopeebo", reparsedChart.songName)
    assertEquals(2, reparsedChart.allNotesSorted().size)
    assertEquals(4, reparsedChart.allNotesSorted()[0].lane)
  }

  @Test
  fun `codename engine chart parser and exporter map strumLines and noteTypes`() {
    val codenameJson = """
      {
        "codenameChart": true,
        "song": "Blammed",
        "bpm": 165,
        "scrollSpeed": 2.9,
        "stage": "philly",
        "noteTypes": ["Hurt Note", "Alt Animation"],
        "strumLines": [
          {
            "type": 0,
            "position": "opponent",
            "characters": ["pico"],
            "notes": [
              { "time": 363.6, "id": 2, "sLen": 180, "type": 1 }
            ]
          },
          {
            "type": 1,
            "position": "boyfriend",
            "characters": ["bf"],
            "notes": [
              { "time": 727.2, "id": 3, "sLen": 0, "type": 2 }
            ]
          }
        ]
      }
    """.trimIndent()

    val chart = MultiEngineChartCodec.parseChart(codenameJson).getOrThrow()
    assertEquals(FnfEngineFormat.CODENAME, chart.sourceEngine)
    assertEquals("Blammed", chart.songName)
    assertEquals(165f, chart.bpm, 0.01f)
    assertEquals("pico", chart.player2)
    assertEquals("bf", chart.player1)
    assertEquals("philly", chart.stage)

    val notes = chart.allNotesSorted()
    assertEquals(2, notes.size)
    assertEquals(2, notes[0].lane) // Opp UP
    assertEquals("Hurt Note", notes[0].noteType)
    assertEquals(7, notes[1].lane) // BF RIGHT
    assertEquals("Alt Animation", notes[1].noteType)

    val exported = MultiEngineChartCodec.exportChart(chart, FnfEngineFormat.CODENAME)
    val reparsed = MultiEngineChartCodec.parseChart(exported).getOrThrow()
    assertEquals(FnfEngineFormat.CODENAME, reparsed.sourceEngine)
    assertEquals("Hurt Note", reparsed.allNotesSorted()[0].noteType)
    assertEquals(7, reparsed.allNotesSorted()[1].lane)
  }

  @Test
  fun `kade, forever, p-slice, and nightmare formats are detected and round-tripped`() {
    val kadeJson = """
      {
        "song": {
          "song": "Ballistic",
          "bpm": 210,
          "speed": 3.2,
          "chartVersion": "KE1.8",
          "validScore": true,
          "player1": "bf",
          "player2": "whitty",
          "notes": [
            {
              "lengthInSteps": 16,
              "mustHitSection": false,
              "sectionNotes": [[0, 2, 0, 2]]
            }
          ]
        }
      }
    """.trimIndent()
    val kade = MultiEngineChartCodec.parseChart(kadeJson).getOrThrow()
    assertEquals(FnfEngineFormat.KADE, kade.sourceEngine)
    assertEquals("Hurt Note", kade.allNotesSorted().single().noteType)

    val foreverJson = """
      {
        "song": {
          "song": "Milf",
          "bpm": 180,
          "speed": 2.6,
          "assetModifier": "base",
          "player1": "bf-car",
          "player2": "mom-car",
          "notes": [
            {
              "sectionBeats": 4,
              "mustHitSection": true,
              "sectionNotes": [[500, 1, 100]]
            }
          ]
        }
      }
    """.trimIndent()
    val forever = MultiEngineChartCodec.parseChart(foreverJson).getOrThrow()
    assertEquals(FnfEngineFormat.FOREVER, forever.sourceEngine)
    assertEquals(5, forever.allNotesSorted().single().lane)

    val pSliceExport = MultiEngineChartCodec.exportChart(forever, FnfEngineFormat.P_SLICE)
    val pSliceParsed = MultiEngineChartCodec.parseChart(pSliceExport).getOrThrow()
    assertEquals(FnfEngineFormat.P_SLICE, pSliceParsed.sourceEngine)

    val nightmareExport = MultiEngineChartCodec.exportChart(forever, FnfEngineFormat.NIGHTMARE)
    val nightmareParsed = MultiEngineChartCodec.parseChart(nightmareExport).getOrThrow()
    assertEquals(FnfEngineFormat.NIGHTMARE, nightmareParsed.sourceEngine)
  }

  @Test
  fun `modchart engine evaluates tween hold, alpha, angle, and scale`() {
    val events = listOf(
      ModchartEvent(
        name = "Spin Fade",
        target = ModchartTarget.PLAYER,
        startStep = 0f,
        endStep = 10f,
        easing = ModchartEasing.LINEAR,
        behavior = ModchartBehavior.TWEEN_HOLD,
        offsetX = 100f,
        angleDeg = 180f,
        scaleX = 1.5f,
        alpha = 0.5f,
      )
    )

    // Opponent lane 1 should remain untouched
    val opp = ModchartEngine.evaluateLaneTransform(lane = 1, timeMs = 500.0, currentStep = 5.0, events = events)
    assertEquals(0f, opp.offsetX, 0.01f)
    assertEquals(1f, opp.alpha, 0.01f)

    // Player lane 4 at midpoint step 5.0 -> 50% interpolation
    val bfMid = ModchartEngine.evaluateLaneTransform(lane = 4, timeMs = 500.0, currentStep = 5.0, events = events)
    assertEquals(50f, bfMid.offsetX, 0.01f)
    assertEquals(90f, bfMid.angleDeg, 0.01f)
    assertEquals(1.25f, bfMid.scaleX, 0.01f)
    assertEquals(0.75f, bfMid.alpha, 0.01f)

    // Player lane 4 after endStep holds final state
    val bfEnd = ModchartEngine.evaluateLaneTransform(lane = 4, timeMs = 2000.0, currentStep = 20.0, events = events)
    assertEquals(100f, bfEnd.offsetX, 0.01f)
    assertEquals(180f, bfEnd.angleDeg, 0.01f)
    assertEquals(0.5f, bfEnd.alpha, 0.01f)
  }

  @Test
  fun `webm ebml muxer writes valid header, alpha mode, and block additions`() {
    val tmp = File.createTempFile("test_alpha_", ".webm")
    try {
      val out = ByteArrayOutputStream()
      val colorFrames = listOf(
        EncodedVp8Frame(byteArrayOf(0x10, 0x20, 0x30), ptsMs = 0L, isKeyFrame = true),
        EncodedVp8Frame(byteArrayOf(0x11, 0x21, 0x31), ptsMs = 33L, isKeyFrame = false),
      )
      val alphaFrames = listOf(
        EncodedVp8Frame(byteArrayOf(0x55, 0x66), ptsMs = 0L, isKeyFrame = true),
        EncodedVp8Frame(byteArrayOf(0x57, 0x68), ptsMs = 33L, isKeyFrame = false),
      )
      WebmEbmlMuxer.muxVp8AlphaWebm(
        tempFile = tmp,
        outputStream = out,
        width = 1280,
        height = 720,
        durationMs = 66.0,
        colorFrames = colorFrames,
        alphaFrames = alphaFrames,
      )

      val bytes = out.toByteArray()
      // EBML Magic Header: 1A 45 DF A3
      assertEquals(0x1A.toByte(), bytes[0])
      assertEquals(0x45.toByte(), bytes[1])
      assertEquals(0xDF.toByte(), bytes[2])
      assertEquals(0xA3.toByte(), bytes[3])

      val asLatin = String(bytes, Charsets.ISO_8859_1)
      assertTrue(asLatin.contains("webm"))
      assertTrue(asLatin.contains("V_VP8"))
      // Verify AlphaMode element ID (0x53 0xC0) and BlockAdditions ID (0x75 0xA1)
      assertTrue(containsSequence(bytes, byteArrayOf(0x53, 0xC0.toByte())))
      assertTrue(containsSequence(bytes, byteArrayOf(0x75, 0xA1.toByte())))
    } finally {
      tmp.delete()
    }
  }

  @Test
  fun `lua modchart exporter generates psych lua callbacks`() {
    val bundle = SampleFnfCharts.starterBundles().first()
    val lua = PsychJsonCodec.exportPsychLuaModchart(bundle.chart, bundle.modchartEvents)
    assertTrue(lua.contains("function onSongStart()"))
    assertTrue(lua.contains("function onStepHit()"))
    assertTrue(lua.contains("strumLineNotes"))
  }

  @Test
  fun `sparrow xml parser resolves psych, forever, v-slice, and underscore tags`() {
    val xml = """
      <?xml version="1.0" encoding="utf-8"?>
      <TextureAtlas imagePath="NOTE_assets.png">
        <SubTexture name="arrowLEFT0000" x="0" y="0" width="154" height="157"/>
        <SubTexture name="purple0000" x="154" y="0" width="154" height="157" rotated="true" frameX="-2" frameY="-4" frameWidth="160" frameHeight="162"/>
        <SubTexture name="left confirm0000" x="0" y="160" width="220" height="220"/>
        <SubTexture name="left confirm0001" x="220" y="160" width="220" height="220"/>
        <SubTexture name="purple hold piece0000" x="0" y="400" width="50" height="44"/>
        <SubTexture name="pruple end hold0000" x="50" y="400" width="50" height="64"/>
        <SubTexture name="static_down0000" x="100" y="400" width="157" height="154"/>
        <SubTexture name="note_down0000" x="260" y="400" width="157" height="154"/>
      </TextureAtlas>
    """.trimIndent()

    val atlas = SparrowXmlParser.parse(xml).getOrThrow()
    assertEquals("NOTE_assets.png", atlas.imagePathHint)
    assertEquals(8, atlas.subTextures.size)

    val left = atlas.byDirection[FnfDirection.LEFT]!!
    assertEquals(1, left.idleReceptor.size)
    assertEquals(2, left.confirmReceptor.size)
    assertEquals(1, left.noteArrow.size)
    assertTrue(left.noteArrow[0].rotated)
    assertEquals(-2, left.noteArrow[0].frameX)
    assertEquals(160, left.noteArrow[0].frameWidth)
    assertEquals(1, left.holdPiece.size)
    assertEquals(1, left.holdEnd.size)

    // Forever / Codename / V-Slice underscore prefixes
    val down = atlas.byDirection[FnfDirection.DOWN]!!
    assertEquals(1, down.idleReceptor.size)
    assertEquals(1, down.noteArrow.size)

    val foreverXml = """
      <TextureAtlas imagePath="NOTE_assets.png">
        <SubTexture name="static up0000" x="0" y="0" width="150" height="150"/>
        <SubTexture name="note up0000" x="150" y="0" width="150" height="150"/>
      </TextureAtlas>
    """.trimIndent()
    val foreverAtlas = SparrowXmlParser.parse(foreverXml, NoteskinEnginePreset.FOREVER).getOrThrow()
    val up = foreverAtlas.byDirection[FnfDirection.UP]!!
    assertEquals(1, up.idleReceptor.size)
    assertEquals(1, up.noteArrow.size)
  }

  @Test
  fun `stage evaluator locks hold notes, fires splashes, updates health, and evaluates middlescroll`() {
    val tapNote = FnfNote(strumTimeMs = 1000.0, lane = 4, sustainLengthMs = 0.0)
    val holdNote = FnfNote(strumTimeMs = 2000.0, lane = 5, sustainLengthMs = 600.0)
    val hurtNote = FnfNote(strumTimeMs = 3000.0, lane = 6, sustainLengthMs = 0.0, noteType = "Hurt Note")
    val notes = listOf(tapNote, holdNote, hurtNote)

    // Tap note does not trigger 40ms early, triggers cleanly at hit and within confirm window
    assertFalse(StageEvaluator.evaluateLaneHit(lane = 4, allNotes = notes, timeMs = 960.0).isPressed)
    val tapHit = StageEvaluator.evaluateLaneHit(lane = 4, allNotes = notes, timeMs = 1040.0)
    assertTrue(tapHit.isPressed)
    assertFalse(tapHit.isHolding)
    assertFalse(StageEvaluator.evaluateLaneHit(lane = 4, allNotes = notes, timeMs = 1220.0).isPressed)

    // Long hold locks isPressed & isHolding across the entire sustain span
    val holdMid = StageEvaluator.evaluateLaneHit(lane = 5, allNotes = notes, timeMs = 2450.0)
    assertTrue(holdMid.isPressed)
    assertTrue(holdMid.isHolding)
    assertEquals(2000.0, holdMid.hitStartMs, 0.01)
    assertFalse(StageEvaluator.evaluateLaneHit(lane = 5, allNotes = notes, timeMs = 2650.0).isPressed)

    // Splash burst active after tap and rhythmic sparks continue during long hold
    assertTrue(StageEvaluator.evaluateLaneSplash(lane = 4, allNotes = notes, timeMs = 1080.0).active)
    val holdSplash = StageEvaluator.evaluateLaneSplash(lane = 5, allNotes = notes, timeMs = 2500.0)
    assertTrue(holdSplash.active)
    assertTrue(holdSplash.isHolding)

    // Health increases on BF hits + holds, drops and resets combo on Hurt Note
    val (hpBeforeHurt, comboBeforeHurt) = StageEvaluator.evaluateHealthAndCombo(notes, timeMs = 2450.0)
    assertTrue(hpBeforeHurt > 1.0f)
    assertEquals(2, comboBeforeHurt)
    val (hpAfterHurt, comboAfterHurt) = StageEvaluator.evaluateHealthAndCombo(notes, timeMs = 3010.0)
    assertTrue(hpAfterHurt < hpBeforeHurt)
    assertEquals(0, comboAfterHurt)

    // Middlescroll centers player lane 4/7 around width*0.5 and splits opponent lanes 0/3 with alpha 0.42
    val (oppLeftX, oppScale, oppAlpha) = StageEvaluator.laneGeometry(
      lane = 0, width = 1280f, laneSpacing = 80f, middlescroll = true, showOpponent = true, showPlayer = true
    )
    val (oppRightX, _, _) = StageEvaluator.laneGeometry(
      lane = 3, width = 1280f, laneSpacing = 80f, middlescroll = true, showOpponent = true, showPlayer = true
    )
    val (bfLeftX, bfScale, bfAlpha) = StageEvaluator.laneGeometry(
      lane = 4, width = 1280f, laneSpacing = 80f, middlescroll = true, showOpponent = true, showPlayer = true
    )
    assertEquals(0.72f, oppScale, 0.01f)
    assertEquals(0.42f, oppAlpha, 0.01f)
    assertEquals(1.0f, bfScale, 0.01f)
    assertEquals(1.0f, bfAlpha, 0.01f)
    assertTrue(oppLeftX < bfLeftX && oppRightX > bfLeftX)
  }

  @Test
  fun `song events evaluate camera effects and round-trip across psych, v-slice, and codename`() {
    val chart = FnfChart(
      songName = "EventTest",
      bpm = 120f,
      speed = 2.4f,
      sections = listOf(FnfSection(index = 0, bpm = 120f, mustHitSection = true, notes = emptyList())),
      events = listOf(
        FnfSongEvent(timeMs = 1000.0, eventName = "Add Camera Zoom", value1 = "0.05", value2 = "0.04"),
        FnfSongEvent(timeMs = 2000.0, eventName = "Camera Flash", value1 = "0.8", value2 = "0.3"),
      ),
    )

    val zoomFx = StageEvaluator.evaluateSongEvents(chart, timeMs = 1050.0)
    assertTrue(zoomFx.camZoom > 1.0f)
    assertNull(zoomFx.bannerText)

    val flashFx = StageEvaluator.evaluateSongEvents(chart, timeMs = 2040.0)
    assertTrue(flashFx.flashAlpha > 0.5f)

    // Psych Engine events round-trip
    val psychJson = MultiEngineChartCodec.exportChart(chart, FnfEngineFormat.PSYCH)
    val psychParsed = MultiEngineChartCodec.parseChart(psychJson).getOrThrow()
    assertEquals(2, psychParsed.events.size)
    assertEquals("Add Camera Zoom", psychParsed.events[0].eventName)

    // V-Slice events round-trip
    val vsliceJson = MultiEngineChartCodec.exportChart(chart, FnfEngineFormat.V_SLICE)
    val vsliceParsed = MultiEngineChartCodec.parseChart(vsliceJson).getOrThrow()
    assertEquals(2, vsliceParsed.events.size)
    assertEquals("Camera Flash", vsliceParsed.events[1].eventName)

    // Codename Engine events round-trip
    val codenameJson = MultiEngineChartCodec.exportChart(chart, FnfEngineFormat.CODENAME)
    val codenameParsed = MultiEngineChartCodec.parseChart(codenameJson).getOrThrow()
    assertEquals(2, codenameParsed.events.size)
    assertEquals("0.05", codenameParsed.events[0].value1)
  }

  @Test
  fun `splash parser, smooth scroll timeline, change bpm, and keyframe modchart evaluation work cleanly`() {
    val splashXml = """
      <TextureAtlas imagePath="noteSplashes.png">
        <SubTexture name="note splash purple 10000" x="0" y="0" width="200" height="200"/>
        <SubTexture name="note splash blue 10000" x="200" y="0" width="200" height="200"/>
        <SubTexture name="note splash green 10000" x="0" y="200" width="200" height="200"/>
        <SubTexture name="note splash red 10000" x="200" y="200" width="200" height="200"/>
      </TextureAtlas>
    """.trimIndent()
    val (byDir, totalCount) = SparrowXmlParser.parseSplash(splashXml).getOrThrow()
    assertEquals(4, totalCount)
    assertTrue(FnfDirection.entries.all { byDir[it]?.isNotEmpty() == true })

    // Smooth ScrollTimeline across "Change Scroll Speed" & "Change BPM"
    val chart = FnfChart(
      songName = "SmoothTest",
      bpm = 120f,
      speed = 2.0f,
      sections = listOf(
        FnfSection(index = 0, bpm = 120f, mustHitSection = true, notes = listOf(FnfNote(strumTimeMs = 1500.0, lane = 4))),
      ),
      events = listOf(
        FnfSongEvent(timeMs = 1000.0, eventName = "Change Scroll Speed", value1 = "1.5", value2 = "1.0"),
        FnfSongEvent(timeMs = 1000.0, eventName = "Change BPM", value1 = "240", value2 = ""),
        FnfSongEvent(timeMs = 1200.0, eventName = "Set Note Visibility", value1 = "0,3", value2 = "false"),
        FnfSongEvent(timeMs = 1400.0, eventName = "Set Note Opacity", value1 = "bf", value2 = "0.4"),
      ),
    )
    assertEquals(120f, chart.effectiveBpmAt(500.0), 0.01f)
    assertEquals(240f, chart.effectiveBpmAt(1200.0), 0.01f)
    // At t=1000ms under 120 BPM (125ms/step), step = 8.0; 500ms later at 240 BPM (62.5ms/step), step = 8 + 8 = 16
    assertEquals(8.0, chart.timeToStep(1000.0), 0.01)
    assertEquals(16.0, chart.timeToStep(1500.0), 0.01)

    val timeline = ScrollTimeline.fromChart(chart)
    // Verify integral continuity across ramp start (1000ms) and ramp end (2000ms)
    val beforeRamp = timeline.integralAt(999.9)
    val atRampStart = timeline.integralAt(1000.0)
    assertTrue(kotlin.math.abs(atRampStart - beforeRamp) < 1.0)
    val midSpeed = timeline.speedAt(1500.0)
    assertEquals(2.5, midSpeed, 0.05) // midpoint between 2.0 and 3.0 via SineInOut
    assertEquals(3.0, timeline.speedAt(2100.0), 0.01)

    // Visibility + Opacity Song Events + HUD stats
    val fx = StageEvaluator.evaluateSongEvents(chart, timeMs = 1500.0)
    assertFalse(fx.notesVisible[0])
    assertFalse(fx.notesVisible[3])
    assertTrue(fx.notesVisible[1])
    assertEquals(0.4f, fx.noteAlphaMult[4], 0.01f)

    val hudStats = StageEvaluator.evaluateHudStats(chart.allNotesSorted(), timeMs = 1550.0)
    assertTrue(hudStats.score > 0)
    assertEquals(1, hudStats.combo)

    // Per-arrow KEYFRAME_EASE + STEP_INSTANT modchart chain
    val kfEvents = listOf(
      ModchartEvent(
        name = "Move Lane 2",
        targetLanes = setOf(2, 5),
        startStep = 0f,
        endStep = 10f,
        easing = ModchartEasing.LINEAR,
        behavior = ModchartBehavior.KEYFRAME_EASE,
        offsetX = 80f,
        noteAlpha = 0.2f,
      ),
      ModchartEvent(
        name = "Hide Lane 2 Notes",
        targetLanes = setOf(2),
        startStep = 8f,
        endStep = 9f,
        behavior = ModchartBehavior.STEP_INSTANT,
        offsetX = 80f,
        notesVisible = false,
        noteAlpha = 0f,
      ),
    )
    val lane2Mid = ModchartEngine.evaluateLaneTransform(lane = 2, timeMs = 500.0, currentStep = 5.0, events = kfEvents)
    assertEquals(40f, lane2Mid.offsetX, 0.01f)
    assertEquals(0.6f, lane2Mid.noteAlpha, 0.01f)
    assertTrue(lane2Mid.notesVisible)

    val lane2AfterHide = ModchartEngine.evaluateLaneTransform(lane = 2, timeMs = 1200.0, currentStep = 9.0, events = kfEvents)
    assertFalse(lane2AfterHide.notesVisible)
    assertEquals(0f, lane2AfterHide.noteAlpha, 0.01f)

    val lane5After = ModchartEngine.evaluateLaneTransform(lane = 5, timeMs = 1200.0, currentStep = 10.0, events = kfEvents)
    assertTrue(lane5After.notesVisible)
    assertEquals(80f, lane5After.offsetX, 0.01f)
    assertEquals(0.2f, lane5After.noteAlpha, 0.01f)
  }

  @Test
  fun `optional events json import export, custom rating popup xml parser, and new modchart presets work`() {
    val chart = FnfChart(
      songName = "EventsPack",
      bpm = 140f,
      speed = 2.6f,
      sections = listOf(FnfSection(index = 0, bpm = 140f, mustHitSection = true, notes = emptyList())),
      events = listOf(
        FnfSongEvent(timeMs = 500.0, eventName = "Hey!", value1 = "BF", value2 = ""),
        FnfSongEvent(timeMs = 1250.0, eventName = "Change Scroll Speed", value1 = "1.4", value2 = "0.5"),
      ),
    )

    val exportedEventsJson = MultiEngineChartCodec.exportEventsJson(chart)
    val parsedPsychEvents = MultiEngineChartCodec.parseEventsJson(exportedEventsJson).getOrThrow()
    assertEquals(2, parsedPsychEvents.size)
    assertEquals("Hey!", parsedPsychEvents[0].eventName)
    assertEquals("1.4", parsedPsychEvents[1].value1)

    val codenameAndVSliceEventsJson = """
      {
        "events": [
          { "time": 250, "name": "Camera Flash", "params": ["0.9", "0.4"] },
          { "t": 750, "e": "Add Camera Zoom", "v": { "value1": "0.06", "value2": "0.02" } }
        ]
      }
    """.trimIndent()
    val mixedEvents = MultiEngineChartCodec.parseEventsJson(codenameAndVSliceEventsJson).getOrThrow()
    assertEquals(2, mixedEvents.size)
    assertEquals("Camera Flash", mixedEvents[0].eventName)
    assertEquals("0.06", mixedEvents[1].value1)

    val ratingXml = """
      <?xml version="1.0" encoding="utf-8"?>
      <TextureAtlas imagePath="ratings.png">
        <SubTexture name="sick0000" x="0" y="0" width="320" height="140"/>
        <SubTexture name="good0000" x="320" y="0" width="320" height="140"/>
        <SubTexture name="bad0000" x="0" y="140" width="280" height="140"/>
        <SubTexture name="shit0000" x="280" y="140" width="280" height="140"/>
        <SubTexture name="num00000" x="0" y="300" width="80" height="100"/>
        <SubTexture name="num10000" x="80" y="300" width="80" height="100"/>
        <SubTexture name="num50000" x="160" y="300" width="80" height="100"/>
        <SubTexture name="num90000" x="240" y="300" width="80" height="100"/>
      </TextureAtlas>
    """.trimIndent()
    val ratingPopup = SparrowXmlParser.parseRatingPopup(ratingXml).getOrThrow()
    assertEquals(4, ratingPopup.detectedRatingsCount)
    assertEquals(4, ratingPopup.detectedDigitsCount)
    assertEquals("sick0000", ratingPopup.frameForRating("Sick!!", 0.0)?.name)
    assertEquals("good0000", ratingPopup.frameForRating("good", 0.0)?.name)
    assertEquals("num00000", ratingPopup.frameForDigit(0, 0.0)?.name)
    assertEquals("num50000", ratingPopup.frameForDigit(5, 0.0)?.name)
    assertEquals("num90000", ratingPopup.frameForDigit(9, 0.0)?.name)

    val oppSwap = ModchartEngine.createPresetEvent("Opp to BF Side", 4f)
    assertEquals(ModchartBehavior.KEYFRAME_EASE, oppSwap.behavior)
    assertEquals(576f, oppSwap.offsetX, 0.01f)
    val vortex = ModchartEngine.createPresetEvent("Spiral Vortex", 8f)
    assertEquals(360f, vortex.angleDeg, 0.01f)
    val resetAll = ModchartEngine.createPresetEvent("Reset All", 24f)
    assertEquals(0f, resetAll.offsetX, 0.01f)
    assertEquals(1f, resetAll.noteAlpha, 0.01f)
  }

  @Test
  fun `mutual mirror, unlimited positions, scroll layout modcharts, change icon, and icon bop work`() {
    // 1. Unlimited positions & Mutual Mirror inversion
    val mutualEvent = ModchartEvent(
      name = "Unlimited Mutual",
      target = ModchartTarget.OPPONENT,
      startStep = 0f,
      endStep = 4f,
      behavior = ModchartBehavior.STEP_INSTANT,
      mutualMirror = true,
      offsetX = -3200f,
      offsetY = 2400f,
      angleDeg = 1440f,
    )
    assertTrue(mutualEvent.matchesLane(0))
    assertTrue(mutualEvent.matchesLane(6))

    val oppXf = ModchartEngine.evaluateLaneTransform(lane = 0, timeMs = 0.0, currentStep = 1.0, events = listOf(mutualEvent))
    val bfXf = ModchartEngine.evaluateLaneTransform(lane = 4, timeMs = 0.0, currentStep = 1.0, events = listOf(mutualEvent))
    assertEquals(-3200f, oppXf.offsetX, 0.01f)
    assertEquals(3200f, bfXf.offsetX, 0.01f)
    assertEquals(2400f, oppXf.offsetY, 0.01f)
    assertEquals(2400f, bfXf.offsetY, 0.01f)
    assertEquals(1440f, oppXf.angleDeg, 0.01f)
    assertEquals(-1440f, bfXf.angleDeg, 0.01f)

    // 2. Upscroll / Downscroll / Middlescroll modchart state transitions
    val layoutEvents = listOf(
      ModchartEngine.createPresetEvent("To Downscroll", 4f),
      ModchartEngine.createPresetEvent("To Middlescroll", 8f).copy(easing = ModchartEasing.LINEAR),
    )
    val before = ModchartEngine.evaluateLayoutState(currentStep = 2.0, baseDownscroll = false, baseMiddlescroll = false, events = layoutEvents)
    assertFalse(before.downscroll)
    assertEquals(0f, before.downscrollBlend, 0.01f)
    assertFalse(before.middlescroll)

    val mid = ModchartEngine.evaluateLayoutState(currentStep = 14.0, baseDownscroll = false, baseMiddlescroll = false, events = layoutEvents)
    assertTrue(mid.downscroll)
    assertEquals(1f, mid.downscrollBlend, 0.01f)
    assertEquals(0.5f, mid.middlescrollBlend, 0.01f)

    val after = ModchartEngine.evaluateLayoutState(currentStep = 22.0, baseDownscroll = false, baseMiddlescroll = false, events = layoutEvents)
    assertTrue(after.downscroll)
    assertTrue(after.middlescroll)
    assertEquals(1f, after.middlescrollBlend, 0.01f)

    // 3. Change Icon song event & Miss rating tracking
    val iconChart = FnfChart(
      songName = "IconTest",
      bpm = 120f,
      speed = 2.5f,
      sections = listOf(
        FnfSection(
          index = 0,
          bpm = 120f,
          mustHitSection = true,
          notes = listOf(FnfNote(strumTimeMs = 1500.0, lane = 4, noteType = "Hurt Note")),
        )
      ),
      events = listOf(
        FnfSongEvent(timeMs = 500.0, eventName = "Change Icon", value1 = "opp", value2 = "pico"),
        FnfSongEvent(timeMs = 1000.0, eventName = "Change Icon", value1 = "bf", value2 = "alt"),
        FnfSongEvent(timeMs = 2000.0, eventName = "Change Icon", value1 = "opp", value2 = "default"),
      ),
    )
    val fx1 = StageEvaluator.evaluateSongEvents(iconChart, timeMs = 1200.0)
    assertEquals("pico", fx1.oppIconOverride)
    assertEquals("alt", fx1.bfIconOverride)

    val fx2 = StageEvaluator.evaluateSongEvents(iconChart, timeMs = 2200.0)
    assertEquals(null, fx2.oppIconOverride)
    assertEquals("alt", fx2.bfIconOverride)

    val statsMiss = StageEvaluator.evaluateHudStats(iconChart.allNotesSorted(), timeMs = 1600.0)
    assertEquals("Miss", statsMiss.ratingLabel)
    assertEquals(1, statsMiss.misses)

    // 4. Icon Bop calculation & Rating XML miss extraction
    val hudCfg = com.example.model.CustomHudConfig(
      iconBopStrength = 0.4f,
      iconBopBeats = 2,
      iconBopTiltDeg = 20f,
      iconBopStyle = com.example.model.IconBopStyle.PSYCH_TILT,
    )
    val bopAtBeat = StageEvaluator.computeIconBop(timeMs = 0.0, effectiveBpm = 120f, hud = hudCfg)
    assertEquals(1.4f, bopAtBeat.scale, 0.01f)
    assertEquals(-20f, bopAtBeat.oppTiltDeg, 0.01f)
    assertEquals(20f, bopAtBeat.bfTiltDeg, 0.01f)

    val missXml = """
      <TextureAtlas imagePath="ratings.png">
        <SubTexture name="sick0000" x="0" y="0" width="200" height="100"/>
        <SubTexture name="miss0000" x="0" y="100" width="200" height="100"/>
      </TextureAtlas>
    """.trimIndent()
    val parsedMissPopup = SparrowXmlParser.parseRatingPopup(missXml).getOrThrow()
    assertEquals("miss0000", parsedMissPopup.frameForRating("Miss", 0.0)?.name)
  }

  @Test
  fun `mov alpha muxer writes valid quicktime png atoms and export formats include mp4 and mov`() {
    val formats = ExportFormat.entries
    assertTrue(formats.contains(ExportFormat.MP4))
    assertTrue(formats.contains(ExportFormat.MOV_ALPHA))
    assertFalse(ExportFormat.MP4.preservesAlpha)
    assertTrue(ExportFormat.MOV_ALPHA.preservesAlpha)

    // Minimal valid PNG header signature bytes for two test frames
    val frame1 = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
    val frame2 = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 5, 6, 7, 8, 9)

    val out = ByteArrayOutputStream()
    MovAlphaExporter.muxPngFramesToMov(
      frames = listOf(frame1, frame2),
      width = 1280,
      height = 720,
      fps = 30,
      outputStream = out,
    )
    val bytes = out.toByteArray()

    assertTrue(bytes.size > 200)
    // Starts with ftyp 'qt  '
    assertTrue(containsSequence(bytes, "ftypqt  ".toByteArray(Charsets.US_ASCII)))
    assertTrue(containsSequence(bytes, "mdat".toByteArray(Charsets.US_ASCII)))
    assertTrue(containsSequence(bytes, "moov".toByteArray(Charsets.US_ASCII)))
    assertTrue(containsSequence(bytes, "png ".toByteArray(Charsets.US_ASCII)))
    assertTrue(containsSequence(bytes, frame1))
    assertTrue(containsSequence(bytes, frame2))
  }

  @Test
  fun `health drain editor config supports disabled drain, custom floor, and presets`() {
    val notes = listOf(
      FnfNote(strumTimeMs = 500.0, lane = 0),
      FnfNote(strumTimeMs = 1000.0, lane = 4),
      FnfNote(strumTimeMs = 1500.0, lane = 5, noteType = "Hurt Note"),
    )

    val noDrain = StageEvaluator.evaluateHudStats(
      allNotes = notes,
      timeMs = 1600.0,
      healthDrain = HealthDrainConfig.fromPreset(HealthDrainPreset.TRAINING_NO_DRAIN).copy(startingHealth = 1.3f),
    )
    assertEquals(1.3f, noDrain.hp, 0.001f)
    assertEquals(1, noDrain.misses)

    val noOppDrain = StageEvaluator.evaluateHudStats(
      allNotes = listOf(FnfNote(strumTimeMs = 500.0, lane = 0), FnfNote(strumTimeMs = 800.0, lane = 1)),
      timeMs = 1000.0,
      healthDrain = HealthDrainConfig(opponentDrainEnabled = false, startingHealth = 1.0f),
    )
    assertEquals(1.0f, noOppDrain.hp, 0.001f)

    val hardDrain = StageEvaluator.evaluateHudStats(
      allNotes = listOf(FnfNote(strumTimeMs = 400.0, lane = 0), FnfNote(strumTimeMs = 700.0, lane = 1)),
      timeMs = 900.0,
      healthDrain = HealthDrainConfig.fromPreset(HealthDrainPreset.HARD_DRAIN),
    )
    assertTrue(hardDrain.hp < 0.95f)
  }

  @Test
  fun `secret access code util formats validates hashes and masks codes safely`() {
    val generated = SecretCodeUtil.generateAccessCode()
    assertTrue(generated.startsWith("FC-"))
    assertTrue(SecretCodeUtil.isValidCodeFormat(generated))

    val normalized = SecretCodeUtil.normalizeCode("  $generated ")
    assertEquals(generated, normalized)

    val hash1 = SecretCodeUtil.sha256Hex(generated)
    val hash2 = SecretCodeUtil.sha256Hex("fc-${generated.removePrefix("FC-").lowercase()}")
    assertEquals(64, hash1.length)
    assertEquals(hash1, hash2)

    val hint = SecretCodeUtil.maskHint(generated)
    assertTrue(hint.startsWith("FC-****-"))
    assertEquals(generated.takeLast(4), hint.takeLast(4))

    // 3-day random access code cooldown validation
    assertEquals(259_200_000L, SecretCodeUtil.CODE_GEN_COOLDOWN_MS)
    assertEquals(0L, SecretCodeUtil.remainingCooldownMs(lastGeneratedAtMs = 0L, nowMs = 1_000_000L))
    val now = 1_700_000_000_000L
    val oneDayMs = 86_400_000L
    val remainingAfterOneDay = SecretCodeUtil.remainingCooldownMs(now - oneDayMs, now)
    assertEquals(2L * oneDayMs, remainingAfterOneDay)
    assertTrue(SecretCodeUtil.formatCooldown(remainingAfterOneDay).startsWith("2d "))
    assertEquals(0L, SecretCodeUtil.remainingCooldownMs(now - SecretCodeUtil.CODE_GEN_COOLDOWN_MS, now))
    assertEquals("Ready", SecretCodeUtil.formatCooldown(0L))
  }

  @Test
  fun `gif alpha, webp alpha, and mp4 colored background encoders produce valid containers and yuv chroma`() {
    assertTrue(ExportFormat.GIF_ALPHA.preservesAlpha)
    assertTrue(ExportFormat.WEBP_ALPHA.preservesAlpha)
    assertFalse(ExportFormat.MP4.preservesAlpha)

    // 1. GIF89a transparent exporter
    val width = 4
    val height = 4
    val frame1 = IntArray(width * height) { i ->
      if (i % 2 == 0) 0x00000000 else 0xFFFF0000.toInt()
    }
    val frame2 = IntArray(width * height) { i ->
      if (i % 2 == 1) 0x00000000 else 0xFF00FF00.toInt()
    }
    val gifOut = ByteArrayOutputStream()
    GifAlphaExporter.encodeRgbaFramesToGif(listOf(frame1, frame2), width, height, fps = 30, outputStream = gifOut)
    val gifBytes = gifOut.toByteArray()
    assertTrue(gifBytes.size > 800)
    assertEquals("GIF89a", String(gifBytes, 0, 6, Charsets.US_ASCII))
    assertTrue(containsSequence(gifBytes, "NETSCAPE2.0".toByteArray(Charsets.US_ASCII)))
    assertTrue(containsSequence(gifBytes, byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x09)))
    assertEquals(0x3B.toByte(), gifBytes.last())

    // 2. Animated WebP transparent muxer
    val fakeChunk = byteArrayOf(
      'V'.code.toByte(), 'P'.code.toByte(), '8'.code.toByte(), 'L'.code.toByte(),
      0x04, 0x00, 0x00, 0x00,
      0x2F, 0x00, 0x00, 0x00,
    )
    val webpOut = ByteArrayOutputStream()
    WebpAlphaExporter.muxWebpChunksToAnimatedWebp(
      framePayloads = listOf(fakeChunk, fakeChunk),
      width = 16,
      height = 16,
      frameDurationMs = 33,
      outputStream = webpOut,
    )
    val webpBytes = webpOut.toByteArray()
    assertEquals("RIFF", String(webpBytes, 0, 4, Charsets.US_ASCII))
    assertEquals("WEBP", String(webpBytes, 8, 4, Charsets.US_ASCII))
    assertTrue(containsSequence(webpBytes, "VP8X".toByteArray(Charsets.US_ASCII)))
    assertTrue(containsSequence(webpBytes, "ANIM".toByteArray(Charsets.US_ASCII)))
    assertTrue(containsSequence(webpBytes, "ANMF".toByteArray(Charsets.US_ASCII)))

    // 3. MP4 green screen / blue screen / custom color YUV compositing
    val pixels = intArrayOf(
      0x00000000, // transparent pixel -> picks screen color
      0xFFFFFFFF.toInt(), // opaque white pixel -> stays white
      0x00000000,
      0x00000000,
    )
    val yGreen = ByteArray(4)
    val uGreen = ByteArray(1)
    val vGreen = ByteArray(1)
    Mp4VideoExporter.extractColoredBackgroundYuv(
      argbPixels = pixels,
      width = 2,
      height = 2,
      backgroundArgb = Mp4BackgroundMode.GREEN_SCREEN.defaultArgb,
      yOut = yGreen,
      uOut = uGreen,
      vOut = vGreen,
    )
    val greenLuma = yGreen[0].toInt() and 0xFF
    val whiteLuma = yGreen[1].toInt() and 0xFF
    assertTrue(greenLuma in 120..160) // ~145 for pure #00FF00
    assertTrue(whiteLuma > 220) // ~235 for white
    assertTrue((uGreen[0].toInt() and 0xFF) < 100) // low U for pure green
    assertTrue((vGreen[0].toInt() and 0xFF) < 100) // low V for pure green

    val yBlue = ByteArray(4)
    val uBlue = ByteArray(1)
    val vBlue = ByteArray(1)
    Mp4VideoExporter.extractColoredBackgroundYuv(
      argbPixels = pixels,
      width = 2,
      height = 2,
      backgroundArgb = Mp4BackgroundMode.BLUE_SCREEN.defaultArgb,
      yOut = yBlue,
      uOut = uBlue,
      vOut = vBlue,
    )
    assertTrue((uBlue[0].toInt() and 0xFF) > 200) // high U (~240) for pure blue #0000FF
  }

  @Test
  fun `window events, window modchart presets, and 12 rating combo animation styles evaluate accurately`() {
    val chart = FnfChart(
      songName = "WindowTest",
      bpm = 120f,
      speed = 2.5f,
      sections = listOf(FnfSection(index = 0, bpm = 120f, mustHitSection = true, notes = emptyList())),
      events = listOf(
        FnfSongEvent(timeMs = 1000.0, eventName = "Move Window", value1 = "0.25, -0.10", value2 = "1.0, linear"),
        FnfSongEvent(timeMs = 1000.0, eventName = "Resize Window", value1 = "0.50, 0.40", value2 = "1.0, linear"),
      ),
    )
    val windowCfg = WindowConfig(
      enabled = true,
      baseX = 0f,
      baseY = 0f,
      baseWidthScale = 0.8f,
      baseHeightScale = 0.8f,
      wallpaperPreset = WallpaperPreset.MIDNIGHT_NEON,
    )

    val beforeEv = StageEvaluator.evaluateWindowState(
      timeMs = 500.0,
      currentStep = 4.0,
      chart = chart,
      modchartEvents = emptyList(),
      windowConfig = windowCfg,
    )
    assertTrue(beforeEv.enabled)
    assertEquals(0f, beforeEv.offsetX, 0.001f)
    assertEquals(0.8f, beforeEv.widthScale, 0.001f)

    val midEv = StageEvaluator.evaluateWindowState(
      timeMs = 1500.0,
      currentStep = 12.0,
      chart = chart,
      modchartEvents = emptyList(),
      windowConfig = windowCfg,
    )
    assertEquals(0.125f, midEv.offsetX, 0.01f)
    assertEquals(-0.05f, midEv.offsetY, 0.01f)
    assertEquals(0.65f, midEv.widthScale, 0.01f)
    assertEquals(0.60f, midEv.heightScale, 0.01f)

    val winMod = ModchartEngine.createPresetEvent("Window Squeeze Resize", startStep = 0f).copy(
      easing = ModchartEasing.LINEAR,
    )
    val midStep = ((winMod.startStep + winMod.endStep) / 2f).toDouble()
    val modAtMid = ModchartEngine.evaluateWindowTransform(currentStep = midStep, events = listOf(winMod))
    assertTrue(modAtMid.widthScale > 1.15f && modAtMid.heightScale < 0.8f)

    val spinShrink = ModchartEngine.createPresetEvent("Window Spin Shrink", startStep = 0f)
    val modAtEnd = ModchartEngine.evaluateWindowTransform(currentStep = spinShrink.endStep.toDouble(), events = listOf(spinShrink))
    assertEquals(0.55f, modAtEnd.widthScale, 0.02f)
    assertEquals(360f, modAtEnd.angleDeg, 0.1f)

    val orbitMod = ModchartEngine.createPresetEvent("Window Orbit", startStep = 0f)
    assertTrue(orbitMod.affectWindow)

    // Verify all 12 rating/combo animation styles evaluate cleanly with non-zero motion mid-animation
    assertEquals(12, RatingComboAnimStyle.entries.size)
    for (style in RatingComboAnimStyle.entries) {
      val pose0 = StageEvaluator.evaluateRatingComboMotion(style, ageMs = 20.0, unitScale = 1f, digitIndex = 0)
      val poseMid = StageEvaluator.evaluateRatingComboMotion(style, ageMs = 180.0, unitScale = 1f, digitIndex = 1)
      val poseLate = StageEvaluator.evaluateRatingComboMotion(style, ageMs = 520.0, unitScale = 1f, digitIndex = 2)
      assertTrue(pose0.alpha in 0f..1f)
      assertTrue(poseMid.alpha in 0f..1f)
      assertTrue(poseLate.alpha <= 0.25f)
      assertTrue(poseLate.alpha < poseMid.alpha)
    }
  }

  private fun containsSequence(haystack: ByteArray, needle: ByteArray): Boolean {
    outer@ for (i in 0..(haystack.size - needle.size)) {
      for (j in needle.indices) {
        if (haystack[i + j] != needle[j]) continue@outer
      }
      return true
    }
    return false
  }
}
