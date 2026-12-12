package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.graphics.Typeface
import com.example.data.FnfStarterBundle
import com.example.data.MultiEngineChartCodec
import com.example.data.PsychJsonCodec
import com.example.data.SampleFnfCharts
import com.example.data.SkinPackStorage
import com.example.data.VSliceMetadata
import com.example.data.WorkspaceSnapshot
import com.example.export.ExportSettings
import com.example.export.GifAlphaExporter
import com.example.export.MovAlphaExporter
import com.example.export.Mp4VideoExporter
import com.example.export.PngSequenceZipExporter
import com.example.export.WebmAlphaExporter
import com.example.export.WebpAlphaExporter
import androidx.compose.ui.graphics.asImageBitmap
import com.example.modchart.ModchartEngine
import com.example.model.ChartWorkspaceTab
import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomRatingPopup
import com.example.model.CustomSkinPack
import com.example.model.CustomSplash
import com.example.model.ExportFormat
import com.example.model.ExportResolution
import com.example.model.FnfChart
import com.example.model.FnfEngineFormat
import com.example.model.FnfEventPreset
import com.example.model.FnfNote
import com.example.model.FnfSection
import com.example.model.FnfSongEvent
import com.example.model.ModchartEvent
import com.example.model.Mp4BackgroundMode
import com.example.model.NoteTypeOption
import com.example.model.NoteskinEnginePreset
import com.example.model.SparrowXmlParser
import com.example.model.StatsFontPreset
import com.example.model.WindowConfig
import java.io.File
import com.example.ui.components.ExportRangeMode
import com.example.ui.components.ExportUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor

data class EditorUiState(
  val chart: FnfChart,
  val modchartEvents: List<ModchartEvent>,
  val selectedTab: ChartWorkspaceTab = ChartWorkspaceTab.GRID,
  val selectedSectionIndex: Int = 0,
  val selectedNoteId: String? = null,
  val selectedEventId: String? = null,
  val selectedSongEventId: String? = null,
  val activeNoteType: NoteTypeOption = NoteTypeOption.NORMAL,
  val currentTimeMs: Double = 0.0,
  val isPlaying: Boolean = false,
  val downscroll: Boolean = false,
  val middlescroll: Boolean = false,
  val showHealthBar: Boolean = true,
  val showSplashes: Boolean = true,
  val showOpponent: Boolean = true,
  val showPlayer: Boolean = true,
  val showTransparencyGrid: Boolean = true,
  val metronomeEnabled: Boolean = true,
  val audioUri: Uri? = null,
  val audioFileName: String? = null,
  val exportFormat: ExportFormat = ExportFormat.WEBM_ALPHA,
  val exportResolution: ExportResolution = ExportResolution.HD_720,
  val exportFps: Int = 30,
  val exportRangeMode: ExportRangeMode = ExportRangeMode.CURRENT_SECTION,
  val exportTargetEngine: FnfEngineFormat = FnfEngineFormat.PSYCH,
  val mp4BackgroundMode: Mp4BackgroundMode = Mp4BackgroundMode.BLACK,
  val mp4CustomColorArgb: Int = 0xFF14182E.toInt(),
  val windowConfig: WindowConfig = WindowConfig(),
  val exportState: ExportUiState = ExportUiState.Idle,
  val customNoteskin: CustomNoteskin = CustomNoteskin(),
  val customSplash: CustomSplash = CustomSplash(),
  val customHud: CustomHudConfig = CustomHudConfig(),
  val activeSkinPackId: String? = null,
  val hasVSliceMetadata: Boolean = false,
  val statusMessage: String? = null,
)

enum class HealthIconSlot {
  OPP_MAIN,
  OPP_WINNING,
  OPP_LOSING,
  OPP_ALT,
  BF_MAIN,
  BF_WINNING,
  BF_LOSING,
  BF_ALT,
}

enum class RatingPopupSlot(val label: String) {
  SICK("Sick"),
  GOOD("Good"),
  BAD("Bad"),
  SHIT("Shit"),
  MISS("Miss"),
}

class ChartEditorViewModel(application: Application) : AndroidViewModel(application) {

  private val starter = SampleFnfCharts.starterBundles().first()

  private val _uiState = MutableStateFlow(
    EditorUiState(
      chart = starter.chart,
      modchartEvents = starter.modchartEvents,
      selectedEventId = starter.modchartEvents.firstOrNull()?.id,
    )
  )
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  private var playbackJob: Job? = null
  private var exportJob: Job? = null
  private var mediaPlayer: MediaPlayer? = null
  private var lastImportedChartRaw: String? = null
  private var loadedVSliceMetadata: VSliceMetadata? = null
  private val toneGenerator: ToneGenerator? =
    runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 45) }.getOrNull()

  fun selectTab(tab: ChartWorkspaceTab) {
    _uiState.update { it.copy(selectedTab = tab) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun togglePlayPause() {
    if (_uiState.value.isPlaying) {
      pausePlayback()
    } else {
      startPlayback()
    }
  }

  fun stopPlayback() {
    pausePlayback()
    seekToMs(0.0)
  }

  fun seekToMs(targetMs: Double) {
    val chart = _uiState.value.chart
    val clamped = targetMs.coerceIn(0.0, chart.totalDurationMs())
    val secIdx = chart.sectionIndexAtTime(clamped)
    runCatching {
      mediaPlayer?.let { mp ->
        if (mp.duration > 0) {
          mp.seekTo(clamped.toInt().coerceIn(0, mp.duration))
        }
      }
    }
    _uiState.update { it.copy(currentTimeMs = clamped, selectedSectionIndex = secIdx) }
  }

  private fun startPlayback() {
    val current = _uiState.value
    val totalMs = current.chart.totalDurationMs()
    val startFrom = if (current.currentTimeMs >= totalMs - 50.0) 0.0 else current.currentTimeMs
    if (startFrom != current.currentTimeMs) {
      seekToMs(startFrom)
    }

    _uiState.update { it.copy(isPlaying = true) }
    runCatching {
      mediaPlayer?.let { mp ->
        mp.seekTo(startFrom.toInt().coerceIn(0, mp.duration.coerceAtLeast(1)))
        mp.start()
      }
    }

    playbackJob?.cancel()
    playbackJob = viewModelScope.launch {
      var lastTickNanos = SystemClock.elapsedRealtimeNanos()
      var lastBeatPlayed = floor(
        _uiState.value.chart.timeToStep(startFrom) / 4.0
      ).toInt()

      while (isActive && _uiState.value.isPlaying) {
        val state = _uiState.value
        val maxMs = state.chart.totalDurationMs()
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val deltaMs = ((nowNanos - lastTickNanos) / 1_000_000.0).coerceIn(0.0, 100.0)
        lastTickNanos = nowNanos

        val mp = mediaPlayer
        val nextTime = if (mp != null && runCatching { mp.isPlaying }.getOrDefault(false)) {
          mp.currentPosition.toDouble()
        } else {
          state.currentTimeMs + deltaMs
        }

        if (nextTime >= maxMs) {
          pausePlayback()
          seekToMs(0.0)
          break
        }

        val step = state.chart.timeToStep(nextTime)
        val beat = floor(step / 4.0).toInt()
        if (beat > lastBeatPlayed) {
          lastBeatPlayed = beat
          if (state.metronomeEnabled && mediaPlayer == null) {
            runCatching {
              val tone = if (beat % 4 == 0) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP
              toneGenerator?.startTone(tone, 28)
            }
          }
        }

        val activeSec = state.chart.sectionIndexAtTime(nextTime)
        _uiState.update {
          it.copy(
            currentTimeMs = nextTime,
            selectedSectionIndex = activeSec,
          )
        }
        delay(8L)
      }
    }
  }

  private fun pausePlayback() {
    playbackJob?.cancel()
    playbackJob = null
    runCatching {
      mediaPlayer?.let { if (it.isPlaying) it.pause() }
    }
    _uiState.update { it.copy(isPlaying = false) }
  }

  fun toggleDownscroll(enabled: Boolean) {
    _uiState.update { it.copy(downscroll = enabled) }
  }

  fun toggleMiddlescroll(enabled: Boolean) {
    _uiState.update { it.copy(middlescroll = enabled) }
  }

  fun toggleHealthBar(enabled: Boolean) {
    _uiState.update { it.copy(showHealthBar = enabled) }
  }

  fun toggleSplashes(enabled: Boolean) {
    _uiState.update { it.copy(showSplashes = enabled) }
  }

  fun toggleTransparencyGrid() {
    _uiState.update { it.copy(showTransparencyGrid = !it.showTransparencyGrid) }
  }

  fun toggleShowOpponent(enabled: Boolean) {
    _uiState.update { it.copy(showOpponent = enabled) }
  }

  fun toggleShowPlayer(enabled: Boolean) {
    _uiState.update { it.copy(showPlayer = enabled) }
  }

  fun toggleMetronome(enabled: Boolean) {
    _uiState.update { it.copy(metronomeEnabled = enabled) }
  }

  fun selectSection(index: Int) {
    val chart = _uiState.value.chart
    val safe = index.coerceIn(0, (chart.sections.size - 1).coerceAtLeast(0))
    val secStart = chart.sectionStartTimesMs().getOrElse(safe) { 0.0 }
    _uiState.update { it.copy(selectedSectionIndex = safe, selectedNoteId = null) }
    if (!_uiState.value.isPlaying) {
      seekToMs(secStart)
    }
  }

  fun selectNoteType(option: NoteTypeOption) {
    _uiState.update { it.copy(activeNoteType = option) }
  }

  fun toggleCellNote(sectionIndex: Int, stepInSection: Int, lane: Int) {
    val state = _uiState.value
    val chart = state.chart
    if (sectionIndex !in chart.sections.indices) return
    val section = chart.sections[sectionIndex]
    val starts = chart.sectionStartTimesMs()
    val secStart = starts.getOrElse(sectionIndex) { 0.0 }
    val activeBpm = chart.effectiveBpmAt(secStart)
    val stepMs = FnfChart.stepCrochetMs(activeBpm)
    val noteTime = secStart + stepInSection * stepMs

    val existing = section.notes.firstOrNull {
      it.lane == lane && abs(it.strumTimeMs - noteTime) < stepMs * 0.45
    }

    val updatedNotes: List<FnfNote>
    val nextSelectedId: String?
    if (existing != null) {
      if (existing.id == state.selectedNoteId) {
        updatedNotes = section.notes.filterNot { it.id == existing.id }
        nextSelectedId = null
      } else {
        updatedNotes = section.notes
        nextSelectedId = existing.id
      }
    } else {
      val created = FnfNote(
        strumTimeMs = noteTime,
        lane = lane,
        sustainLengthMs = 0.0,
        noteType = state.activeNoteType.psychValue,
      )
      updatedNotes = (section.notes + created).sortedBy { it.strumTimeMs }
      nextSelectedId = created.id
    }

    val updatedSections = chart.sections.toMutableList().apply {
      this[sectionIndex] = section.copy(notes = updatedNotes)
    }
    _uiState.update {
      it.copy(
        chart = chart.copy(sections = updatedSections),
        selectedNoteId = nextSelectedId,
      )
    }
  }

  fun adjustSelectedSustain(deltaSteps: Int) {
    val state = _uiState.value
    val noteId = state.selectedNoteId ?: return
    val secIdx = state.selectedSectionIndex
    val chart = state.chart
    val section = chart.sections.getOrNull(secIdx) ?: return
    val secStart = chart.sectionStartTimesMs().getOrElse(secIdx) { 0.0 }
    val stepMs = FnfChart.stepCrochetMs(chart.effectiveBpmAt(secStart))

    val updatedNotes = section.notes.map { note ->
      if (note.id == noteId) {
        val nextSus = (note.sustainLengthMs + deltaSteps * stepMs).coerceIn(0.0, stepMs * 32.0)
        note.copy(sustainLengthMs = nextSus)
      } else {
        note
      }
    }
    val updatedSections = chart.sections.toMutableList().apply {
      this[secIdx] = section.copy(notes = updatedNotes)
    }
    _uiState.update { it.copy(chart = chart.copy(sections = updatedSections)) }
  }

  fun deleteSelectedNote() {
    val state = _uiState.value
    val noteId = state.selectedNoteId ?: return
    val secIdx = state.selectedSectionIndex
    val chart = state.chart
    val section = chart.sections.getOrNull(secIdx) ?: return
    val updatedSections = chart.sections.toMutableList().apply {
      this[secIdx] = section.copy(notes = section.notes.filterNot { it.id == noteId })
    }
    _uiState.update { it.copy(chart = chart.copy(sections = updatedSections), selectedNoteId = null) }
  }

  fun addSection() {
    val chart = _uiState.value.chart
    val last = chart.sections.lastOrNull()
    val nextIndex = chart.sections.size
    val newSec = FnfSection(
      index = nextIndex,
      sectionBeats = last?.sectionBeats ?: 4f,
      lengthInSteps = last?.lengthInSteps ?: 16,
      mustHitSection = !(last?.mustHitSection ?: false),
      changeBpm = false,
      bpm = last?.bpm ?: chart.bpm,
    )
    _uiState.update {
      it.copy(
        chart = chart.copy(sections = chart.sections + newSec),
        selectedSectionIndex = nextIndex,
        selectedNoteId = null,
      )
    }
  }

  fun deleteCurrentSection() {
    val state = _uiState.value
    val chart = state.chart
    if (chart.sections.size <= 1) return
    val idx = state.selectedSectionIndex.coerceIn(0, chart.sections.lastIndex)
    val remaining = chart.sections.filterIndexed { i, _ -> i != idx }
      .mapIndexed { newIdx, sec -> sec.copy(index = newIdx) }
    _uiState.update {
      it.copy(
        chart = chart.copy(sections = remaining),
        selectedSectionIndex = idx.coerceAtMost(remaining.lastIndex),
        selectedNoteId = null,
      )
    }
  }

  fun toggleMustHitSection() {
    updateCurrentSection { it.copy(mustHitSection = !it.mustHitSection) }
  }

  fun toggleAltAnimSection() {
    updateCurrentSection { it.copy(altAnim = !it.altAnim) }
  }

  fun updateSectionBpm(changeBpm: Boolean, bpm: Float) {
    updateCurrentSection { it.copy(changeBpm = changeBpm, bpm = bpm.coerceIn(40f, 280f)) }
  }

  fun copyPreviousSection() {
    val state = _uiState.value
    val idx = state.selectedSectionIndex
    if (idx <= 0 || idx >= state.chart.sections.size) return
    val starts = state.chart.sectionStartTimesMs()
    val prevStart = starts[idx - 1]
    val curStart = starts[idx]
    val prevNotes = state.chart.sections[idx - 1].notes
    val cloned = prevNotes.map { note ->
      note.copy(
        id = java.util.UUID.randomUUID().toString(),
        strumTimeMs = curStart + (note.strumTimeMs - prevStart),
      )
    }
    updateCurrentSection { it.copy(notes = cloned) }
  }

  fun swapSectionSides() {
    updateCurrentSection { sec ->
      sec.copy(
        notes = sec.notes.map { note ->
          val swappedLane = if (note.lane < 4) note.lane + 4 else note.lane - 4
          note.copy(lane = swappedLane)
        }
      )
    }
  }

  fun clearSectionNotes() {
    updateCurrentSection { it.copy(notes = emptyList()) }
    _uiState.update { it.copy(selectedNoteId = null) }
  }

  private fun updateCurrentSection(transform: (FnfSection) -> FnfSection) {
    val state = _uiState.value
    val idx = state.selectedSectionIndex
    val chart = state.chart
    if (idx !in chart.sections.indices) return
    val list = chart.sections.toMutableList()
    list[idx] = transform(list[idx])
    _uiState.update { it.copy(chart = chart.copy(sections = list)) }
  }

  fun updateSongName(name: String) {
    _uiState.update { it.copy(chart = it.chart.copy(songName = name)) }
  }

  fun updateBaseBpm(newBpm: Float) {
    _uiState.update { it.copy(chart = it.chart.copy(bpm = newBpm.coerceIn(40f, 280f))) }
  }

  fun updateScrollSpeed(newSpeed: Float) {
    _uiState.update { it.copy(chart = it.chart.copy(speed = newSpeed.coerceIn(0.5f, 5.0f))) }
  }

  fun loadStarterBundle(bundle: FnfStarterBundle) {
    pausePlayback()
    _uiState.update {
      it.copy(
        chart = bundle.chart,
        modchartEvents = bundle.modchartEvents,
        selectedSectionIndex = 0,
        selectedNoteId = null,
        selectedEventId = bundle.modchartEvents.firstOrNull()?.id,
        currentTimeMs = 0.0,
        statusMessage = "Loaded ${bundle.label}",
      )
    }
  }

  // Modchart Event Management
  fun selectModchartEvent(id: String) {
    _uiState.update { it.copy(selectedEventId = id) }
  }

  fun addBlankModchartEvent() {
    val step = floor(_uiState.value.chart.timeToStep(_uiState.value.currentTimeMs)).toFloat().coerceAtLeast(0f)
    val ev = ModchartEvent(
      name = "Strum Mod ${_uiState.value.modchartEvents.size + 1}",
      startStep = step,
      endStep = step + 16f,
    )
    _uiState.update {
      it.copy(
        modchartEvents = it.modchartEvents + ev,
        selectedEventId = ev.id,
      )
    }
  }

  fun addModchartPreset(presetName: String) {
    val step = floor(_uiState.value.chart.timeToStep(_uiState.value.currentTimeMs)).toFloat().coerceAtLeast(0f)
    val ev = ModchartEngine.createPresetEvent(presetName, step)
    _uiState.update {
      it.copy(
        modchartEvents = it.modchartEvents + ev,
        selectedEventId = ev.id,
        statusMessage = "Added $presetName at Step ${step.toInt()}",
      )
    }
  }

  fun updateModchartEvent(updated: ModchartEvent) {
    _uiState.update { state ->
      state.copy(
        modchartEvents = state.modchartEvents.map { if (it.id == updated.id) updated else it }
      )
    }
  }

  fun deleteModchartEvent(id: String) {
    _uiState.update { state ->
      val next = state.modchartEvents.filterNot { it.id == id }
      state.copy(
        modchartEvents = next,
        selectedEventId = if (state.selectedEventId == id) next.firstOrNull()?.id else state.selectedEventId,
      )
    }
  }

  // FNF Song Events (Psych / V-Slice / Codename Events)
  fun selectSongEvent(id: String) {
    val ev = _uiState.value.chart.events.firstOrNull { it.id == id }
    _uiState.update { it.copy(selectedSongEventId = id) }
    if (ev != null && !_uiState.value.isPlaying) {
      seekToMs(ev.timeMs)
    }
  }

  fun addSongEventPreset(preset: FnfEventPreset) {
    val curTime = _uiState.value.currentTimeMs
    val created = FnfSongEvent(
      timeMs = curTime,
      eventName = preset.eventName,
      value1 = preset.defaultVal1,
      value2 = preset.defaultVal2,
    )
    _uiState.update { state ->
      val nextEvents = (state.chart.events + created).sortedBy { it.timeMs }
      state.copy(
        chart = state.chart.copy(events = nextEvents),
        selectedSongEventId = created.id,
        statusMessage = "Added event '${preset.eventName}'",
      )
    }
  }

  fun addBlankSongEvent() {
    val curTime = _uiState.value.currentTimeMs
    val created = FnfSongEvent(
      timeMs = curTime,
      eventName = "Add Camera Zoom",
      value1 = "0.03",
      value2 = "0.04",
    )
    _uiState.update { state ->
      val nextEvents = (state.chart.events + created).sortedBy { it.timeMs }
      state.copy(
        chart = state.chart.copy(events = nextEvents),
        selectedSongEventId = created.id,
      )
    }
  }

  fun updateSongEvent(updated: FnfSongEvent) {
    _uiState.update { state ->
      val nextEvents = state.chart.events.map { if (it.id == updated.id) updated else it }.sortedBy { it.timeMs }
      state.copy(chart = state.chart.copy(events = nextEvents))
    }
  }

  fun deleteSongEvent(id: String) {
    _uiState.update { state ->
      val nextEvents = state.chart.events.filterNot { it.id == id }
      state.copy(
        chart = state.chart.copy(events = nextEvents),
        selectedSongEventId = if (state.selectedSongEventId == id) nextEvents.firstOrNull()?.id else state.selectedSongEventId,
      )
    }
  }

  // Optional standalone events.json import & export
  fun importEventsJson(uri: Uri, replaceExisting: Boolean = false) {
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        val raw = getApplication<Application>().contentResolver.openInputStream(uri)
          ?.bufferedReader()
          ?.use { it.readText() }
          ?: throw IllegalStateException("Could not read events.json file.")
        MultiEngineChartCodec.parseEventsJson(raw)
      }
      result.fold(
        onSuccess = { importedEvents ->
          _uiState.update { state ->
            val combined = if (replaceExisting) {
              importedEvents
            } else {
              (state.chart.events + importedEvents).sortedBy { it.timeMs }
            }
            state.copy(
              chart = state.chart.copy(events = combined),
              selectedSongEventId = importedEvents.firstOrNull()?.id ?: state.selectedSongEventId,
              statusMessage = "Imported ${importedEvents.size} events from events.json",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Invalid events.json: ${err.localizedMessage ?: "Parse error"}")
          }
        },
      )
    }
  }

  // Import Any FNF Engine Chart .json (Psych, V-Slice, P-Slice, Codename, Kade, Forever, Nightmare)
  fun importPsychJson(uri: Uri) {
    pausePlayback()
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        val raw = getApplication<Application>().contentResolver.openInputStream(uri)
          ?.bufferedReader()
          ?.use { it.readText() }
          ?: throw IllegalStateException("Could not open selected JSON file.")
        lastImportedChartRaw = raw
        MultiEngineChartCodec.parseChart(
          rawJson = raw,
          vSliceMetadata = loadedVSliceMetadata,
        )
      }
      result.fold(
        onSuccess = { parsedChart ->
          val totalNotes = parsedChart.sections.sumOf { it.notes.size }
          _uiState.update {
            it.copy(
              chart = parsedChart,
              selectedSectionIndex = 0,
              selectedNoteId = null,
              currentTimeMs = 0.0,
              selectedTab = ChartWorkspaceTab.GRID,
              exportTargetEngine = parsedChart.sourceEngine,
              statusMessage = "Imported [${parsedChart.sourceEngine.shortLabel}] ${parsedChart.songName} ($totalNotes notes)",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Invalid chart JSON: ${err.localizedMessage ?: "Parse error"}")
          }
        },
      )
    }
  }

  fun importVSliceMetadata(uri: Uri) {
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        val raw = getApplication<Application>().contentResolver.openInputStream(uri)
          ?.bufferedReader()
          ?.use { it.readText() }
          ?: throw IllegalStateException("Could not read metadata JSON.")
        MultiEngineChartCodec.parseVSliceMetadata(raw)
      }
      result.fold(
        onSuccess = { meta ->
          loadedVSliceMetadata = meta
          val rawChart = lastImportedChartRaw
          if (rawChart != null) {
            MultiEngineChartCodec.parseChart(
              rawJson = rawChart,
              preferredDifficulty = _uiState.value.chart.activeDifficulty,
              vSliceMetadata = meta,
            ).onSuccess { updatedChart ->
              _uiState.update {
                it.copy(
                  chart = updatedChart,
                  hasVSliceMetadata = true,
                  statusMessage = "Applied V-Slice metadata (${meta.songName}, ${meta.bpm.toInt()} BPM)",
                )
              }
            }
          } else {
            _uiState.update { state ->
              state.copy(
                chart = state.chart.copy(
                  songName = meta.songName,
                  bpm = meta.bpm,
                  player1 = meta.player1,
                  player2 = meta.player2,
                  gfVersion = meta.gfVersion,
                  stage = meta.stage,
                ),
                hasVSliceMetadata = true,
                statusMessage = "Loaded V-Slice metadata (${meta.songName}, ${meta.bpm.toInt()} BPM)",
              )
            }
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Invalid V-Slice metadata JSON: ${err.localizedMessage ?: "Parse error"}")
          }
        },
      )
    }
  }

  fun switchVSliceDifficulty(diff: String) {
    val rawChart = lastImportedChartRaw ?: return
    MultiEngineChartCodec.parseChart(
      rawJson = rawChart,
      preferredDifficulty = diff,
      vSliceMetadata = loadedVSliceMetadata,
    ).onSuccess { updated ->
      pausePlayback()
      _uiState.update {
        it.copy(
          chart = updated,
          selectedSectionIndex = 0,
          selectedNoteId = null,
          currentTimeMs = 0.0,
          statusMessage = "Switched difficulty to $diff",
        )
      }
    }
  }

  // Import External Audio (Inst.ogg / Voices.ogg / MP3 / WAV)
  fun loadAudioUri(uri: Uri) {
    pausePlayback()
    val app = getApplication<Application>()
    val displayName = resolveDisplayName(uri) ?: "Custom Audio Track"
    runCatching {
      mediaPlayer?.release()
      val mp = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()
        )
        setDataSource(app, uri)
        prepare()
      }
      mediaPlayer = mp
      _uiState.update {
        it.copy(
          audioUri = uri,
          audioFileName = displayName,
          currentTimeMs = 0.0,
          statusMessage = "Loaded audio: $displayName",
        )
      }
    }.onFailure { err ->
      mediaPlayer = null
      _uiState.update {
        it.copy(statusMessage = "Could not load audio: ${err.localizedMessage ?: "Unsupported format"}")
      }
    }
  }

  fun clearAudio() {
    pausePlayback()
    runCatching { mediaPlayer?.release() }
    mediaPlayer = null
    _uiState.update { it.copy(audioUri = null, audioFileName = null, statusMessage = "Audio cleared") }
  }

  // Custom Noteskin (Spritesheet PNG + Sparrow XML)
  fun loadNoteskinSpritesheet(uri: Uri) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "NOTE_assets.png"
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
          }
          val decoded = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
          } ?: throw IllegalStateException("Could not decode image file.")
          if (decoded.config != Bitmap.Config.ARGB_8888) {
            decoded.copy(Bitmap.Config.ARGB_8888, false)
          } else {
            decoded
          }
        }
      }
      result.fold(
        onSuccess = { bitmap ->
          _uiState.update { state ->
            val updated = CustomNoteskin.createWithBitmap(name, bitmap, state.customNoteskin)
            val msg = if (updated.atlas == null) {
              "Loaded $name (${bitmap.width}x${bitmap.height}). Now load matching Sparrow .xml."
            } else {
              "Custom noteskin active: $name"
            }
            state.copy(customNoteskin = updated, statusMessage = msg)
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to load spritesheet: ${err.localizedMessage ?: "Invalid PNG"}")
          }
        },
      )
    }
  }

  fun loadNoteskinXml(uri: Uri) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "NOTE_assets.xml"
      val preset = _uiState.value.customNoteskin.enginePreset
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val rawXml = getApplication<Application>().contentResolver.openInputStream(uri)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: throw IllegalStateException("Could not read Sparrow XML file.")
          rawXml to SparrowXmlParser.parse(rawXml, preset).getOrThrow()
        }
      }
      result.fold(
        onSuccess = { (rawXml, atlas) ->
          _uiState.update { state ->
            val updated = state.customNoteskin.copy(
              xmlName = name,
              rawXml = rawXml,
              atlas = atlas,
              enabled = true,
            )
            val msg = if (updated.bitmap == null) {
              "Parsed ${atlas.subTextures.size} frames from $name. Now load matching .png."
            } else {
              "Custom noteskin active (${atlas.subTextures.size} frames)"
            }
            state.copy(customNoteskin = updated, statusMessage = msg)
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Invalid Sparrow XML: ${err.localizedMessage ?: "Parse error"}")
          }
        },
      )
    }
  }

  fun selectNoteskinEnginePreset(preset: NoteskinEnginePreset) {
    val current = _uiState.value.customNoteskin
    val raw = current.rawXml
    val reparsed = if (raw != null) SparrowXmlParser.parse(raw, preset).getOrNull() else current.atlas
    _uiState.update {
      it.copy(
        customNoteskin = current.copy(enginePreset = preset, atlas = reparsed),
        statusMessage = "Noteskin XML matcher: ${preset.label}",
      )
    }
  }

  fun toggleCustomNoteskinEnabled(enabled: Boolean) {
    _uiState.update { it.copy(customNoteskin = it.customNoteskin.copy(enabled = enabled)) }
  }

  fun clearCustomNoteskin() {
    _uiState.update {
      it.copy(
        customNoteskin = CustomNoteskin(),
        statusMessage = "Reset to default 2021 FNF vector arrows",
      )
    }
  }

  // Custom Note Splash (noteSplashes.png + Sparrow XML)
  fun loadSplashSpritesheet(uri: Uri) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "noteSplashes.png"
      val result = decodeArgbBitmap(uri)
      result.fold(
        onSuccess = { bitmap ->
          _uiState.update { state ->
            val updated = state.customSplash.copy(
              sheetName = name,
              bitmap = bitmap,
              imageBitmap = bitmap.asImageBitmap(),
              enabled = true,
            )
            val msg = if (updated.byDirection.isEmpty()) {
              "Loaded splash $name (${bitmap.width}x${bitmap.height}). Now load splash .xml."
            } else {
              "Custom note splashes active: $name"
            }
            state.copy(customSplash = updated, statusMessage = msg)
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to load splash PNG: ${err.localizedMessage ?: "Invalid PNG"}")
          }
        },
      )
    }
  }

  fun loadSplashXml(uri: Uri) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "noteSplashes.xml"
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val rawXml = getApplication<Application>().contentResolver.openInputStream(uri)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: throw IllegalStateException("Could not read splash Sparrow XML.")
          val (byDir, totalCount) = SparrowXmlParser.parseSplash(rawXml).getOrThrow()
          Triple(rawXml, byDir, totalCount)
        }
      }
      result.fold(
        onSuccess = { (rawXml, byDir, totalCount) ->
          _uiState.update { state ->
            val updated = state.customSplash.copy(
              xmlName = name,
              rawXml = rawXml,
              byDirection = byDir,
              totalFrames = totalCount,
              enabled = true,
            )
            val msg = if (updated.bitmap == null) {
              "Parsed $totalCount splash frames from $name. Now load splash .png."
            } else {
              "Custom splashes active ($totalCount frames, ${updated.detectedDirectionCount}/4 dirs)"
            }
            state.copy(customSplash = updated, statusMessage = msg)
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Invalid splash XML: ${err.localizedMessage ?: "Parse error"}")
          }
        },
      )
    }
  }

  fun toggleCustomSplashEnabled(enabled: Boolean) {
    _uiState.update { it.copy(customSplash = it.customSplash.copy(enabled = enabled)) }
  }

  fun clearCustomSplash() {
    _uiState.update {
      it.copy(
        customSplash = CustomSplash(),
        statusMessage = "Reset to built-in 2021 FNF bursts",
      )
    }
  }

  // Custom Health Icons (Neutral / Winning / Losing) & HUD Customization
  fun loadHealthIcon(uri: Uri, isPlayer: Boolean) {
    loadHealthIconSlot(uri, if (isPlayer) HealthIconSlot.BF_MAIN else HealthIconSlot.OPP_MAIN)
  }

  fun clearHealthIcon(isPlayer: Boolean) {
    clearHealthIconSlot(if (isPlayer) HealthIconSlot.BF_MAIN else HealthIconSlot.OPP_MAIN)
  }

  fun loadHealthIconSlot(uri: Uri, slot: HealthIconSlot) {
    viewModelScope.launch {
      val fallback = when (slot) {
        HealthIconSlot.OPP_MAIN -> "icon-dad.png"
        HealthIconSlot.OPP_WINNING -> "icon-dad-win.png"
        HealthIconSlot.OPP_LOSING -> "icon-dad-lose.png"
        HealthIconSlot.OPP_ALT -> "icon-dad-alt.png"
        HealthIconSlot.BF_MAIN -> "icon-bf.png"
        HealthIconSlot.BF_WINNING -> "icon-bf-win.png"
        HealthIconSlot.BF_LOSING -> "icon-bf-lose.png"
        HealthIconSlot.BF_ALT -> "icon-bf-alt.png"
      }
      val name = resolveDisplayName(uri) ?: fallback
      val result = decodeArgbBitmap(uri)
      result.fold(
        onSuccess = { bitmap ->
          val imgBmp = bitmap.asImageBitmap()
          _uiState.update { state ->
            val h = state.customHud
            val nextHud = when (slot) {
              HealthIconSlot.OPP_MAIN -> h.copy(oppIconName = name, oppIconBitmap = bitmap, oppIconImageBitmap = imgBmp)
              HealthIconSlot.OPP_WINNING -> h.copy(oppWinningIconName = name, oppWinningIconBitmap = bitmap, oppWinningIconImageBitmap = imgBmp)
              HealthIconSlot.OPP_LOSING -> h.copy(oppLosingIconName = name, oppLosingIconBitmap = bitmap, oppLosingIconImageBitmap = imgBmp)
              HealthIconSlot.OPP_ALT -> h.copy(oppAltIconName = name, oppAltIconBitmap = bitmap, oppAltIconImageBitmap = imgBmp)
              HealthIconSlot.BF_MAIN -> h.copy(bfIconName = name, bfIconBitmap = bitmap, bfIconImageBitmap = imgBmp)
              HealthIconSlot.BF_WINNING -> h.copy(bfWinningIconName = name, bfWinningIconBitmap = bitmap, bfWinningIconImageBitmap = imgBmp)
              HealthIconSlot.BF_LOSING -> h.copy(bfLosingIconName = name, bfLosingIconBitmap = bitmap, bfLosingIconImageBitmap = imgBmp)
              HealthIconSlot.BF_ALT -> h.copy(bfAltIconName = name, bfAltIconBitmap = bitmap, bfAltIconImageBitmap = imgBmp)
            }
            state.copy(
              customHud = nextHud,
              statusMessage = "Loaded icon: $name (${bitmap.width}x${bitmap.height})",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to load icon PNG: ${err.localizedMessage ?: "Invalid PNG"}")
          }
        },
      )
    }
  }

  fun clearHealthIconSlot(slot: HealthIconSlot) {
    _uiState.update { state ->
      val h = state.customHud
      val nextHud = when (slot) {
        HealthIconSlot.OPP_MAIN -> h.copy(oppIconName = null, oppIconBitmap = null, oppIconImageBitmap = null)
        HealthIconSlot.OPP_WINNING -> h.copy(oppWinningIconName = null, oppWinningIconBitmap = null, oppWinningIconImageBitmap = null)
        HealthIconSlot.OPP_LOSING -> h.copy(oppLosingIconName = null, oppLosingIconBitmap = null, oppLosingIconImageBitmap = null)
        HealthIconSlot.OPP_ALT -> h.copy(oppAltIconName = null, oppAltIconBitmap = null, oppAltIconImageBitmap = null)
        HealthIconSlot.BF_MAIN -> h.copy(bfIconName = null, bfIconBitmap = null, bfIconImageBitmap = null)
        HealthIconSlot.BF_WINNING -> h.copy(bfWinningIconName = null, bfWinningIconBitmap = null, bfWinningIconImageBitmap = null)
        HealthIconSlot.BF_LOSING -> h.copy(bfLosingIconName = null, bfLosingIconBitmap = null, bfLosingIconImageBitmap = null)
        HealthIconSlot.BF_ALT -> h.copy(bfAltIconName = null, bfAltIconBitmap = null, bfAltIconImageBitmap = null)
      }
      state.copy(customHud = nextHud, statusMessage = "Cleared icon slot")
    }
  }

  // Individual PNGs per Rating Popup (Sick, Good, Bad, Shit, Miss) & Score/Combo Digits (0..9)
  fun loadRatingPopupSlot(uri: Uri, slot: RatingPopupSlot) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "${slot.name.lowercase()}.png"
      val result = decodeArgbBitmap(uri)
      result.fold(
        onSuccess = { bitmap ->
          val imgBmp = bitmap.asImageBitmap()
          _uiState.update { state ->
            val cur = state.customHud.customRatingPopup
            val updated = when (slot) {
              RatingPopupSlot.SICK -> cur.copy(sickPngName = name, sickPngBitmap = bitmap, sickPngImageBitmap = imgBmp, enabled = true)
              RatingPopupSlot.GOOD -> cur.copy(goodPngName = name, goodPngBitmap = bitmap, goodPngImageBitmap = imgBmp, enabled = true)
              RatingPopupSlot.BAD -> cur.copy(badPngName = name, badPngBitmap = bitmap, badPngImageBitmap = imgBmp, enabled = true)
              RatingPopupSlot.SHIT -> cur.copy(shitPngName = name, shitPngBitmap = bitmap, shitPngImageBitmap = imgBmp, enabled = true)
              RatingPopupSlot.MISS -> cur.copy(missPngName = name, missPngBitmap = bitmap, missPngImageBitmap = imgBmp, enabled = true)
            }
            state.copy(
              customHud = state.customHud.copy(customRatingPopup = updated, showRatingPopup = true),
              statusMessage = "Loaded ${slot.label} popup PNG: $name",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to load ${slot.label} PNG: ${err.localizedMessage ?: "Invalid PNG"}")
          }
        },
      )
    }
  }

  fun clearRatingPopupSlot(slot: RatingPopupSlot) {
    _uiState.update { state ->
      val cur = state.customHud.customRatingPopup
      val updated = when (slot) {
        RatingPopupSlot.SICK -> cur.copy(sickPngName = null, sickPngBitmap = null, sickPngImageBitmap = null)
        RatingPopupSlot.GOOD -> cur.copy(goodPngName = null, goodPngBitmap = null, goodPngImageBitmap = null)
        RatingPopupSlot.BAD -> cur.copy(badPngName = null, badPngBitmap = null, badPngImageBitmap = null)
        RatingPopupSlot.SHIT -> cur.copy(shitPngName = null, shitPngBitmap = null, shitPngImageBitmap = null)
        RatingPopupSlot.MISS -> cur.copy(missPngName = null, missPngBitmap = null, missPngImageBitmap = null)
      }
      state.copy(
        customHud = state.customHud.copy(customRatingPopup = updated),
        statusMessage = "Cleared ${slot.label} popup PNG",
      )
    }
  }

  fun loadScoreDigitPng(uri: Uri, digit: Int) {
    if (digit !in 0..9) return
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "num$digit.png"
      val result = decodeArgbBitmap(uri)
      result.fold(
        onSuccess = { bitmap ->
          val imgBmp = bitmap.asImageBitmap()
          _uiState.update { state ->
            val cur = state.customHud.customRatingPopup
            val updated = cur.copy(
              digitPngNames = cur.digitPngNames + (digit to name),
              digitPngBitmaps = cur.digitPngBitmaps + (digit to bitmap),
              digitPngImageBitmaps = cur.digitPngImageBitmaps + (digit to imgBmp),
              enabled = true,
            )
            state.copy(
              customHud = state.customHud.copy(customRatingPopup = updated, showRatingPopup = true),
              statusMessage = "Loaded score digit $digit PNG: $name",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to load digit $digit PNG: ${err.localizedMessage ?: "Invalid PNG"}")
          }
        },
      )
    }
  }

  fun clearScoreDigitPng(digit: Int) {
    if (digit !in 0..9) return
    _uiState.update { state ->
      val cur = state.customHud.customRatingPopup
      val updated = cur.copy(
        digitPngNames = cur.digitPngNames - digit,
        digitPngBitmaps = cur.digitPngBitmaps - digit,
        digitPngImageBitmaps = cur.digitPngImageBitmaps - digit,
      )
      state.copy(
        customHud = state.customHud.copy(customRatingPopup = updated),
        statusMessage = "Cleared digit $digit PNG",
      )
    }
  }

  // Custom Rating Popup Spritesheet PNG + Sparrow XML
  fun loadRatingPopupSpritesheet(uri: Uri) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "ratings.png"
      val result = decodeArgbBitmap(uri)
      result.fold(
        onSuccess = { bitmap ->
          _uiState.update { state ->
            val cur = state.customHud.customRatingPopup
            val updated = cur.copy(
              sheetName = name,
              bitmap = bitmap,
              imageBitmap = bitmap.asImageBitmap(),
              enabled = true,
            )
            val msg = if (updated.totalFrames == 0) {
              "Loaded rating sheet $name. Now load rating Sparrow .xml."
            } else {
              "Custom rating popup active: $name"
            }
            state.copy(
              customHud = state.customHud.copy(customRatingPopup = updated, showRatingPopup = true),
              statusMessage = msg,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to load rating PNG: ${err.localizedMessage ?: "Invalid PNG"}")
          }
        },
      )
    }
  }

  fun loadRatingPopupXml(uri: Uri) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "ratings.xml"
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val rawXml = getApplication<Application>().contentResolver.openInputStream(uri)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: throw IllegalStateException("Could not read rating popup Sparrow XML.")
          SparrowXmlParser.parseRatingPopup(rawXml).getOrThrow()
        }
      }
      result.fold(
        onSuccess = { parsed ->
          _uiState.update { state ->
            val cur = state.customHud.customRatingPopup
            val updated = parsed.copy(
              sheetName = cur.sheetName,
              xmlName = name,
              bitmap = cur.bitmap,
              imageBitmap = cur.imageBitmap,
              enabled = true,
              sickPngName = cur.sickPngName,
              sickPngBitmap = cur.sickPngBitmap,
              sickPngImageBitmap = cur.sickPngImageBitmap,
              goodPngName = cur.goodPngName,
              goodPngBitmap = cur.goodPngBitmap,
              goodPngImageBitmap = cur.goodPngImageBitmap,
              badPngName = cur.badPngName,
              badPngBitmap = cur.badPngBitmap,
              badPngImageBitmap = cur.badPngImageBitmap,
              shitPngName = cur.shitPngName,
              shitPngBitmap = cur.shitPngBitmap,
              shitPngImageBitmap = cur.shitPngImageBitmap,
              missPngName = cur.missPngName,
              missPngBitmap = cur.missPngBitmap,
              missPngImageBitmap = cur.missPngImageBitmap,
              digitPngNames = cur.digitPngNames,
              digitPngBitmaps = cur.digitPngBitmaps,
              digitPngImageBitmaps = cur.digitPngImageBitmaps,
            )
            val msg = if (updated.bitmap == null) {
              "Parsed ${updated.detectedRatingsCount}/5 ratings & ${updated.detectedDigitsCount}/10 digits. Now load .png."
            } else {
              "Custom rating popup active (${updated.detectedRatingsCount}/5 ratings, ${updated.detectedDigitsCount}/10 digits)"
            }
            state.copy(
              customHud = state.customHud.copy(customRatingPopup = updated, showRatingPopup = true),
              statusMessage = msg,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Invalid rating XML: ${err.localizedMessage ?: "Parse error"}")
          }
        },
      )
    }
  }

  fun toggleRatingPopupEnabled(enabled: Boolean) {
    _uiState.update { state ->
      val cur = state.customHud.customRatingPopup
      state.copy(customHud = state.customHud.copy(customRatingPopup = cur.copy(enabled = enabled)))
    }
  }

  fun clearRatingPopup() {
    _uiState.update { state ->
      state.copy(
        customHud = state.customHud.copy(customRatingPopup = CustomRatingPopup()),
        statusMessage = "Reset rating popups and score digits to default",
      )
    }
  }

  fun updateHudConfig(transform: (CustomHudConfig) -> CustomHudConfig) {
    _uiState.update { it.copy(customHud = transform(it.customHud)) }
  }

  fun loadStatsFont(uri: Uri) {
    viewModelScope.launch {
      val displayName = resolveDisplayName(uri) ?: "custom_stats_font.ttf"
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val ext = if (displayName.lowercase().endsWith(".otf")) "otf" else "ttf"
          val outFile = File(getApplication<Application>().filesDir, "custom_stats_font.$ext")
          getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output -> input.copyTo(output) }
          } ?: throw IllegalStateException("Could not open selected font file.")
          val typeface = Typeface.createFromFile(outFile)
            ?: throw IllegalStateException("Android could not decode font file.")
          Triple(displayName, outFile.absolutePath, typeface)
        }
      }
      result.fold(
        onSuccess = { (name, path, tf) ->
          _uiState.update { state ->
            state.copy(
              customHud = state.customHud.copy(
                statsFontPreset = StatsFontPreset.CUSTOM_FILE,
                statsFontName = name,
                statsFontPath = path,
                customTypeface = tf,
              ),
              statusMessage = "Applied stats font: $name",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Invalid font file: ${err.localizedMessage ?: "Unsupported font"}")
          }
        },
      )
    }
  }

  fun clearStatsFont() {
    _uiState.update { state ->
      state.copy(
        customHud = state.customHud.copy(
          statsFontPreset = StatsFontPreset.DEFAULT_MONO,
          statsFontName = null,
          statsFontPath = null,
          customTypeface = null,
        ),
        statusMessage = "Reset stats font to FNF Mono",
      )
    }
  }

  fun saveCurrentSkinPack(packName: String, onSaved: (CustomSkinPack) -> Unit) {
    val state = _uiState.value
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val packId = SkinPackStorage.sanitizePackId(packName)
          SkinPackStorage.savePack(
            context = getApplication(),
            packId = packId,
            packName = packName,
            noteskin = state.customNoteskin,
            splash = state.customSplash,
            ratingPopup = state.customHud.customRatingPopup,
          )
        }
      }
      result.fold(
        onSuccess = { pack ->
          _uiState.update {
            it.copy(
              activeSkinPackId = pack.id,
              statusMessage = "Saved Skin Pack: ${pack.name}",
            )
          }
          onSaved(pack)
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to save skin pack: ${err.localizedMessage}")
          }
        },
      )
    }
  }

  fun applySkinPack(packId: String) {
    viewModelScope.launch {
      val loaded = withContext(Dispatchers.IO) {
        SkinPackStorage.loadPackAssets(getApplication(), packId)
      }
      if (loaded != null) {
        _uiState.update { state ->
          state.copy(
            customNoteskin = loaded.noteskin,
            customSplash = loaded.splash,
            customHud = state.customHud.copy(
              customRatingPopup = loaded.ratingPopup,
              showRatingPopup = true,
            ),
            activeSkinPackId = loaded.pack.id,
            statusMessage = "Applied Skin Pack: ${loaded.pack.name}",
          )
        }
      } else {
        _uiState.update {
          it.copy(statusMessage = "Local assets for this skin pack were not found on this device.")
        }
      }
    }
  }

  fun deleteSkinPack(packId: String, onDeleted: () -> Unit) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        SkinPackStorage.deleteLocalPack(getApplication(), packId)
      }
      _uiState.update { state ->
        state.copy(
          activeSkinPackId = if (state.activeSkinPackId == packId) null else state.activeSkinPackId,
          statusMessage = "Deleted skin pack",
        )
      }
      onDeleted()
    }
  }

  fun updateWindowConfig(transform: (WindowConfig) -> WindowConfig) {
    _uiState.update { it.copy(windowConfig = transform(it.windowConfig)) }
  }

  fun resetWindowConfig() {
    _uiState.update { state ->
      state.copy(
        windowConfig = WindowConfig(),
        statusMessage = "Reset floating stage window and wallpaper",
      )
    }
  }

  fun loadWallpaperImage(uri: Uri) {
    viewModelScope.launch {
      val name = resolveDisplayName(uri) ?: "wallpaper.png"
      val result = decodeArgbBitmap(uri)
      result.fold(
        onSuccess = { bitmap ->
          val imgBmp = bitmap.asImageBitmap()
          _uiState.update { state ->
            state.copy(
              windowConfig = state.windowConfig.copy(
                enabled = true,
                wallpaperBitmap = bitmap,
                wallpaperImageName = name,
                wallpaperImageBitmap = imgBmp,
              ),
              statusMessage = "Applied wallpaper: $name (${bitmap.width}x${bitmap.height})",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = "Failed to load wallpaper: ${err.localizedMessage ?: "Invalid image"}")
          }
        },
      )
    }
  }

  fun clearWallpaperImage() {
    _uiState.update { state ->
      state.copy(
        windowConfig = state.windowConfig.copy(
          wallpaperBitmap = null,
          wallpaperImageName = null,
          wallpaperImageBitmap = null,
        ),
        statusMessage = "Cleared wallpaper image",
      )
    }
  }

  fun exportWorkspaceSnapshot(): WorkspaceSnapshot {
    val state = _uiState.value
    return WorkspaceSnapshot(
      chart = state.chart,
      modchartEvents = state.modchartEvents,
      customHud = state.customHud,
      windowConfig = state.windowConfig,
    )
  }

  fun applyWorkspaceSnapshot(snapshot: WorkspaceSnapshot) {
    pausePlayback()
    _uiState.update { state ->
      val preservedHud = snapshot.customHud.copy(
        oppIconName = state.customHud.oppIconName,
        oppIconBitmap = state.customHud.oppIconBitmap,
        oppIconImageBitmap = state.customHud.oppIconImageBitmap,
        oppWinningIconName = state.customHud.oppWinningIconName,
        oppWinningIconBitmap = state.customHud.oppWinningIconBitmap,
        oppWinningIconImageBitmap = state.customHud.oppWinningIconImageBitmap,
        oppLosingIconName = state.customHud.oppLosingIconName,
        oppLosingIconBitmap = state.customHud.oppLosingIconBitmap,
        oppLosingIconImageBitmap = state.customHud.oppLosingIconImageBitmap,
        oppAltIconName = state.customHud.oppAltIconName,
        oppAltIconBitmap = state.customHud.oppAltIconBitmap,
        oppAltIconImageBitmap = state.customHud.oppAltIconImageBitmap,
        bfIconName = state.customHud.bfIconName,
        bfIconBitmap = state.customHud.bfIconBitmap,
        bfIconImageBitmap = state.customHud.bfIconImageBitmap,
        bfWinningIconName = state.customHud.bfWinningIconName,
        bfWinningIconBitmap = state.customHud.bfWinningIconBitmap,
        bfWinningIconImageBitmap = state.customHud.bfWinningIconImageBitmap,
        bfLosingIconName = state.customHud.bfLosingIconName,
        bfLosingIconBitmap = state.customHud.bfLosingIconBitmap,
        bfLosingIconImageBitmap = state.customHud.bfLosingIconImageBitmap,
        bfAltIconName = state.customHud.bfAltIconName,
        bfAltIconBitmap = state.customHud.bfAltIconBitmap,
        bfAltIconImageBitmap = state.customHud.bfAltIconImageBitmap,
        customRatingPopup = state.customHud.customRatingPopup,
        customTypeface = state.customHud.customTypeface,
        statsFontPath = state.customHud.statsFontPath,
      )
      val restoredWindow = (snapshot.windowConfig ?: state.windowConfig).copy(
        wallpaperBitmap = state.windowConfig.wallpaperBitmap,
        wallpaperImageName = snapshot.windowConfig?.wallpaperImageName ?: state.windowConfig.wallpaperImageName,
        wallpaperImageBitmap = state.windowConfig.wallpaperImageBitmap,
      )
      state.copy(
        chart = snapshot.chart,
        modchartEvents = snapshot.modchartEvents,
        customHud = preservedHud,
        windowConfig = restoredWindow,
        selectedSectionIndex = 0,
        selectedNoteId = null,
        selectedEventId = snapshot.modchartEvents.firstOrNull()?.id,
        currentTimeMs = 0.0,
        statusMessage = "Loaded cloud workspace: ${snapshot.chart.songName}",
      )
    }
  }

  private suspend fun decodeArgbBitmap(uri: Uri): Result<Bitmap> = withContext(Dispatchers.IO) {
    runCatching {
      val opts = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inMutable = false
      }
      val decoded = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
      } ?: throw IllegalStateException("Could not decode image file.")
      if (decoded.config != Bitmap.Config.ARGB_8888) {
        decoded.copy(Bitmap.Config.ARGB_8888, false)
      } else {
        decoded
      }
    }
  }

  private fun resolveDisplayName(uri: Uri): String? = runCatching {
    getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
    }
  }.getOrNull()

  // Export Settings & Runners
  fun selectExportFormat(format: ExportFormat) {
    _uiState.update { it.copy(exportFormat = format) }
  }

  fun selectExportResolution(resolution: ExportResolution) {
    _uiState.update { it.copy(exportResolution = resolution) }
  }

  fun selectExportFps(fps: Int) {
    _uiState.update { it.copy(exportFps = fps) }
  }

  fun selectExportRangeMode(mode: ExportRangeMode) {
    _uiState.update { it.copy(exportRangeMode = mode) }
  }

  fun selectExportTargetEngine(engine: FnfEngineFormat) {
    _uiState.update { it.copy(exportTargetEngine = engine) }
  }

  fun selectMp4BackgroundMode(mode: Mp4BackgroundMode) {
    _uiState.update { it.copy(mp4BackgroundMode = mode) }
  }

  fun updateMp4CustomColor(argb: Int) {
    _uiState.update {
      it.copy(
        mp4BackgroundMode = Mp4BackgroundMode.CUSTOM,
        mp4CustomColorArgb = argb,
      )
    }
  }

  private fun buildExportSettings(): ExportSettings {
    val state = _uiState.value
    val chart = state.chart
    val starts = chart.sectionStartTimesMs()
    val (startMs, endMs) = when (state.exportRangeMode) {
      ExportRangeMode.CURRENT_SECTION -> {
        val idx = state.selectedSectionIndex.coerceIn(0, (chart.sections.size - 1).coerceAtLeast(0))
        val s = starts.getOrElse(idx) { 0.0 }
        val e = starts.getOrElse(idx + 1) { chart.totalDurationMs() }
        s to e
      }
      ExportRangeMode.FULL_SONG -> 0.0 to chart.totalDurationMs()
    }
    val mp4Bg = when (state.mp4BackgroundMode) {
      Mp4BackgroundMode.CUSTOM -> state.mp4CustomColorArgb
      else -> state.mp4BackgroundMode.defaultArgb
    }
    return ExportSettings(
      resolution = state.exportResolution,
      fps = state.exportFps,
      startMs = startMs,
      endMs = endMs,
      downscroll = state.downscroll,
      middlescroll = state.middlescroll,
      showHealthBar = state.showHealthBar,
      showSplashes = state.showSplashes,
      showOpponent = state.showOpponent,
      showPlayer = state.showPlayer,
      mp4BackgroundArgb = if (state.exportFormat == ExportFormat.MP4) mp4Bg else 0xFF000000.toInt(),
      windowConfig = state.windowConfig,
    )
  }

  fun exportWebmToUri(uri: Uri, onCompleteSuccess: () -> Unit = {}) {
    pausePlayback()
    val state = _uiState.value
    val settings = buildExportSettings()
    exportJob?.cancel()
    exportJob = viewModelScope.launch {
      _uiState.update { it.copy(exportState = ExportUiState.Exporting(0f, "Starting WebM Alpha render...")) }
      try {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
          val out = app.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Cannot open destination WebM file.")
          out.use { stream ->
            WebmAlphaExporter.export(
              context = app,
              outputStream = stream,
              chart = state.chart,
              events = state.modchartEvents,
              settings = settings,
              noteskin = state.customNoteskin,
              customSplash = state.customSplash,
              customHud = state.customHud,
              onProgress = { progress, label ->
                _uiState.update { it.copy(exportState = ExportUiState.Exporting(progress, label)) }
              },
            )
          }
        }
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("Transparent WebM Alpha video saved successfully."))
        }
        onCompleteSuccess()
      } catch (_: CancellationException) {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            exportState = ExportUiState.Error(
              "WebM export failed: ${t.localizedMessage ?: "Encoder error"}"
            )
          )
        }
      }
    }
  }

  fun exportPngZipToUri(uri: Uri) {
    pausePlayback()
    val state = _uiState.value
    val settings = buildExportSettings()
    exportJob?.cancel()
    exportJob = viewModelScope.launch {
      _uiState.update { it.copy(exportState = ExportUiState.Exporting(0f, "Rendering PNG sequence...")) }
      try {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
          val out = app.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Cannot open destination ZIP file.")
          out.use { stream ->
            PngSequenceZipExporter.export(
              outputStream = stream,
              chart = state.chart,
              events = state.modchartEvents,
              settings = settings,
              noteskin = state.customNoteskin,
              customSplash = state.customSplash,
              customHud = state.customHud,
              onProgress = { progress, label ->
                _uiState.update { it.copy(exportState = ExportUiState.Exporting(progress, label)) }
              },
            )
          }
        }
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("Transparent PNG Frame Sequence ZIP saved successfully."))
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            exportState = ExportUiState.Error(
              "PNG ZIP export failed: ${t.localizedMessage ?: "Write error"}"
            )
          )
        }
      }
    }
  }

  fun exportMovToUri(uri: Uri) {
    pausePlayback()
    val state = _uiState.value
    val settings = buildExportSettings()
    exportJob?.cancel()
    exportJob = viewModelScope.launch {
      _uiState.update { it.copy(exportState = ExportUiState.Exporting(0f, "Starting MOV Alpha render...")) }
      try {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
          val out = app.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Cannot open destination MOV file.")
          out.use { stream ->
            MovAlphaExporter.export(
              context = app,
              outputStream = stream,
              chart = state.chart,
              events = state.modchartEvents,
              settings = settings,
              noteskin = state.customNoteskin,
              customSplash = state.customSplash,
              customHud = state.customHud,
              onProgress = { progress, label ->
                _uiState.update { it.copy(exportState = ExportUiState.Exporting(progress, label)) }
              },
            )
          }
        }
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("Transparent MOV Alpha (RGBA) saved successfully."))
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            exportState = ExportUiState.Error(
              "MOV export failed: ${t.localizedMessage ?: "Muxer error"}"
            )
          )
        }
      }
    }
  }

  fun exportMp4ToUri(uri: Uri) {
    pausePlayback()
    val state = _uiState.value
    val settings = buildExportSettings()
    exportJob?.cancel()
    exportJob = viewModelScope.launch {
      _uiState.update { it.copy(exportState = ExportUiState.Exporting(0f, "Starting MP4 (H.264) render...")) }
      try {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
          val out = app.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Cannot open destination MP4 file.")
          out.use { stream ->
            Mp4VideoExporter.export(
              context = app,
              outputStream = stream,
              chart = state.chart,
              events = state.modchartEvents,
              settings = settings,
              noteskin = state.customNoteskin,
              customSplash = state.customSplash,
              customHud = state.customHud,
              onProgress = { progress, label ->
                _uiState.update { it.copy(exportState = ExportUiState.Exporting(progress, label)) }
              },
            )
          }
        }
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("MP4 (H.264) video saved successfully."))
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            exportState = ExportUiState.Error(
              "MP4 export failed: ${t.localizedMessage ?: "Encoder error"}"
            )
          )
        }
      }
    }
  }

  fun exportGifToUri(uri: Uri) {
    pausePlayback()
    val state = _uiState.value
    val settings = buildExportSettings()
    exportJob?.cancel()
    exportJob = viewModelScope.launch {
      _uiState.update { it.copy(exportState = ExportUiState.Exporting(0f, "Starting transparent GIF render...")) }
      try {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
          val out = app.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Cannot open destination GIF file.")
          out.use { stream ->
            GifAlphaExporter.export(
              outputStream = stream,
              chart = state.chart,
              events = state.modchartEvents,
              settings = settings,
              noteskin = state.customNoteskin,
              customSplash = state.customSplash,
              customHud = state.customHud,
              onProgress = { progress, label ->
                _uiState.update { it.copy(exportState = ExportUiState.Exporting(progress, label)) }
              },
            )
          }
        }
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("Transparent GIF89a saved successfully."))
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            exportState = ExportUiState.Error(
              "GIF export failed: ${t.localizedMessage ?: "Encoder error"}"
            )
          )
        }
      }
    }
  }

  fun exportWebpToUri(uri: Uri) {
    pausePlayback()
    val state = _uiState.value
    val settings = buildExportSettings()
    exportJob?.cancel()
    exportJob = viewModelScope.launch {
      _uiState.update { it.copy(exportState = ExportUiState.Exporting(0f, "Starting transparent WebP render...")) }
      try {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
          val out = app.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Cannot open destination WebP file.")
          out.use { stream ->
            WebpAlphaExporter.export(
              outputStream = stream,
              chart = state.chart,
              events = state.modchartEvents,
              settings = settings,
              noteskin = state.customNoteskin,
              customSplash = state.customSplash,
              customHud = state.customHud,
              onProgress = { progress, label ->
                _uiState.update { it.copy(exportState = ExportUiState.Exporting(progress, label)) }
              },
            )
          }
        }
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("Transparent Animated WebP saved successfully."))
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            exportState = ExportUiState.Error(
              "WebP export failed: ${t.localizedMessage ?: "Encoder error"}"
            )
          )
        }
      }
    }
  }

  fun exportPsychJsonToUri(uri: Uri) {
    val targetEngine = _uiState.value.exportTargetEngine
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val jsonText = MultiEngineChartCodec.exportChart(_uiState.value.chart, targetEngine)
          getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
            out.write(jsonText.toByteArray(Charsets.UTF_8))
          } ?: throw IllegalStateException("Cannot write JSON destination.")
        }
      }.onSuccess {
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("${targetEngine.label} .json chart saved."))
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(exportState = ExportUiState.Error("JSON export failed: ${err.localizedMessage}"))
        }
      }
    }
  }

  fun exportEventsJsonToUri(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val evText = MultiEngineChartCodec.exportEventsJson(_uiState.value.chart)
          getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
            out.write(evText.toByteArray(Charsets.UTF_8))
          } ?: throw IllegalStateException("Cannot write events.json destination.")
        }
      }.onSuccess {
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("Optional events.json saved successfully."))
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(exportState = ExportUiState.Error("events.json export failed: ${err.localizedMessage}"))
        }
      }
    }
  }

  fun exportVSliceMetadataToUri(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val metaText = MultiEngineChartCodec.exportVSliceMetadataJson(_uiState.value.chart)
          getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
            out.write(metaText.toByteArray(Charsets.UTF_8))
          } ?: throw IllegalStateException("Cannot write metadata JSON destination.")
        }
      }.onSuccess {
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("V-Slice -metadata.json saved."))
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(exportState = ExportUiState.Error("Metadata export failed: ${err.localizedMessage}"))
        }
      }
    }
  }

  fun exportPsychLuaToUri(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val luaText = PsychJsonCodec.exportPsychLuaModchart(
            chart = _uiState.value.chart,
            events = _uiState.value.modchartEvents,
          )
          getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
            out.write(luaText.toByteArray(Charsets.UTF_8))
          } ?: throw IllegalStateException("Cannot write Lua destination.")
        }
      }.onSuccess {
        _uiState.update {
          it.copy(exportState = ExportUiState.Success("Psych Engine .lua modchart script saved."))
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(exportState = ExportUiState.Error("Lua export failed: ${err.localizedMessage}"))
        }
      }
    }
  }

  fun cancelExport() {
    exportJob?.cancel()
    exportJob = null
    _uiState.update { it.copy(exportState = ExportUiState.Idle) }
  }

  override fun onCleared() {
    super.onCleared()
    playbackJob?.cancel()
    exportJob?.cancel()
    runCatching { mediaPlayer?.release() }
    runCatching { toneGenerator?.release() }
  }
}
