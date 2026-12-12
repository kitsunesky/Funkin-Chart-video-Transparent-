(function (FC) {
  "use strict";

  var DIR_COLORS = ["#C24B99", "#00FFFF", "#12FA05", "#F9393F"];
  var LANE_LABELS = ["O-L", "O-D", "O-U", "O-R", "B-L", "B-D", "B-U", "B-R"];
  var HUD_PALETTES = [
    { id: "classic", label: "Classic", opp: "#AF66CE", bf: "#31B0D1" },
    { id: "pico", label: "Pico/BF", opp: "#B7D855", bf: "#31B0D1" },
    { id: "crimson", label: "Crimson/Lime", opp: "#F9393F", bf: "#12FA05" },
    { id: "gold", label: "Gold/Violet", opp: "#FFD84A", bf: "#8A2BE2" },
    { id: "mono", label: "Monochrome", opp: "#E6E6E6", bf: "#3A3A48" }
  ];
  var SONG_EVENT_PRESETS = [
    { eventName: "Change Scroll Speed", defaultVal1: "1.35", defaultVal2: "0.75" },
    { eventName: "Change BPM", defaultVal1: "145", defaultVal2: "" },
    { eventName: "Set Note Visibility", defaultVal1: "opp", defaultVal2: "false" },
    { eventName: "Set Note Opacity", defaultVal1: "opp", defaultVal2: "0.35" },
    { eventName: "Add Camera Zoom", defaultVal1: "0.03", defaultVal2: "0.04" },
    { eventName: "Hey!", defaultVal1: "Both", defaultVal2: "" },
    { eventName: "Play Animation", defaultVal1: "hey", defaultVal2: "bf" },
    { eventName: "Camera Flash", defaultVal1: "0.75", defaultVal2: "0.4" },
    { eventName: "Screen Shake", defaultVal1: "0.02", defaultVal2: "0.35" },
    { eventName: "Change Character", defaultVal1: "bf", defaultVal2: "bf-car" },
    { eventName: "Change Icon", defaultVal1: "opp", defaultVal2: "pico" },
    { eventName: "Move Window", defaultVal1: "0.28,0.34", defaultVal2: "0.45,sine" },
    { eventName: "Resize Window", defaultVal1: "0.58,0.58", defaultVal2: "0.45,back" },
    { eventName: "Set GF Speed", defaultVal1: "2", defaultVal2: "" }
  ];
  var RATING_COMBO_ANIMS = [
    { id: "CLASSIC_HOP", label: "Classic Hop" },
    { id: "ELASTIC_POP", label: "Elastic Pop" },
    { id: "SWIRL_SPIRAL", label: "Swirl Spiral" },
    { id: "SHAKE_SLAM", label: "Shake Slam" },
    { id: "FLOAT_DRIFT", label: "Float Drift" },
    { id: "ZOOM_SNAP", label: "Zoom Snap" },
    { id: "WAVE_CASCADE", label: "Wave Cascade" },
    { id: "FLIP_SPIN", label: "Flip Spin" },
    { id: "GRAVITY_ARC", label: "Gravity Arc" },
    { id: "GLITCH_JITTER", label: "Glitch Jitter" },
    { id: "SLIDE_LEFT", label: "Slide Left" },
    { id: "BOUNCE_DROP", label: "Bounce Drop" }
  ];
  var CHANGELOG_VERSION = "0.10";
  var STORAGE_CHANGELOG_KEY = "fc_v010_changelog_dismissed";
  var STORAGE_PACKS_KEY = "fc_v010_skin_packs";
  var STORAGE_ACCOUNTS_KEY = "fc_v010_accounts";
  var STORAGE_LAST_CODE_KEY = "fc_v010_last_code";
  var STORAGE_CODE_GEN_TS_KEY = "fc_v010_last_code_gen_ms";
  var CODE_GEN_COOLDOWN_MS = 3 * 24 * 60 * 60 * 1000;
  var STATS_FONT_COLORS = ["#FFFFFF", "#00E5FF", "#FF2A7A", "#FFE600", "#12FA05", "#AF66CE"];
  var DRAIN_PRESETS = {
    STANDARD: {
      enabled: true, opponentDrainEnabled: true, playerGainPerHit: 0.045, holdGainBonus: 0.04,
      opponentDrainPerHit: 0.015, opponentDrainPerHold: 0.008, opponentDrainFloor: 0.30, missPenalty: 0.28, startingHealth: 1.0
    },
    HARD_DRAIN: {
      enabled: true, opponentDrainEnabled: true, playerGainPerHit: 0.032, holdGainBonus: 0.028,
      opponentDrainPerHit: 0.032, opponentDrainPerHold: 0.018, opponentDrainFloor: 0.14, missPenalty: 0.38, startingHealth: 1.0
    },
    FAIR_TRADE: {
      enabled: true, opponentDrainEnabled: true, playerGainPerHit: 0.045, holdGainBonus: 0.04,
      opponentDrainPerHit: 0.022, opponentDrainPerHold: 0.012, opponentDrainFloor: 0.22, missPenalty: 0.24, startingHealth: 1.0
    },
    TRAINING_NO_DRAIN: {
      enabled: false, opponentDrainEnabled: false, playerGainPerHit: 0.045, holdGainBonus: 0.04,
      opponentDrainPerHit: 0, opponentDrainPerHold: 0, opponentDrainFloor: 1.0, missPenalty: 0, startingHealth: 1.0
    }
  };

  var state = {
    chart: null,
    modchartEvents: [],
    selectedModId: null,
    selectedSongEventId: null,
    selectedSectionIndex: 0,
    selectedNoteId: null,
    activeNoteType: "",
    currentTimeMs: 0,
    isPlaying: false,
    downscroll: false,
    middlescroll: false,
    showHealthBar: true,
    showSplashes: true,
    showAlphaGrid: true,
    showOpponent: true,
    showPlayer: true,
    metronomeEnabled: true,
    lastBeatIndex: -1,
    audioEl: null,
    audioUrl: null,
    audioFileName: null,
    lastImportedRawJson: null,
    vSliceMetadata: null,
    noteskin: {
      sheetName: null,
      xmlName: null,
      rawXml: null,
      preset: "AUTO",
      image: null,
      atlas: null,
      enabled: true
    },
    customSplash: {
      sheetName: null,
      xmlName: null,
      rawXml: null,
      image: null,
      byDirection: null,
      totalFrames: 0,
      detectedDirs: 0,
      enabled: true
    },
    customHud: {
      oppIconName: null,
      oppIcon: null,
      oppWinIconName: null,
      oppWinIcon: null,
      oppLoseIconName: null,
      oppLoseIcon: null,
      oppAltIconName: null,
      oppAltIcon: null,
      bfIconName: null,
      bfIcon: null,
      bfWinIconName: null,
      bfWinIcon: null,
      bfLoseIconName: null,
      bfLoseIcon: null,
      bfAltIconName: null,
      bfAltIcon: null,
      oppBarColor: "#AF66CE",
      bfBarColor: "#31B0D1",
      barLengthScale: 1.0,
      barHeightScale: 1.0,
      iconSizeScale: 1.0,
      iconBopStrength: 0.16,
      iconBopBeats: 1,
      iconBopTiltDeg: 8,
      iconBopStyle: "CLASSIC",
      showScoreText: true,
      showTimeBar: true,
      showRatingPopup: true,
      customHudTitle: "",
      ratingPopup: {
        sheetName: null,
        xmlName: null,
        rawXml: null,
        image: null,
        sick: [],
        good: [],
        bad: [],
        shit: [],
        miss: [],
        digits: {},
        ratingPngs: {},
        ratingPngNames: {},
        digitPngs: {},
        digitPngNames: {},
        detectedRatings: 0,
        detectedDigits: 0,
        totalFrames: 0,
        enabled: true
      },
      healthDrain: Object.assign({}, DRAIN_PRESETS.STANDARD),
      statsFontPreset: "DEFAULT_MONO",
      statsFontName: null,
      statsFontFamily: null,
      statsFontScale: 1.0,
      statsFontColor: "#FFFFFF",
      ratingComboAnim: "CLASSIC_HOP"
    },
    windowConfig: {
      enabled: false,
      title: "FunkinChart Window",
      normX: 0.5,
      normY: 0.5,
      widthScale: 0.82,
      heightScale: 0.82,
      cornerRadiusPx: 18,
      angleDeg: 0,
      alpha: 1.0,
      backdropAlpha: 0.78,
      showTitleBar: true,
      showBorder: true,
      accentColor: "#00E5FF",
      backdropColor: "#121420",
      wallpaperPreset: "TRANSPARENT",
      wallpaperCustomColor: "#14182B",
      wallpaperFit: "COVER",
      wallpaperDim: 0,
      wallpaperName: null,
      wallpaperImage: null
    },
    activeTab: "grid",
    mp4BgMode: "BLACK",
    mp4CustomColor: "#00FF00",
    activeSkinPackId: null,
    activeAccessCode: null,
    exportFormat: "WEBM_ALPHA",
    exportTargetEngine: "PSYCH",
    exportSignal: null
  };

  var audioCtx = null;
  var rafId = null;
  var lastFrameTs = 0;

  function el(id) {
    return document.getElementById(id);
  }

  function showToast(msg) {
    var box = el("toast-bar");
    box.textContent = msg;
    box.hidden = false;
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(function () {
      box.hidden = true;
    }, 3200);
  }

  function playBeatClick(isDownbeat) {
    try {
      if (!audioCtx) audioCtx = new (window.AudioContext || window.webkitAudioContext)();
      if (audioCtx.state === "suspended") audioCtx.resume();
      var osc = audioCtx.createOscillator();
      var gain = audioCtx.createGain();
      osc.type = "triangle";
      osc.frequency.value = isDownbeat ? 980 : 660;
      gain.gain.setValueAtTime(0.08, audioCtx.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, audioCtx.currentTime + 0.045);
      osc.connect(gain);
      gain.connect(audioCtx.destination);
      osc.start();
      osc.stop(audioCtx.currentTime + 0.05);
    } catch (_) {
      // Ignore audio autoplay block until user interaction
    }
  }

  function safeFilename(name) {
    return (name || "fnf_chart").toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "") || "fnf_chart";
  }

  function normalizeModEvent(ev) {
    if (!Array.isArray(ev.targetLanes)) ev.targetLanes = [];
    if (ev.mutualMirror === undefined) ev.mutualMirror = false;
    if (!ev.scrollMode) ev.scrollMode = "INHERIT";
    if (!ev.middlescrollMode) ev.middlescrollMode = "INHERIT";
    if (ev.noteAlpha == null) ev.noteAlpha = 1;
    if (ev.notesVisible === undefined) ev.notesVisible = true;
    if (ev.strumsVisible === undefined) ev.strumsVisible = true;
    if (ev.affectWindow === undefined) ev.affectWindow = false;
    if (ev.winOffsetX == null) ev.winOffsetX = 0;
    if (ev.winOffsetY == null) ev.winOffsetY = 0;
    if (ev.winWidthScale == null) ev.winWidthScale = 1;
    if (ev.winHeightScale == null) ev.winHeightScale = 1;
    if (ev.winAngleDeg == null) ev.winAngleDeg = 0;
    if (ev.winAlpha == null) ev.winAlpha = 1;
    return ev;
  }

  function effectiveMp4BgColor() {
    if (state.mp4BgMode === "GREEN_SCREEN") return "#00FF00";
    if (state.mp4BgMode === "BLUE_SCREEN") return "#0000FF";
    if (state.mp4BgMode === "CUSTOM") return state.mp4CustomColor || "#00FF00";
    return "#000000";
  }

  function loadBundle(bundle) {
    state.isPlaying = false;
    if (state.audioEl) state.audioEl.pause();
    state.chart = FC.makeChartHelpers(JSON.parse(JSON.stringify(bundle.chart)));
    if (!Array.isArray(state.chart.events)) state.chart.events = [];
    state.modchartEvents = JSON.parse(JSON.stringify(bundle.modchartEvents || [])).map(normalizeModEvent);
    state.selectedModId = state.modchartEvents.length ? state.modchartEvents[0].id : null;
    state.selectedSongEventId = state.chart.events.length ? state.chart.events[0].id : null;
    state.selectedSectionIndex = 0;
    state.selectedNoteId = null;
    state.currentTimeMs = 0;
    state.lastImportedRawJson = null;
    state.exportTargetEngine = state.chart.sourceEngine;
    refreshAll();
  }

  function refreshAll() {
    var chart = state.chart;
    if (!Array.isArray(chart.events)) chart.events = [];
    var eng = FC.engineMeta(chart.sourceEngine);
    el("topbar-subtitle").textContent = chart.songName.toUpperCase() + " | " + Math.round(chart.bpm) + " BPM | " + eng.shortLabel.toUpperCase();
    el("hud-bpm").textContent = Math.round(chart.effectiveBpmAt(state.currentTimeMs)) + " BPM | x" + Number(chart.speed).toFixed(1);
    el("hud-characters").textContent = chart.player1.toUpperCase() + " vs " + chart.player2.toUpperCase();
    el("hud-counts").textContent = "Notes: " + chart.allNotesSorted().length + " | Mods: " + state.modchartEvents.length + " | Ev: " + chart.events.length;

    var skinReady = Boolean(state.noteskin.enabled && state.noteskin.image && state.noteskin.atlas);
    el("hud-skin").hidden = !skinReady;
    el("hud-alpha").hidden = !state.showAlphaGrid;
    el("stage-card").classList.toggle("solid-bg", !state.showAlphaGrid);

    el("chip-downscroll").classList.toggle("fc-chip-active", state.downscroll);
    el("chip-middlescroll").classList.toggle("fc-chip-active", state.middlescroll);
    el("chip-healthbar").classList.toggle("fc-chip-active-magenta", state.showHealthBar);
    el("chip-splashes").classList.toggle("fc-chip-active", state.showSplashes);
    el("chip-exp-down").classList.toggle("fc-chip-active", state.downscroll);
    el("chip-exp-middle").classList.toggle("fc-chip-active", state.middlescroll);
    el("chip-exp-health").classList.toggle("fc-chip-active-magenta", state.showHealthBar);
    el("chip-exp-splash").classList.toggle("fc-chip-active", state.showSplashes);
    el("chip-alpha-grid").classList.toggle("fc-chip-active-magenta", state.showAlphaGrid);
    el("chip-exp-opp").classList.toggle("fc-chip-active", state.showOpponent);
    el("chip-exp-bf").classList.toggle("fc-chip-active", state.showPlayer);

    var totalMs = chart.totalDurationMs();
    var scrubber = el("playback-scrubber");
    scrubber.max = String(Math.round(totalMs));
    scrubber.value = String(Math.round(state.currentTimeMs));

    updateTransportText();
    renderGridCanvas();
    renderStage();
    refreshSectionPanel();
    refreshSongPanel();
    refreshModchartPanel();
    refreshEventsPanel();
    refreshWindowsPanel();
    refreshNoteskinPanel();
    refreshExportEngineChips();
  }

  function updateTransportText() {
    var step = Math.max(0, Math.floor(state.chart.timeToStep(state.currentTimeMs)));
    var beat = Math.floor(step / 4);
    var sec = (state.currentTimeMs / 1000).toFixed(1);
    el("transport-readout").textContent = "ST " + String(step).padStart(3, "0") + " | BT " + String(beat).padStart(2, "0") + " | " + sec + "s";
    el("btn-play-pause").textContent = state.isPlaying ? "PAUSE" : "PLAY";
  }

  function renderStage() {
    var mp4Preview = (state.activeTab === "export" && state.exportFormat === "MP4")
      ? effectiveMp4BgColor()
      : null;
    FC.renderStageFrame(el("stage-canvas"), {
      chart: state.chart,
      modchartEvents: state.modchartEvents,
      timeMs: state.currentTimeMs,
      downscroll: state.downscroll,
      middlescroll: state.middlescroll,
      showHealthBar: state.showHealthBar,
      showSplashes: state.showSplashes,
      showOpponent: state.showOpponent,
      showPlayer: state.showPlayer,
      noteskin: state.noteskin,
      customSplash: state.customSplash,
      customHud: state.customHud,
      windowConfig: state.windowConfig,
      mp4BgPreviewColor: mp4Preview
    });
  }

  function renderGridCanvas() {
    var canvas = el("chart-grid-canvas");
    var ctx = canvas.getContext("2d");
    var chart = state.chart;
    var secIdx = Math.max(0, Math.min(chart.sections.length - 1, state.selectedSectionIndex));
    state.selectedSectionIndex = secIdx;
    var sec = chart.sections[secIdx];
    var starts = chart.sectionStartTimesMs();
    var secStart = starts[secIdx] || 0;
    var stepMs = FC.stepCrochetMs(sec.changeBpm ? sec.bpm : chart.bpm);
    var stepCount = sec.sectionBeats > 0 ? Math.max(1, Math.round(sec.sectionBeats * 4)) : (sec.lengthInSteps || 16);

    el("grid-sec-label").textContent = "SEC " + secIdx + (sec.mustHitSection ? " (BF)" : " (OPP)");

    var rowH = 34;
    var desiredH = stepCount * rowH;
    if (canvas.height !== desiredH) canvas.height = desiredH;
    var w = canvas.width;
    var colW = w / 8;

    ctx.clearRect(0, 0, w, canvas.height);

    for (var row = 0; row < stepCount; row++) {
      var y = row * rowH;
      for (var col = 0; col < 8; col++) {
        var dark = (row + col) % 2 === 0;
        ctx.fillStyle = dark ? "#181926" : "#212233";
        ctx.fillRect(col * colW, y, colW, rowH);
      }
      if (row % 4 === 0) {
        ctx.fillStyle = "rgba(255, 255, 255, 0.14)";
        ctx.fillRect(0, y, w, 2);
      }
    }

    ctx.fillStyle = "#FF2A7A";
    ctx.fillRect(colW * 4 - 1.5, 0, 3, canvas.height);

    var secEvents = chart.events || [];
    for (var ei = 0; ei < secEvents.length; ei++) {
      var ev = secEvents[ei];
      var evStep = (ev.timeMs - secStart) / stepMs;
      if (evStep < -0.25 || evStep >= stepCount + 0.25) continue;
      var ey = evStep * rowH;
      ctx.fillStyle = "rgba(255, 230, 0, 0.22)";
      ctx.fillRect(0, ey, w, 4);
      ctx.fillStyle = "#FFE600";
      ctx.fillRect(2, ey + 4, 24, 15);
      ctx.fillStyle = "#090A10";
      ctx.font = "bold 10px monospace";
      ctx.textAlign = "center";
      ctx.fillText("EV", 14, ey + 15);
    }

    sec.notes.forEach(function (note) {
      var relStep = (note.strumTimeMs - secStart) / stepMs;
      if (relStep < -0.5 || relStep >= stepCount + 0.5) return;
      var ny = relStep * rowH + rowH / 2;
      var nx = note.lane * colW + colW / 2;
      var color = note.noteType && note.noteType.toLowerCase().indexOf("hurt") >= 0 ? "#F9393F" : DIR_COLORS[note.lane % 4];

      if (note.sustainLengthMs > 5) {
        var susPx = (note.sustainLengthMs / stepMs) * rowH;
        ctx.fillStyle = color;
        ctx.globalAlpha = 0.55;
        ctx.fillRect(nx - 6, ny, 12, susPx);
        ctx.fillStyle = "#FFFFFF";
        ctx.globalAlpha = 0.26;
        ctx.fillRect(nx - 2, ny, 4, susPx);
        ctx.globalAlpha = 1;
      }

      ctx.beginPath();
      ctx.arc(nx, ny, Math.min(colW, rowH) * 0.34, 0, Math.PI * 2);
      ctx.fillStyle = color;
      ctx.fill();
      ctx.lineWidth = note.id === state.selectedNoteId ? 3 : 1.5;
      ctx.strokeStyle = note.id === state.selectedNoteId ? "#FFE600" : "#0B0B12";
      ctx.stroke();

      if (note.noteType) {
        ctx.fillStyle = "#FFFFFF";
        ctx.font = "bold 9px monospace";
        ctx.textAlign = "center";
        ctx.fillText(note.noteType.slice(0, 4).toUpperCase(), nx, ny + 3);
      }
    });

    var curStep = chart.timeToStep(state.currentTimeMs);
    var secStartStep = 0;
    for (var i = 0; i < secIdx; i++) {
      var s = chart.sections[i];
      secStartStep += s.sectionBeats > 0 ? Math.max(1, Math.round(s.sectionBeats * 4)) : (s.lengthInSteps || 16);
    }
    var localStep = curStep - secStartStep;
    if (localStep >= 0 && localStep <= stepCount) {
      var py = localStep * rowH;
      ctx.fillStyle = "#00E5FF";
      ctx.fillRect(0, py - 1.5, w, 3);
    }

    var selBar = el("selected-note-bar");
    var foundSel = findSelectedNote();
    if (foundSel) {
      selBar.hidden = false;
      el("selected-note-info").textContent = "Note Lane " + foundSel.note.lane + " | Sus: " + Math.round(foundSel.note.sustainLengthMs) + "ms" + (foundSel.note.noteType ? " | " + foundSel.note.noteType : "");
    } else {
      selBar.hidden = true;
    }
  }

  function findSelectedNote() {
    if (!state.selectedNoteId) return null;
    for (var s = 0; s < state.chart.sections.length; s++) {
      var notes = state.chart.sections[s].notes;
      for (var i = 0; i < notes.length; i++) {
        if (notes[i].id === state.selectedNoteId) {
          return { section: state.chart.sections[s], index: i, note: notes[i] };
        }
      }
    }
    return null;
  }

  function refreshSectionPanel() {
    var sec = state.chart.sections[state.selectedSectionIndex];
    el("sec-panel-title").textContent = "SECTION " + state.selectedSectionIndex + " PROPERTIES (" + sec.notes.length + " NOTES)";
    el("btn-sec-musthit").classList.toggle("fc-chip-active", sec.mustHitSection);
    el("btn-sec-altanim").classList.toggle("fc-chip-active", sec.altAnim);
    el("btn-sec-changebpm").classList.toggle("fc-chip-active", sec.changeBpm);
    el("sec-bpm-row").hidden = !sec.changeBpm;
    el("input-sec-bpm").value = String(sec.bpm);
  }

  function refreshSongPanel() {
    var c = state.chart;
    var eng = FC.engineMeta(c.sourceEngine);
    el("song-engine-banner").textContent = "Detected Engine: " + eng.label + " | Difficulty: " + c.activeDifficulty.toUpperCase() + (state.vSliceMetadata ? " | V-Slice Meta Loaded" : "");

    var diffRow = el("vslice-diff-row");
    diffRow.innerHTML = "";
    if ((c.sourceEngine === "V_SLICE" || c.sourceEngine === "P_SLICE") && c.availableDifficulties.length > 1) {
      diffRow.hidden = false;
      c.availableDifficulties.forEach(function (diff) {
        var btn = document.createElement("button");
        btn.type = "button";
        btn.className = "fc-chip" + (diff === c.activeDifficulty ? " fc-chip-active-magenta" : "");
        btn.textContent = diff.toUpperCase();
        btn.onclick = function () {
          if (state.lastImportedRawJson) {
            try {
              state.chart = FC.parseChart(state.lastImportedRawJson, diff, state.vSliceMetadata);
              state.selectedSectionIndex = 0;
              state.selectedNoteId = null;
              refreshAll();
              showToast("Switched difficulty to " + diff.toUpperCase());
            } catch (e) {
              showToast("Failed to switch difficulty: " + e.message);
            }
          }
        };
        diffRow.appendChild(btn);
      });
    } else {
      diffRow.hidden = true;
    }

    el("input-song-name").value = c.songName;
    el("input-song-bpm").value = String(c.bpm);
    el("input-song-speed").value = String(c.speed);
    el("input-song-p1").value = c.player1;
    el("input-song-p2").value = c.player2;
    el("btn-toggle-metronome").classList.toggle("fc-chip-active", state.metronomeEnabled);
    el("btn-toggle-metronome").textContent = state.metronomeEnabled ? "Beat Click: ON" : "Beat Click: OFF";
    el("audio-file-label").textContent = state.audioFileName ? "Loaded Audio: " + state.audioFileName : "No audio loaded. Playback uses internal Web Audio metronome timer.";
    el("btn-clear-audio").hidden = !state.audioEl;
  }

  function renderMutualPad(ev) {
    var canvas = el("mutual-pad-canvas");
    if (!canvas || !ev) return;
    var ctx = canvas.getContext("2d");
    var w = canvas.width;
    var h = canvas.height;
    var cx = w / 2;
    var cy = h / 2;
    var padRange = 420;

    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = "#141422";
    ctx.fillRect(0, 0, w, h);

    ctx.strokeStyle = "rgba(48, 50, 74, 0.7)";
    ctx.lineWidth = 1;
    for (var gx = 1; gx <= 3; gx++) {
      var px = (w / 4) * gx;
      ctx.beginPath(); ctx.moveTo(px, 0); ctx.lineTo(px, h); ctx.stroke();
    }
    for (var gy = 1; gy <= 3; gy++) {
      var py = (h / 4) * gy;
      ctx.beginPath(); ctx.moveTo(0, py); ctx.lineTo(w, py); ctx.stroke();
    }

    ctx.strokeStyle = "rgba(255, 255, 255, 0.28)";
    ctx.beginPath(); ctx.moveTo(cx, 0); ctx.lineTo(cx, h); ctx.stroke();
    ctx.beginPath(); ctx.moveTo(0, cy); ctx.lineTo(w, cy); ctx.stroke();

    var ox = ev.offsetX || 0;
    var oy = ev.offsetY || 0;
    var nx = Math.max(-1, Math.min(1, ox / padRange));
    var ny = Math.max(-1, Math.min(1, oy / padRange));
    var hx = cx + nx * (w * 0.44);
    var hy = cy + ny * (h * 0.42);

    ctx.strokeStyle = "#00E5FF";
    ctx.lineWidth = 2;
    ctx.beginPath(); ctx.moveTo(cx, cy); ctx.lineTo(hx, hy); ctx.stroke();

    if (ev.mutualMirror) {
      var mx = cx - nx * (w * 0.44);
      ctx.strokeStyle = "#FF2A7A";
      ctx.beginPath(); ctx.moveTo(cx, cy); ctx.lineTo(mx, hy); ctx.stroke();
      ctx.beginPath();
      ctx.arc(mx, hy, 8, 0, Math.PI * 2);
      ctx.fillStyle = "#FF2A7A";
      ctx.fill();
      ctx.lineWidth = 2;
      ctx.strokeStyle = "#FFFFFF";
      ctx.stroke();
    }

    ctx.beginPath();
    ctx.arc(hx, hy, 10, 0, Math.PI * 2);
    ctx.fillStyle = "#00E5FF";
    ctx.fill();
    ctx.lineWidth = 2;
    ctx.strokeStyle = "#FFFFFF";
    ctx.stroke();

    el("mutual-pad-readout").textContent = "X: " + Math.round(ox) + " | Y: " + Math.round(oy) + (ev.mutualMirror ? " (MIRROR)" : "");
  }

  function refreshModchartPanel() {
    el("mod-event-count").textContent = String(state.modchartEvents.length);
    var list = el("mod-events-list");
    list.innerHTML = "";

    state.modchartEvents.forEach(function (ev) {
      normalizeModEvent(ev);
      var item = document.createElement("div");
      item.className = "fc-list-item" + (ev.id === state.selectedModId ? " selected" : "");
      var laneTag = ev.targetLanes && ev.targetLanes.length ? "L" + ev.targetLanes.join(",") : ev.target;
      var tags = [ev.behavior];
      if (ev.mutualMirror) tags.push("MIRROR");
      if (ev.scrollMode && ev.scrollMode !== "INHERIT") tags.push(ev.scrollMode);
      if (ev.middlescrollMode && ev.middlescrollMode !== "INHERIT") tags.push(ev.middlescrollMode);
      item.innerHTML = "<span><b>" + ev.name + "</b> (" + laneTag + ")</span><span>" + tags.join(" | ") + " | ST " + ev.startStep + "-" + ev.endStep + "</span>";
      item.onclick = function () {
        state.selectedModId = ev.id;
        refreshModchartPanel();
      };
      list.appendChild(item);
    });

    var sel = state.modchartEvents.find(function (e) { return e.id === state.selectedModId; });
    var inspector = el("mod-inspector");
    if (!sel) {
      inspector.hidden = true;
      return;
    }
    normalizeModEvent(sel);
    inspector.hidden = false;
    el("mod-name").value = sel.name;
    el("mod-target").value = sel.target;
    el("mod-start-step").value = String(sel.startStep);
    el("mod-end-step").value = String(sel.endStep);
    el("mod-easing").value = sel.easing;
    el("mod-behavior").value = sel.behavior;
    el("mod-scroll-mode").value = sel.scrollMode || "INHERIT";
    el("mod-middlescroll-mode").value = sel.middlescrollMode || "INHERIT";

    el("btn-mod-mutual-mirror").classList.toggle("fc-chip-active-magenta", Boolean(sel.mutualMirror));
    el("btn-mod-mutual-mirror").textContent = sel.mutualMirror ? "Mutual Mirror: ON" : "Mutual Mirror: OFF";
    renderMutualPad(sel);

    var pillsWrap = el("mod-lane-pills");
    pillsWrap.innerHTML = "";
    var activeLanes = FC.effectiveLanesForEvent(sel);
    LANE_LABELS.forEach(function (lbl, laneIdx) {
      var active = activeLanes.indexOf(laneIdx) >= 0;
      var chip = document.createElement("button");
      chip.type = "button";
      chip.className = "fc-chip" + (active ? (laneIdx < 4 ? " fc-chip-active-magenta" : " fc-chip-active") : "");
      chip.textContent = lbl;
      chip.onclick = function () {
        var next = activeLanes.slice();
        var pos = next.indexOf(laneIdx);
        if (pos >= 0) {
          if (next.length > 1) next.splice(pos, 1);
        } else {
          next.push(laneIdx);
        }
        next.sort(function (a, b) { return a - b; });
        sel.targetLanes = next;
        refreshModchartPanel();
        renderStage();
      };
      pillsWrap.appendChild(chip);
    });

    var sliderKeys = [
      "offsetX", "offsetY", "waveAmpX", "waveAmpY", "waveSpeed", "drunkAmp",
      "angleDeg", "scaleX", "scaleY", "alpha", "noteAlpha",
      "winOffsetX", "winOffsetY", "winWidthScale", "winHeightScale", "winAngleDeg", "winAlpha"
    ];
    sliderKeys.forEach(function (k) {
      var sliderEl = el("mod-" + k);
      var numEl = el("num-" + k);
      var val = Number(sel[k] != null ? sel[k] : (k === "winWidthScale" || k === "winHeightScale" || k === "winAlpha" ? 1 : 0));
      if (sliderEl) {
        var sMin = Number(sliderEl.min);
        var sMax = Number(sliderEl.max);
        sliderEl.value = String(Math.max(sMin, Math.min(sMax, val)));
      }
      if (numEl) {
        numEl.value = (k === "scaleX" || k === "scaleY" || k === "alpha" || k === "noteAlpha" || k === "winWidthScale" || k === "winHeightScale" || k === "winAlpha")
          ? val.toFixed(2)
          : (k === "waveSpeed" ? val.toFixed(1) : String(Math.round(val)));
      }
    });

    el("btn-mod-notes-vis").classList.toggle("fc-chip-active", sel.notesVisible !== false);
    el("btn-mod-notes-vis").textContent = sel.notesVisible !== false ? "Notes Visible: ON" : "Notes Visible: OFF";
    el("btn-mod-strums-vis").classList.toggle("fc-chip-active", sel.strumsVisible !== false);
    el("btn-mod-strums-vis").textContent = sel.strumsVisible !== false ? "Strums Visible: ON" : "Strums Visible: OFF";
    if (el("btn-mod-affect-win")) {
      el("btn-mod-affect-win").classList.toggle("fc-chip-active-magenta", Boolean(sel.affectWindow));
      el("btn-mod-affect-win").textContent = sel.affectWindow ? "Affect Window: ON" : "Affect Window: OFF";
      el("mod-win-fields").hidden = !sel.affectWindow;
    }
  }

  function refreshEventsPanel() {
    var evList = state.chart.events || [];
    el("song-event-count").textContent = String(evList.length);
    var listEl = el("song-events-list");
    listEl.innerHTML = "";

    evList.forEach(function (ev) {
      var st = Math.max(0, Math.floor(state.chart.timeToStep(ev.timeMs)));
      var item = document.createElement("div");
      item.className = "fc-list-item" + (ev.id === state.selectedSongEventId ? " selected" : "");
      item.innerHTML = "<span><b>" + ev.eventName + "</b> | V1: " + (ev.value1 || "-") + "</span><span>ST " + String(st).padStart(3, "0") + "</span>";
      item.onclick = function () {
        state.selectedSongEventId = ev.id;
        if (!state.isPlaying) {
          state.currentTimeMs = ev.timeMs;
        }
        refreshAll();
      };
      listEl.appendChild(item);
    });

    var sel = evList.find(function (e) { return e.id === state.selectedSongEventId; });
    var inspector = el("song-event-inspector");
    if (!sel) {
      inspector.hidden = true;
      return;
    }
    inspector.hidden = false;
    el("ev-name").value = sel.eventName || "";
    el("ev-val1").value = sel.value1 || "";
    el("ev-val2").value = sel.value2 || "";
    var hintEl = el("ev-hint");
    var lowerName = String(sel.eventName || "").toLowerCase();
    if (lowerName.indexOf("icon") >= 0) {
      hintEl.hidden = false;
      hintEl.textContent = "Change Icon: V1 = opp | bf | both, V2 = character name (pico, mom, spooky, senpai, spirit, tank, gf, alt) or 'default' to reset.";
    } else if (lowerName.indexOf("scroll speed") >= 0) {
      hintEl.hidden = false;
      hintEl.textContent = "Change Scroll Speed: V1 = multiplier (e.g. 1.35), V2 = tween seconds (e.g. 0.75).";
    } else if (lowerName.indexOf("move window") >= 0) {
      hintEl.hidden = false;
      hintEl.textContent = "Move Window: V1 = \"x,y\" (0..1 normalized or pixel offset), V2 = \"durSec,easing\" (sine, quad, back, elastic, bounce, linear).";
    } else if (lowerName.indexOf("resize window") >= 0) {
      hintEl.hidden = false;
      hintEl.textContent = "Resize Window: V1 = \"wScale,hScale\" (e.g. 0.58,0.58 or pixels), V2 = \"durSec,easing\".";
    } else {
      hintEl.hidden = true;
    }
    var curSt = Math.max(0, Math.floor(state.chart.timeToStep(state.currentTimeMs)));
    el("btn-move-event-playhead").textContent = "Move Event to Playhead (Step " + curSt + ")";
  }

  function refreshWindowsPanel() {
    var wc = state.windowConfig;
    if (!wc || !el("panel-windows")) return;
    el("btn-win-enabled").classList.toggle("fc-chip-active-magenta", Boolean(wc.enabled));
    el("btn-win-enabled").textContent = wc.enabled ? "Window Mode: ON" : "Window Mode: OFF";
    el("input-win-title").value = wc.title || "FunkinChart Window";
    el("btn-win-titlebar").classList.toggle("fc-chip-active", wc.showTitleBar !== false);
    el("btn-win-titlebar").textContent = wc.showTitleBar !== false ? "Title Bar: ON" : "Title Bar: OFF";
    el("btn-win-border").classList.toggle("fc-chip-active", wc.showBorder !== false);
    el("btn-win-border").textContent = wc.showBorder !== false ? "Border: ON" : "Border: OFF";

    el("input-win-accent").value = wc.accentColor;
    el("input-win-accent-hex").value = wc.accentColor.toUpperCase();
    el("input-win-backdrop").value = wc.backdropColor;
    el("input-win-backdrop-hex").value = wc.backdropColor.toUpperCase();

    el("win-x").value = String(wc.normX);
    el("val-win-x").textContent = Math.round(wc.normX * 100) + "%";
    el("win-y").value = String(wc.normY);
    el("val-win-y").textContent = Math.round(wc.normY * 100) + "%";
    el("win-w").value = String(wc.widthScale);
    el("val-win-w").textContent = Math.round(wc.widthScale * 100) + "%";
    el("win-h").value = String(wc.heightScale);
    el("val-win-h").textContent = Math.round(wc.heightScale * 100) + "%";
    el("win-radius").value = String(wc.cornerRadiusPx);
    el("val-win-radius").textContent = Math.round(wc.cornerRadiusPx) + "px";
    el("win-angle").value = String(wc.angleDeg);
    el("val-win-angle").textContent = Math.round(wc.angleDeg) + " deg";
    el("win-alpha").value = String(wc.alpha);
    el("val-win-alpha").textContent = Math.round(wc.alpha * 100) + "%";
    el("win-bd-alpha").value = String(wc.backdropAlpha);
    el("val-win-bd-alpha").textContent = Math.round(wc.backdropAlpha * 100) + "%";

    document.querySelectorAll("#wallpaper-preset-row .fc-chip").forEach(function (c) {
      c.classList.toggle("fc-chip-active", c.getAttribute("data-wp") === wc.wallpaperPreset);
    });
    document.querySelectorAll("#wallpaper-fit-row .fc-chip").forEach(function (c) {
      c.classList.toggle("fc-chip-active", c.getAttribute("data-wpfit") === wc.wallpaperFit);
    });
    el("input-wp-color").value = wc.wallpaperCustomColor;
    el("input-wp-hex").value = wc.wallpaperCustomColor.toUpperCase();
    el("wallpaper-dim").value = String(wc.wallpaperDim);
    el("val-wp-dim").textContent = Math.round(wc.wallpaperDim * 100) + "%";
    el("btn-clear-wallpaper-img").hidden = !wc.wallpaperImage;
    el("wallpaper-status").textContent = wc.wallpaperImage
      ? ("Image: " + (wc.wallpaperName || "Custom Wallpaper") + " | Fit: " + wc.wallpaperFit)
      : ("Wallpaper: " + wc.wallpaperPreset + (wc.wallpaperPreset === "TRANSPARENT" ? " (Alpha Preserved)" : ""));
  }

  function refreshNoteskinPanel() {
    var nk = state.noteskin;
    el("btn-toggle-skin").textContent = nk.enabled ? "Enabled: ON" : "Enabled: OFF";

    var chips = el("noteskin-preset-chips");
    chips.innerHTML = "";
    FC.NOTESKIN_PRESETS.forEach(function (p) {
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fc-chip" + (nk.preset === p.id ? " fc-chip-active" : "");
      btn.textContent = p.label;
      btn.onclick = function () {
        nk.preset = p.id;
        if (nk.rawXml) {
          try {
            nk.atlas = FC.parseSparrowXml(nk.rawXml, nk.preset);
            showToast("Applied " + p.label + " XML tag matcher");
          } catch (e) {
            showToast(e.message);
          }
        }
        refreshAll();
      };
      chips.appendChild(btn);
    });

    var msg = [];
    msg.push("Spritesheet PNG: " + (nk.sheetName || "Not loaded"));
    msg.push("Sparrow XML: " + (nk.xmlName || "Not loaded"));
    if (nk.atlas) {
      msg.push("Matched Directions: " + nk.atlas.detectedNotes + "/4 Notes, " + nk.atlas.detectedReceptors + "/4 Strums (" + nk.atlas.subTextures.length + " SubTextures)");
    }
    el("noteskin-status").textContent = msg.join(" | ");
    FC.renderNoteskinPreview(el("noteskin-preview-canvas"), nk);

    // Custom Splash diagnostics
    var sp = state.customSplash;
    el("btn-toggle-splash").textContent = sp.enabled ? "Splash Enabled: ON" : "Splash Enabled: OFF";
    var spMsg = [];
    spMsg.push("Splash PNG: " + (sp.sheetName || "Built-in burst"));
    spMsg.push("Splash XML: " + (sp.xmlName ? sp.xmlName + " (" + sp.detectedDirs + "/4 dirs, " + sp.totalFrames + " frames)" : "Not loaded"));
    el("splash-status").textContent = spMsg.join(" | ");
    FC.renderSplashPreview(el("splash-preview-canvas"), sp);

    // Custom Health Icons, Health Bar Size & Icon Bop Editor
    var hud = state.customHud;
    el("btn-clear-opp-icon").hidden = !hud.oppIcon;
    el("btn-clear-opp-win-icon").hidden = !hud.oppWinIcon;
    el("btn-clear-opp-lose-icon").hidden = !hud.oppLoseIcon;
    el("btn-clear-opp-alt-icon").hidden = !hud.oppAltIcon;
    el("btn-clear-bf-icon").hidden = !hud.bfIcon;
    el("btn-clear-bf-win-icon").hidden = !hud.bfWinIcon;
    el("btn-clear-bf-lose-icon").hidden = !hud.bfLoseIcon;
    el("btn-clear-bf-alt-icon").hidden = !hud.bfAltIcon;
    el("hud-icon-status").textContent =
      "Opp: [" + (hud.oppIconName || "Default") + ", Alt: " + (hud.oppAltIconName || "None") +
      "] | BF: [" + (hud.bfIconName || "Default") + ", Alt: " + (hud.bfAltIconName || "None") + "]";

    el("hud-bar-length").value = String(hud.barLengthScale);
    el("val-bar-length").textContent = Math.round(hud.barLengthScale * 100) + "%";
    el("hud-bar-height").value = String(hud.barHeightScale);
    el("val-bar-height").textContent = Math.round(hud.barHeightScale * 100) + "%";
    el("hud-icon-size").value = String(hud.iconSizeScale);
    el("val-icon-size").textContent = Math.round(hud.iconSizeScale * 100) + "%";
    el("hud-bop-strength").value = String(hud.iconBopStrength);
    el("val-bop-strength").textContent = Math.round(hud.iconBopStrength * 100) + "%";
    el("hud-bop-tilt").value = String(hud.iconBopTiltDeg);
    el("val-bop-tilt").textContent = Math.round(hud.iconBopTiltDeg) + " deg";

    document.querySelectorAll("#hud-bop-beats-row .fc-chip").forEach(function (c) {
      c.classList.toggle("fc-chip-active", Number(c.getAttribute("data-beats")) === hud.iconBopBeats);
    });
    document.querySelectorAll("#hud-bop-style-row .fc-chip").forEach(function (c) {
      c.classList.toggle("fc-chip-active", c.getAttribute("data-bopstyle") === hud.iconBopStyle);
    });

    var palRow = el("hud-palette-chips");
    palRow.innerHTML = "";
    HUD_PALETTES.forEach(function (pal) {
      var active = hud.oppBarColor.toUpperCase() === pal.opp.toUpperCase() && hud.bfBarColor.toUpperCase() === pal.bf.toUpperCase();
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fc-chip" + (active ? " fc-chip-active" : "");
      btn.textContent = pal.label;
      btn.onclick = function () {
        hud.oppBarColor = pal.opp;
        hud.bfBarColor = pal.bf;
        refreshAll();
      };
      palRow.appendChild(btn);
    });

    el("input-opp-bar-color").value = hud.oppBarColor;
    el("input-opp-bar-hex").value = hud.oppBarColor.toUpperCase();
    el("input-bf-bar-color").value = hud.bfBarColor;
    el("input-bf-bar-hex").value = hud.bfBarColor.toUpperCase();

    el("input-hud-title").value = hud.customHudTitle || "";
    el("chip-hud-score").classList.toggle("fc-chip-active", hud.showScoreText !== false);
    el("chip-hud-timebar").classList.toggle("fc-chip-active", hud.showTimeBar !== false);
    el("chip-hud-popup").classList.toggle("fc-chip-active", hud.showRatingPopup !== false);

    // Rating & Combo Movement Animation Selector
    var animRow = el("rating-anim-row");
    if (animRow) {
      animRow.innerHTML = "";
      var activeAnim = hud.ratingComboAnim || "CLASSIC_HOP";
      RATING_COMBO_ANIMS.forEach(function (item) {
        var btn = document.createElement("button");
        btn.type = "button";
        btn.className = "fc-chip" + (activeAnim === item.id ? " fc-chip-active" : "");
        btn.textContent = item.label;
        btn.onclick = function () {
          state.customHud.ratingComboAnim = item.id;
          refreshNoteskinPanel();
          renderStage();
        };
        animRow.appendChild(btn);
      });
    }

    // Custom Rating PNGs (incl. Miss) & Score Digit PNGs (0-9)
    var rp = hud.ratingPopup;
    var rNames = rp.ratingPngNames || {};
    var rPngs = rp.ratingPngs || {};
    var dNames = rp.digitPngNames || {};
    var dPngs = rp.digitPngs || {};
    var indRatingCount = 0;
    ["sick", "good", "bad", "shit", "miss"].forEach(function (slot) {
      var loaded = Boolean(rPngs[slot]);
      if (loaded) indRatingCount++;
      el("status-rating-png-" + slot).textContent = rNames[slot] || "Default";
      el("btn-clear-rating-png-" + slot).hidden = !loaded;
    });
    var indDigitCount = 0;
    for (var d = 0; d <= 9; d++) {
      var hasD = Boolean(dPngs[d]);
      if (hasD) indDigitCount++;
      var lbl = el("lbl-digit-" + d);
      lbl.classList.toggle("loaded", hasD);
      lbl.textContent = hasD ? d + " OK" : d + ".png";
    }
    el("btn-clear-digits-all").hidden = indDigitCount === 0;

    el("btn-toggle-rating").textContent = rp.enabled !== false ? "Custom Rating Enabled: ON" : "Custom Rating Enabled: OFF";
    var rpMsg = [];
    rpMsg.push("Individual PNGs: " + indRatingCount + "/5 Ratings, " + indDigitCount + "/10 Score Digits");
    if (rp.sheetName || rp.xmlName) {
      rpMsg.push("Sheet: " + (rp.sheetName || "-") + " / " + (rp.xmlName || "-"));
    }
    el("rating-status").textContent = rpMsg.join(" | ");
    if (FC.renderRatingPreview) FC.renderRatingPreview(el("rating-preview-canvas"), rp);

    // Custom Stats Font UI sync
    var fontScale = hud.statsFontScale != null ? Number(hud.statsFontScale) : 1.0;
    var fontColor = (hud.statsFontColor || "#FFFFFF").toUpperCase();
    var fontPreset = hud.statsFontPreset || "DEFAULT_MONO";
    document.querySelectorAll("#stats-font-preset-row .fc-chip").forEach(function (c) {
      c.classList.toggle("fc-chip-active", !hud.statsFontFamily && c.getAttribute("data-fontpreset") === fontPreset);
    });
    el("hud-font-scale").value = String(fontScale);
    el("val-font-scale").textContent = Math.round(fontScale * 100) + "%";
    el("input-font-color").value = fontColor;
    el("input-font-color-hex").value = fontColor;
    var activeFontLabel = hud.statsFontFamily ? ("Custom: " + (hud.statsFontName || hud.statsFontFamily)) : (fontPreset === "BOLD_SANS" ? "Bold Sans" : (fontPreset === "SERIF_CLASSIC" ? "Classic Serif" : "FNF Mono"));
    el("stats-font-status").textContent = "Font: " + activeFontLabel + " | Scale: " + Math.round(fontScale * 100) + "% | Color: " + fontColor;
    var swatchRow = el("stats-font-swatches");
    swatchRow.innerHTML = "";
    STATS_FONT_COLORS.forEach(function (hex) {
      var sw = document.createElement("button");
      sw.type = "button";
      sw.className = "fc-swatch" + (fontColor === hex ? " active" : "");
      sw.style.background = hex;
      sw.title = hex;
      sw.onclick = function () {
        state.customHud.statsFontColor = hex;
        refreshAll();
      };
      swatchRow.appendChild(sw);
    });

    // Health Drain Editor UI sync
    var hd = hud.healthDrain || (hud.healthDrain = Object.assign({}, DRAIN_PRESETS.STANDARD));
    el("chip-drain-enabled").classList.toggle("fc-chip-active", hd.enabled !== false);
    el("chip-drain-enabled").textContent = hd.enabled !== false ? "Health Drain: ON" : "Health Drain: OFF";
    el("chip-opp-drain-enabled").classList.toggle("fc-chip-active", hd.opponentDrainEnabled !== false);
    el("chip-opp-drain-enabled").textContent = hd.opponentDrainEnabled !== false ? "Opponent Drain: ON" : "Opponent Drain: OFF";
    document.querySelectorAll("#drain-preset-row .fc-chip").forEach(function (c) {
      var pid = c.getAttribute("data-drainpreset");
      var pObj = DRAIN_PRESETS[pid];
      var match = pObj &&
        hd.enabled === pObj.enabled &&
        hd.opponentDrainEnabled === pObj.opponentDrainEnabled &&
        Math.abs(hd.playerGainPerHit - pObj.playerGainPerHit) < 0.002 &&
        Math.abs(hd.opponentDrainPerHit - pObj.opponentDrainPerHit) < 0.002 &&
        Math.abs(hd.missPenalty - pObj.missPenalty) < 0.005;
      c.classList.toggle("fc-chip-active", Boolean(match));
    });
    el("drain-start-hp").value = String(hd.startingHealth);
    el("val-drain-start").textContent = Math.round((hd.startingHealth / 2) * 100) + "%";
    el("drain-player-gain").value = String(hd.playerGainPerHit);
    el("val-drain-gain").textContent = "+" + (hd.playerGainPerHit * 100).toFixed(1) + "%";
    el("drain-hold-gain").value = String(hd.holdGainBonus);
    el("val-drain-hold").textContent = "+" + (hd.holdGainBonus * 100).toFixed(1) + "%";
    el("drain-opp-hit").value = String(hd.opponentDrainPerHit);
    el("val-drain-opp-hit").textContent = "-" + (hd.opponentDrainPerHit * 100).toFixed(1) + "%";
    el("drain-opp-hold").value = String(hd.opponentDrainPerHold);
    el("val-drain-opp-hold").textContent = "-" + (hd.opponentDrainPerHold * 100).toFixed(1) + "%";
    el("drain-opp-floor").value = String(hd.opponentDrainFloor);
    el("val-drain-opp-floor").textContent = Math.round((hd.opponentDrainFloor / 2) * 100) + "% HP";
    el("drain-miss-penalty").value = String(hd.missPenalty);
    el("val-drain-miss").textContent = "-" + Math.round(hd.missPenalty * 100) + "%";

    refreshSkinPackList();
  }

  // --- Custom Skin Pack Collection Helpers ---

  var cachedBuiltInPacks = null;

  function renderArrowTile(ctx, cx, cy, size, color, strokeColor, pixelMode) {
    ctx.save();
    ctx.translate(cx, cy);
    ctx.fillStyle = color;
    ctx.strokeStyle = strokeColor || "#141624";
    ctx.lineWidth = pixelMode ? 4 : 5;
    if (pixelMode) {
      var s = size * 0.42;
      ctx.fillRect(-s, -s, s * 2, s * 2);
      ctx.strokeRect(-s, -s, s * 2, s * 2);
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(-s * 0.45, -s * 0.45, s * 0.9, s * 0.9);
    } else {
      ctx.beginPath();
      ctx.moveTo(0, -size * 0.44);
      ctx.lineTo(size * 0.44, 0);
      ctx.lineTo(size * 0.16, 0);
      ctx.lineTo(size * 0.16, size * 0.42);
      ctx.lineTo(-size * 0.16, size * 0.42);
      ctx.lineTo(-size * 0.16, 0);
      ctx.lineTo(-size * 0.44, 0);
      ctx.closePath();
      ctx.fill();
      ctx.stroke();
    }
    ctx.restore();
  }

  function makeTextBadgeDataUrl(text, colorHex, width, height) {
    var c = document.createElement("canvas");
    c.width = width;
    c.height = height;
    var ctx = c.getContext("2d");
    ctx.font = "900 " + Math.round(height * 0.62) + "px monospace";
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    ctx.lineWidth = 8;
    ctx.strokeStyle = "#080912";
    ctx.strokeText(text, width / 2, height / 2);
    ctx.fillStyle = colorHex;
    ctx.fillText(text, width / 2, height / 2);
    return c.toDataURL("image/png");
  }

  function generateProceduralStarterPack(id, name, palette, pixelMode) {
    var dirs = ["left", "down", "up", "right"];
    var colorNames = ["purple", "blue", "green", "red"];
    var dirNamesUpper = ["LEFT", "DOWN", "UP", "RIGHT"];

    var noteCanvas = document.createElement("canvas");
    noteCanvas.width = 512;
    noteCanvas.height = 512;
    var nCtx = noteCanvas.getContext("2d");
    var xmlParts = ['<?xml version="1.0" encoding="utf-8"?>', '<TextureAtlas imagePath="NOTE_assets.png">'];

    for (var i = 0; i < 4; i++) {
      var col = palette[i];
      var y = i * 128;
      renderArrowTile(nCtx, 64, y + 64, 112, "#2A2D3E", "#98A0B8", pixelMode);
      xmlParts.push('<SubTexture name="arrow' + dirNamesUpper[i] + '0000" x="0" y="' + y + '" width="128" height="128"/>');
      renderArrowTile(nCtx, 192, y + 64, 112, col, "#FFFFFF", pixelMode);
      xmlParts.push('<SubTexture name="' + colorNames[i] + '0000" x="128" y="' + y + '" width="128" height="128"/>');
      renderArrowTile(nCtx, 320, y + 64, 120, "#FFFFFF", col, pixelMode);
      xmlParts.push('<SubTexture name="' + dirs[i] + ' confirm0000" x="256" y="' + y + '" width="128" height="128"/>');
      nCtx.fillStyle = col;
      nCtx.fillRect(404, y + 10, 44, 108);
      xmlParts.push('<SubTexture name="' + colorNames[i] + ' hold piece0000" x="384" y="' + y + '" width="64" height="128"/>');
      nCtx.fillRect(468, y + 10, 44, 90);
      var endName = i === 0 ? "pruple end hold0000" : colorNames[i] + " hold end0000";
      xmlParts.push('<SubTexture name="' + endName + '" x="448" y="' + y + '" width="64" height="128"/>');
    }
    xmlParts.push("</TextureAtlas>");

    var spCanvas = document.createElement("canvas");
    spCanvas.width = 512;
    spCanvas.height = 512;
    var spCtx = spCanvas.getContext("2d");
    var spXml = ['<?xml version="1.0" encoding="utf-8"?>', '<TextureAtlas imagePath="noteSplashes.png">'];
    for (var si = 0; si < 4; si++) {
      var sy = si * 128;
      var sc = palette[si];
      for (var fr = 0; fr < 3; fr++) {
        var sx = fr * 128 + 64;
        var rad = 20 + fr * 16;
        spCtx.save();
        spCtx.globalAlpha = Math.max(0.25, 1 - fr * 0.28);
        spCtx.strokeStyle = sc;
        spCtx.lineWidth = pixelMode ? 6 : 8;
        spCtx.beginPath();
        spCtx.arc(sx, sy + 64, rad, 0, Math.PI * 2);
        spCtx.stroke();
        spCtx.fillStyle = "#FFFFFF";
        spCtx.beginPath();
        spCtx.arc(sx, sy + 64, Math.max(4, 14 - fr * 4), 0, Math.PI * 2);
        spCtx.fill();
        spCtx.restore();
        spXml.push('<SubTexture name="note splash ' + colorNames[si] + ' 1000' + fr + '" x="' + (fr * 128) + '" y="' + sy + '" width="128" height="128"/>');
      }
    }
    spXml.push("</TextureAtlas>");

    var ratingDataUrls = {
      sick: makeTextBadgeDataUrl("SICK!!", palette[1], 240, 96),
      good: makeTextBadgeDataUrl("GOOD!", palette[2], 240, 96),
      bad: makeTextBadgeDataUrl("BAD", "#FFA726", 200, 96),
      shit: makeTextBadgeDataUrl("SHIT", palette[0], 200, 96),
      miss: makeTextBadgeDataUrl("MISS", palette[3], 220, 96)
    };
    var digitDataUrls = {};
    for (var d = 0; d <= 9; d++) {
      digitDataUrls[d] = makeTextBadgeDataUrl(String(d), d % 2 === 0 ? palette[1] : "#FFFFFF", 76, 96);
    }

    return {
      id: id,
      name: name,
      isBuiltIn: true,
      noteskinPreset: "PSYCH",
      noteskinPngDataUrl: noteCanvas.toDataURL("image/png"),
      noteskinXml: xmlParts.join("\n"),
      splashPngDataUrl: spCanvas.toDataURL("image/png"),
      splashXml: spXml.join("\n"),
      ratingPngDataUrls: ratingDataUrls,
      digitPngDataUrls: digitDataUrls
    };
  }

  function getBuiltInPacks() {
    if (!cachedBuiltInPacks) {
      cachedBuiltInPacks = [
        generateProceduralStarterPack("pack_builtin_neon", "2021 Neon Classic", ["#C24B99", "#00FFFF", "#12FA05", "#F9393F"], false),
        generateProceduralStarterPack("pack_builtin_retro", "Pixel Retro Pack", ["#FF55FF", "#55FFFF", "#55FF55", "#FF5555"], true)
      ];
    }
    return cachedBuiltInPacks;
  }

  function readUserSkinPacks() {
    try {
      var raw = localStorage.getItem(STORAGE_PACKS_KEY);
      var parsed = raw ? JSON.parse(raw) : [];
      return Array.isArray(parsed) ? parsed : [];
    } catch (_) {
      return [];
    }
  }

  function writeUserSkinPacks(list) {
    localStorage.setItem(STORAGE_PACKS_KEY, JSON.stringify(list));
  }

  function imgToDataUrl(img) {
    if (!img) return null;
    try {
      var c = document.createElement("canvas");
      c.width = img.naturalWidth || img.width || 128;
      c.height = img.naturalHeight || img.height || 128;
      c.getContext("2d").drawImage(img, 0, 0);
      return c.toDataURL("image/png");
    } catch (_) {
      return null;
    }
  }

  function loadDataUrlImage(dataUrl) {
    return new Promise(function (resolve) {
      if (!dataUrl) { resolve(null); return; }
      var img = new Image();
      img.onload = function () { resolve(img); };
      img.onerror = function () { resolve(null); };
      img.src = dataUrl;
    });
  }

  async function applySkinPack(pack) {
    if (!pack) return;
    if (pack.noteskinPngDataUrl && pack.noteskinXml) {
      var nkImg = await loadDataUrlImage(pack.noteskinPngDataUrl);
      if (nkImg) {
        state.noteskin.image = nkImg;
        state.noteskin.sheetName = pack.name + "_NOTE_assets.png";
        state.noteskin.rawXml = pack.noteskinXml;
        state.noteskin.xmlName = pack.name + "_NOTE_assets.xml";
        state.noteskin.preset = pack.noteskinPreset || "AUTO";
        state.noteskin.atlas = FC.parseSparrowXml(pack.noteskinXml, state.noteskin.preset);
        state.noteskin.enabled = true;
      }
    }
    if (pack.splashPngDataUrl && pack.splashXml) {
      var spImg = await loadDataUrlImage(pack.splashPngDataUrl);
      if (spImg) {
        var parsedSp = FC.parseSplashXml(pack.splashXml);
        state.customSplash.image = spImg;
        state.customSplash.sheetName = pack.name + "_splashes.png";
        state.customSplash.rawXml = pack.splashXml;
        state.customSplash.xmlName = pack.name + "_splashes.xml";
        state.customSplash.byDirection = parsedSp.byDirection;
        state.customSplash.totalFrames = parsedSp.totalFrames;
        state.customSplash.detectedDirs = parsedSp.detectedDirs;
        state.customSplash.enabled = true;
      }
    }
    var rp = state.customHud.ratingPopup;
    if (pack.ratingSheetDataUrl && pack.ratingXml) {
      var rImg = await loadDataUrlImage(pack.ratingSheetDataUrl);
      if (rImg) {
        var parsedR = FC.parseRatingPopupXml(pack.ratingXml);
        rp.image = rImg;
        rp.sheetName = pack.name + "_ratings.png";
        rp.rawXml = pack.ratingXml;
        rp.xmlName = pack.name + "_ratings.xml";
        rp.sick = parsedR.sick;
        rp.good = parsedR.good;
        rp.bad = parsedR.bad;
        rp.shit = parsedR.shit;
        rp.miss = parsedR.miss || [];
        rp.digits = parsedR.digits;
        rp.detectedRatings = parsedR.detectedRatings;
        rp.detectedDigits = parsedR.detectedDigits;
        rp.totalFrames = parsedR.totalFrames;
        rp.enabled = true;
        state.customHud.showRatingPopup = true;
      }
    }
    if (pack.ratingPngDataUrls) {
      rp.ratingPngs = {};
      rp.ratingPngNames = {};
      var rKeys = ["sick", "good", "bad", "shit", "miss"];
      for (var rk = 0; rk < rKeys.length; rk++) {
        var slot = rKeys[rk];
        if (pack.ratingPngDataUrls[slot]) {
          var slotImg = await loadDataUrlImage(pack.ratingPngDataUrls[slot]);
          if (slotImg) {
            rp.ratingPngs[slot] = slotImg;
            rp.ratingPngNames[slot] = slot + ".png";
            rp.enabled = true;
            state.customHud.showRatingPopup = true;
          }
        }
      }
    }
    if (pack.digitPngDataUrls) {
      rp.digitPngs = {};
      rp.digitPngNames = {};
      for (var d = 0; d <= 9; d++) {
        if (pack.digitPngDataUrls[d]) {
          var dImg = await loadDataUrlImage(pack.digitPngDataUrls[d]);
          if (dImg) {
            rp.digitPngs[d] = dImg;
            rp.digitPngNames[d] = d + ".png";
          }
        }
      }
    }
    state.activeSkinPackId = pack.id;
    refreshAll();
    showToast("Applied skin pack: " + pack.name);
  }

  function refreshSkinPackList() {
    var listEl = el("skin-pack-list");
    if (!listEl) return;
    var allPacks = getBuiltInPacks().concat(readUserSkinPacks());
    el("skin-pack-status").textContent = allPacks.length + " skin pack(s) available" + (state.activeSkinPackId ? " | Active pack selected" : "");
    listEl.innerHTML = "";
    allPacks.forEach(function (pack) {
      var card = document.createElement("div");
      card.className = "fc-pack-card" + (state.activeSkinPackId === pack.id ? " active" : "");

      var head = document.createElement("div");
      head.className = "fc-pack-head";
      var nameSpan = document.createElement("span");
      nameSpan.className = "fc-pack-name";
      nameSpan.textContent = pack.name + (pack.isBuiltIn ? " (Built-In)" : "");
      head.appendChild(nameSpan);

      var actions = document.createElement("div");
      actions.className = "fc-btn-group";
      var applyBtn = document.createElement("button");
      applyBtn.type = "button";
      applyBtn.className = "fc-btn-sm " + (state.activeSkinPackId === pack.id ? "fc-btn-cyan" : "fc-btn-outline");
      applyBtn.textContent = state.activeSkinPackId === pack.id ? "Applied" : "Apply";
      applyBtn.onclick = function () { applySkinPack(pack); };
      actions.appendChild(applyBtn);

      if (!pack.isBuiltIn) {
        var delBtn = document.createElement("button");
        delBtn.type = "button";
        delBtn.className = "fc-btn-xs fc-btn-danger";
        delBtn.textContent = "Delete";
        delBtn.onclick = function () {
          var next = readUserSkinPacks().filter(function (p) { return p.id !== pack.id; });
          writeUserSkinPacks(next);
          if (state.activeSkinPackId === pack.id) state.activeSkinPackId = null;
          refreshSkinPackList();
          showToast("Deleted skin pack: " + pack.name);
        };
        actions.appendChild(delBtn);
      }
      head.appendChild(actions);
      card.appendChild(head);

      var badges = document.createElement("div");
      badges.className = "fc-pack-badges";
      if (pack.noteskinPngDataUrl && pack.noteskinXml) badges.innerHTML += '<span class="fc-pack-badge">Noteskin</span>';
      if (pack.splashPngDataUrl && pack.splashXml) badges.innerHTML += '<span class="fc-pack-badge">Splash</span>';
      if (pack.ratingSheetDataUrl || (pack.ratingPngDataUrls && Object.keys(pack.ratingPngDataUrls).length)) {
        badges.innerHTML += '<span class="fc-pack-badge">Rating Popup</span>';
      }
      if (pack.digitPngDataUrls && Object.keys(pack.digitPngDataUrls).length) {
        badges.innerHTML += '<span class="fc-pack-badge">0-9 Digits</span>';
      }
      card.appendChild(badges);
      listEl.appendChild(card);
    });
  }

  function saveCurrentAssetsAsPack() {
    var nameInput = el("input-pack-name");
    var packName = (nameInput.value || "").trim() || ("Custom Pack " + (readUserSkinPacks().length + 1));
    var rp = state.customHud.ratingPopup;
    var hasNoteskin = Boolean(state.noteskin.image && state.noteskin.rawXml);
    var hasSplash = Boolean(state.customSplash.image && state.customSplash.rawXml);
    var rPngUrls = {};
    ["sick", "good", "bad", "shit", "miss"].forEach(function (k) {
      if (rp.ratingPngs && rp.ratingPngs[k]) rPngUrls[k] = imgToDataUrl(rp.ratingPngs[k]);
    });
    var dPngUrls = {};
    for (var d = 0; d <= 9; d++) {
      if (rp.digitPngs && rp.digitPngs[d]) dPngUrls[d] = imgToDataUrl(rp.digitPngs[d]);
    }
    var hasRatings = Boolean(rp.image && rp.rawXml) || Object.keys(rPngUrls).length > 0;
    var hasDigits = Object.keys(dPngUrls).length > 0;
    if (!hasNoteskin && !hasSplash && !hasRatings && !hasDigits) {
      showToast("Load a noteskin, splash, rating popup, or score digits before saving a pack.");
      return;
    }
    var pack = {
      id: "pack_" + Date.now().toString(36),
      name: packName,
      isBuiltIn: false,
      noteskinPreset: state.noteskin.preset || "AUTO",
      noteskinPngDataUrl: hasNoteskin ? imgToDataUrl(state.noteskin.image) : null,
      noteskinXml: hasNoteskin ? state.noteskin.rawXml : null,
      splashPngDataUrl: hasSplash ? imgToDataUrl(state.customSplash.image) : null,
      splashXml: hasSplash ? state.customSplash.rawXml : null,
      ratingSheetDataUrl: (rp.image && rp.rawXml) ? imgToDataUrl(rp.image) : null,
      ratingXml: (rp.image && rp.rawXml) ? rp.rawXml : null,
      ratingPngDataUrls: rPngUrls,
      digitPngDataUrls: dPngUrls
    };
    try {
      var list = readUserSkinPacks();
      list.unshift(pack);
      writeUserSkinPacks(list);
      state.activeSkinPackId = pack.id;
      nameInput.value = "";
      refreshSkinPackList();
      showToast("Saved skin pack '" + packName + "' to collection");
    } catch (err) {
      showToast("Could not save pack (browser storage quota exceeded for huge PNGs).");
    }
  }

  // --- Secret Access Code Account System (No Email / No Password) ---

  function generateSecretAccessCode() {
    var alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    var rnd = new Uint8Array(12);
    if (window.crypto && window.crypto.getRandomValues) {
      window.crypto.getRandomValues(rnd);
    } else {
      for (var r = 0; r < 12; r++) rnd[r] = Math.floor(Math.random() * 256);
    }
    var seg = function (offset) {
      var out = "";
      for (var i = 0; i < 4; i++) out += alphabet[rnd[offset + i] % alphabet.length];
      return out;
    };
    return "FC-" + seg(0) + "-" + seg(4) + "-" + seg(8);
  }

  function normalizeAccessCode(raw) {
    return String(raw || "").trim().toUpperCase().replace(/\s+/g, "");
  }

  async function hashAccessCodeHex(rawCode) {
    var clean = normalizeAccessCode(rawCode);
    if (window.crypto && window.crypto.subtle && window.TextEncoder) {
      try {
        var buf = await window.crypto.subtle.digest("SHA-256", new TextEncoder().encode(clean));
        return Array.from(new Uint8Array(buf)).map(function (b) { return b.toString(16).padStart(2, "0"); }).join("");
      } catch (_) {}
    }
    // Deterministic fallback hash when loaded over plain file:// without crypto.subtle
    var h1 = 0x811c9dc5;
    var h2 = 0xdeadbeef;
    for (var i = 0; i < clean.length; i++) {
      var ch = clean.charCodeAt(i);
      h1 ^= ch;
      h1 = Math.imul(h1, 0x01000193) >>> 0;
      h2 ^= (ch + i * 31);
      h2 = Math.imul(h2, 0x85ebca6b) >>> 0;
    }
    return ("00000000" + h1.toString(16)).slice(-8) + ("00000000" + h2.toString(16)).slice(-8);
  }

  function readAccountsMap() {
    try {
      var raw = localStorage.getItem(STORAGE_ACCOUNTS_KEY);
      return raw ? JSON.parse(raw) : {};
    } catch (_) {
      return {};
    }
  }

  function serializeWorkspaceSnapshot() {
    var hud = state.customHud;
    return {
      savedAt: Date.now(),
      chart: JSON.parse(JSON.stringify(state.chart)),
      modchartEvents: JSON.parse(JSON.stringify(state.modchartEvents)),
      downscroll: state.downscroll,
      middlescroll: state.middlescroll,
      showHealthBar: state.showHealthBar,
      showSplashes: state.showSplashes,
      activeSkinPackId: state.activeSkinPackId,
      hudConfig: {
        oppBarColor: hud.oppBarColor,
        bfBarColor: hud.bfBarColor,
        barLengthScale: hud.barLengthScale,
        barHeightScale: hud.barHeightScale,
        iconSizeScale: hud.iconSizeScale,
        iconBopStrength: hud.iconBopStrength,
        iconBopBeats: hud.iconBopBeats,
        iconBopTiltDeg: hud.iconBopTiltDeg,
        iconBopStyle: hud.iconBopStyle,
        showScoreText: hud.showScoreText,
        showTimeBar: hud.showTimeBar,
        showRatingPopup: hud.showRatingPopup,
        customHudTitle: hud.customHudTitle,
        healthDrain: Object.assign({}, hud.healthDrain),
        statsFontPreset: hud.statsFontPreset,
        statsFontName: hud.statsFontName,
        statsFontScale: hud.statsFontScale,
        statsFontColor: hud.statsFontColor,
        ratingComboAnim: hud.ratingComboAnim || "CLASSIC_HOP"
      },
      windowConfig: {
        enabled: state.windowConfig.enabled,
        title: state.windowConfig.title,
        normX: state.windowConfig.normX,
        normY: state.windowConfig.normY,
        widthScale: state.windowConfig.widthScale,
        heightScale: state.windowConfig.heightScale,
        cornerRadiusPx: state.windowConfig.cornerRadiusPx,
        angleDeg: state.windowConfig.angleDeg,
        alpha: state.windowConfig.alpha,
        backdropAlpha: state.windowConfig.backdropAlpha,
        showTitleBar: state.windowConfig.showTitleBar,
        showBorder: state.windowConfig.showBorder,
        accentColor: state.windowConfig.accentColor,
        backdropColor: state.windowConfig.backdropColor,
        wallpaperPreset: state.windowConfig.wallpaperPreset,
        wallpaperCustomColor: state.windowConfig.wallpaperCustomColor,
        wallpaperFit: state.windowConfig.wallpaperFit,
        wallpaperDim: state.windowConfig.wallpaperDim
      }
    };
  }

  async function applyWorkspaceSnapshot(snap) {
    if (!snap || !snap.chart) return;
    state.isPlaying = false;
    state.chart = FC.makeChartHelpers(JSON.parse(JSON.stringify(snap.chart)));
    if (!Array.isArray(state.chart.events)) state.chart.events = [];
    state.modchartEvents = JSON.parse(JSON.stringify(snap.modchartEvents || [])).map(normalizeModEvent);
    state.selectedModId = state.modchartEvents.length ? state.modchartEvents[0].id : null;
    state.selectedSongEventId = state.chart.events.length ? state.chart.events[0].id : null;
    state.selectedSectionIndex = 0;
    state.selectedNoteId = null;
    state.currentTimeMs = 0;
    if (snap.downscroll != null) state.downscroll = Boolean(snap.downscroll);
    if (snap.middlescroll != null) state.middlescroll = Boolean(snap.middlescroll);
    if (snap.showHealthBar != null) state.showHealthBar = Boolean(snap.showHealthBar);
    if (snap.showSplashes != null) state.showSplashes = Boolean(snap.showSplashes);

    if (snap.hudConfig) {
      var hc = snap.hudConfig;
      Object.assign(state.customHud, {
        oppBarColor: hc.oppBarColor || "#AF66CE",
        bfBarColor: hc.bfBarColor || "#31B0D1",
        barLengthScale: hc.barLengthScale != null ? hc.barLengthScale : 1.0,
        barHeightScale: hc.barHeightScale != null ? hc.barHeightScale : 1.0,
        iconSizeScale: hc.iconSizeScale != null ? hc.iconSizeScale : 1.0,
        iconBopStrength: hc.iconBopStrength != null ? hc.iconBopStrength : 0.16,
        iconBopBeats: hc.iconBopBeats != null ? hc.iconBopBeats : 1,
        iconBopTiltDeg: hc.iconBopTiltDeg != null ? hc.iconBopTiltDeg : 8,
        iconBopStyle: hc.iconBopStyle || "CLASSIC",
        showScoreText: hc.showScoreText !== false,
        showTimeBar: hc.showTimeBar !== false,
        showRatingPopup: hc.showRatingPopup !== false,
        customHudTitle: hc.customHudTitle || "",
        healthDrain: Object.assign({}, DRAIN_PRESETS.STANDARD, hc.healthDrain || {}),
        statsFontPreset: hc.statsFontPreset || "DEFAULT_MONO",
        statsFontName: hc.statsFontName || null,
        statsFontFamily: null,
        statsFontScale: hc.statsFontScale != null ? hc.statsFontScale : 1.0,
        statsFontColor: hc.statsFontColor || "#FFFFFF",
        ratingComboAnim: hc.ratingComboAnim || "CLASSIC_HOP"
      });
    }
    if (snap.windowConfig) {
      Object.assign(state.windowConfig, snap.windowConfig);
    }
    if (snap.activeSkinPackId) {
      var matchingPack = getBuiltInPacks().concat(readUserSkinPacks()).find(function (p) { return p.id === snap.activeSkinPackId; });
      if (matchingPack) {
        await applySkinPack(matchingPack);
        return;
      }
    }
    refreshAll();
  }

  function remainingCodeCooldownMs() {
    try {
      var raw = Number(localStorage.getItem(STORAGE_CODE_GEN_TS_KEY) || "0");
      if (!raw || isNaN(raw)) return 0;
      var rem = raw + CODE_GEN_COOLDOWN_MS - Date.now();
      return rem > 0 ? rem : 0;
    } catch (_) {
      return 0;
    }
  }

  function formatCooldown(ms) {
    if (ms <= 0) return "Ready";
    var totalMinutes = Math.ceil(ms / 60000);
    var days = Math.floor(totalMinutes / (24 * 60));
    var hours = Math.floor((totalMinutes % (24 * 60)) / 60);
    var mins = totalMinutes % 60;
    if (days > 0) return days + "d " + hours + "h " + mins + "m";
    if (hours > 0) return hours + "h " + mins + "m";
    return mins + "m";
  }

  function refreshAccountModalUi() {
    var code = state.activeAccessCode;
    el("active-code-display").textContent = code || "Guest Mode (No code linked)";
    el("btn-copy-code").hidden = !code;
    el("btn-save-cloud").hidden = !code;
    el("btn-open-account").textContent = code ? ("Code: " + code.slice(-4)) : "Guest";

    var rem = remainingCodeCooldownMs();
    var signupBtn = el("btn-signup-code");
    var cooldownBox = el("account-cooldown-note");
    if (rem > 0) {
      var txt = formatCooldown(rem);
      signupBtn.disabled = true;
      signupBtn.textContent = "Cooldown: " + txt;
      if (cooldownBox) cooldownBox.textContent = "Random code limit: 1 code every 3 days. Next code available in " + txt + ". Log in with an existing code or save anytime.";
    } else {
      signupBtn.disabled = false;
      signupBtn.textContent = "Sign Up: Generate Random Code";
      if (cooldownBox) cooldownBox.textContent = "Random code cooldown: Ready to generate (1 new random code per 3 days).";
    }
  }

  function refreshExportEngineChips() {
    var row = el("export-engine-chips");
    row.innerHTML = "";
    FC.ENGINES.forEach(function (eng) {
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fc-chip" + (state.exportTargetEngine === eng.id ? " fc-chip-active" : "");
      btn.textContent = eng.shortLabel;
      btn.onclick = function () {
        state.exportTargetEngine = eng.id;
        refreshExportEngineChips();
      };
      row.appendChild(btn);
    });
    el("btn-export-vslice-meta").hidden = state.exportTargetEngine !== "V_SLICE";
  }

  function tickPlayback(now) {
    if (!state.isPlaying) {
      rafId = null;
      return;
    }
    if (!lastFrameTs) lastFrameTs = now;
    var dt = now - lastFrameTs;
    lastFrameTs = now;

    if (state.audioEl && !state.audioEl.paused) {
      state.currentTimeMs = state.audioEl.currentTime * 1000;
    } else {
      state.currentTimeMs += dt;
    }

    var totalMs = state.chart.totalDurationMs();
    if (state.currentTimeMs >= totalMs) {
      state.currentTimeMs = 0;
      if (state.audioEl) state.audioEl.currentTime = 0;
      state.lastBeatIndex = -1;
    }

    var step = Math.floor(state.chart.timeToStep(state.currentTimeMs));
    var beat = Math.floor(step / 4);
    if (state.metronomeEnabled && !state.audioEl && beat !== state.lastBeatIndex) {
      state.lastBeatIndex = beat;
      playBeatClick(beat % 4 === 0);
    }

    var targetSec = state.chart.sectionIndexAtTime(state.currentTimeMs);
    if (targetSec !== state.selectedSectionIndex) {
      state.selectedSectionIndex = targetSec;
      refreshSectionPanel();
    }

    el("playback-scrubber").value = String(Math.round(state.currentTimeMs));
    updateTransportText();
    renderStage();
    renderGridCanvas();
    rafId = requestAnimationFrame(tickPlayback);
  }

  function togglePlayPause() {
    state.isPlaying = !state.isPlaying;
    if (state.isPlaying) {
      lastFrameTs = 0;
      if (state.audioEl) {
        state.audioEl.currentTime = state.currentTimeMs / 1000;
        state.audioEl.play().catch(function () {});
      }
      rafId = requestAnimationFrame(tickPlayback);
    } else {
      if (state.audioEl) state.audioEl.pause();
    }
    updateTransportText();
  }

  function stopPlayback() {
    state.isPlaying = false;
    state.currentTimeMs = 0;
    state.lastBeatIndex = -1;
    if (state.audioEl) {
      state.audioEl.pause();
      state.audioEl.currentTime = 0;
    }
    refreshAll();
  }

  async function runExportVideo() {
    if (state.exportSignal) return;
    var resParts = el("export-resolution").value.split("x");
    var width = parseInt(resParts[0], 10);
    var height = parseInt(resParts[1], 10);
    var fps = parseInt(el("export-fps").value, 10);
    var range = el("export-range").value;

    var startMs = 0;
    var endMs = state.chart.totalDurationMs();
    if (range === "SECTION") {
      var starts = state.chart.sectionStartTimesMs();
      var sec = state.chart.sections[state.selectedSectionIndex];
      var secBpm = sec.changeBpm ? sec.bpm : state.chart.bpm;
      var steps = sec.sectionBeats > 0 ? Math.round(sec.sectionBeats * 4) : (sec.lengthInSteps || 16);
      startMs = starts[state.selectedSectionIndex] || 0;
      endMs = startMs + steps * FC.stepCrochetMs(secBpm);
    }

    var signal = { cancelled: false };
    state.exportSignal = signal;
    el("export-progress-box").hidden = false;
    el("btn-cancel-export").hidden = false;
    el("btn-download-video").disabled = true;

    function onProgress(done, total, label) {
      var pct = Math.min(100, Math.round((done / Math.max(1, total)) * 100));
      el("export-progress-fill").style.width = pct + "%";
      el("export-progress-label").textContent = label + " (" + pct + "%)";
    }

    var baseName = safeFilename(state.chart.songName);
    var commonOpts = {
      chart: state.chart,
      modchartEvents: state.modchartEvents,
      noteskin: state.noteskin,
      customSplash: state.customSplash,
      customHud: state.customHud,
      windowConfig: state.windowConfig,
      mp4BgColor: effectiveMp4BgColor(),
      width: width,
      height: height,
      fps: fps,
      startMs: startMs,
      endMs: endMs,
      downscroll: state.downscroll,
      middlescroll: state.middlescroll,
      showHealthBar: state.showHealthBar,
      showSplashes: state.showSplashes,
      showOpponent: state.showOpponent,
      showPlayer: state.showPlayer,
      signal: signal,
      onProgress: onProgress
    };

    try {
      if (state.exportFormat === "WEBM_ALPHA" || state.exportFormat === "BOTH") {
        await FC.exportWebmAlpha(Object.assign({}, commonOpts, { filename: baseName + "_alpha.webm" }));
      }
      if (state.exportFormat === "MOV_ALPHA" && !signal.cancelled) {
        await FC.exportMovAlpha(Object.assign({}, commonOpts, { filename: baseName + "_alpha.mov" }));
      }
      if (state.exportFormat === "GIF_ALPHA" && !signal.cancelled) {
        await FC.exportGifAlpha(Object.assign({}, commonOpts, { filename: baseName + "_alpha.gif" }));
      }
      if (state.exportFormat === "WEBP_ALPHA" && !signal.cancelled) {
        await FC.exportWebpAlpha(Object.assign({}, commonOpts, { filename: baseName + "_alpha.webp" }));
      }
      if (state.exportFormat === "MP4" && !signal.cancelled) {
        await FC.exportMp4Video(Object.assign({}, commonOpts, { filename: baseName + ".mp4" }));
      }
      if ((state.exportFormat === "PNG_ZIP" || state.exportFormat === "BOTH") && !signal.cancelled) {
        await FC.exportPngSequenceZip(Object.assign({}, commonOpts, { filename: baseName + "_frames.zip" }));
      }
      showToast("Video export complete");
    } catch (err) {
      showToast(err.message || "Export aborted");
    } finally {
      state.exportSignal = null;
      el("export-progress-box").hidden = true;
      el("btn-cancel-export").hidden = true;
      el("btn-download-video").disabled = false;
    }
  }

  function loadImageFile(file, onLoaded, onError) {
    var url = URL.createObjectURL(file);
    var img = new Image();
    img.onload = function () { onLoaded(img); };
    img.onerror = onError;
    img.src = url;
  }

  function wireUi() {
    document.querySelectorAll(".fc-tab").forEach(function (tabBtn) {
      tabBtn.onclick = function () {
        var name = tabBtn.getAttribute("data-tab");
        state.activeTab = name;
        document.querySelectorAll(".fc-tab").forEach(function (b) { b.classList.remove("active"); });
        document.querySelectorAll(".fc-panel").forEach(function (p) { p.classList.remove("active"); });
        tabBtn.classList.add("active");
        el("panel-" + name).classList.add("active");
        renderStage();
      };
    });

    el("btn-top-export").onclick = function () {
      document.querySelector('.fc-tab[data-tab="export"]').click();
    };

    el("btn-play-pause").onclick = togglePlayPause;
    el("btn-stop").onclick = stopPlayback;
    el("playback-scrubber").oninput = function (e) {
      state.currentTimeMs = Number(e.target.value);
      if (state.audioEl) state.audioEl.currentTime = state.currentTimeMs / 1000;
      refreshAll();
    };
    el("chip-downscroll").onclick = function () { state.downscroll = !state.downscroll; refreshAll(); };
    el("chip-middlescroll").onclick = function () { state.middlescroll = !state.middlescroll; refreshAll(); };
    el("chip-healthbar").onclick = function () { state.showHealthBar = !state.showHealthBar; refreshAll(); };
    el("chip-splashes").onclick = function () { state.showSplashes = !state.showSplashes; refreshAll(); };
    el("chip-alpha-grid").onclick = function () { state.showAlphaGrid = !state.showAlphaGrid; refreshAll(); };

    window.addEventListener("keydown", function (e) {
      if (e.code === "Space" && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
        e.preventDefault();
        togglePlayPause();
      }
    });

    el("input-import-json").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      file.text().then(function (txt) {
        try {
          state.lastImportedRawJson = txt;
          state.chart = FC.parseChart(txt, null, state.vSliceMetadata);
          if (!Array.isArray(state.chart.events)) state.chart.events = [];
          state.selectedSongEventId = state.chart.events.length ? state.chart.events[0].id : null;
          state.exportTargetEngine = state.chart.sourceEngine;
          state.selectedSectionIndex = 0;
          state.selectedNoteId = null;
          state.currentTimeMs = 0;
          refreshAll();
          showToast("Imported " + FC.engineMeta(state.chart.sourceEngine).label + " chart: " + state.chart.songName);
        } catch (err) {
          showToast("Import error: " + err.message);
        }
      });
      e.target.value = "";
    };

    el("btn-prev-sec").onclick = function () {
      state.selectedSectionIndex = Math.max(0, state.selectedSectionIndex - 1);
      state.currentTimeMs = state.chart.sectionStartTimesMs()[state.selectedSectionIndex] || 0;
      refreshAll();
    };
    el("btn-next-sec").onclick = function () {
      state.selectedSectionIndex = Math.min(state.chart.sections.length - 1, state.selectedSectionIndex + 1);
      state.currentTimeMs = state.chart.sectionStartTimesMs()[state.selectedSectionIndex] || 0;
      refreshAll();
    };
    function appendNewSection() {
      var prev = state.chart.sections[state.chart.sections.length - 1];
      state.chart.sections.push({
        index: state.chart.sections.length,
        sectionBeats: 4,
        lengthInSteps: 16,
        mustHitSection: prev ? !prev.mustHitSection : true,
        changeBpm: false,
        bpm: state.chart.bpm,
        altAnim: false,
        notes: []
      });
      state.selectedSectionIndex = state.chart.sections.length - 1;
      refreshAll();
    }
    el("btn-add-sec-grid").onclick = appendNewSection;
    el("btn-add-sec").onclick = appendNewSection;

    document.querySelectorAll("#note-type-chips .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        document.querySelectorAll("#note-type-chips .fc-chip").forEach(function (c) { c.classList.remove("fc-chip-active"); });
        chip.classList.add("fc-chip-active");
        state.activeNoteType = chip.getAttribute("data-notetype") || "";
      };
    });

    el("chart-grid-canvas").onclick = function (e) {
      var canvas = e.target;
      var rect = canvas.getBoundingClientRect();
      var relX = ((e.clientX - rect.left) / rect.width) * canvas.width;
      var relY = ((e.clientY - rect.top) / rect.height) * canvas.height;
      var lane = Math.max(0, Math.min(7, Math.floor(relX / (canvas.width / 8))));
      var rowH = 34;
      var stepRow = Math.max(0, Math.floor(relY / rowH));

      var sec = state.chart.sections[state.selectedSectionIndex];
      var starts = state.chart.sectionStartTimesMs();
      var secStart = starts[state.selectedSectionIndex] || 0;
      var stepMs = FC.stepCrochetMs(sec.changeBpm ? sec.bpm : state.chart.bpm);
      var targetTime = secStart + stepRow * stepMs;

      var existingIdx = sec.notes.findIndex(function (n) {
        return n.lane === lane && Math.abs(n.strumTimeMs - targetTime) < stepMs * 0.45;
      });
      if (existingIdx >= 0) {
        var existing = sec.notes[existingIdx];
        if (state.selectedNoteId === existing.id) {
          sec.notes.splice(existingIdx, 1);
          state.selectedNoteId = null;
        } else {
          state.selectedNoteId = existing.id;
        }
      } else {
        var newNote = {
          id: FC.nextId(),
          strumTimeMs: targetTime,
          lane: lane,
          sustainLengthMs: 0,
          noteType: state.activeNoteType
        };
        sec.notes.push(newNote);
        state.selectedNoteId = newNote.id;
      }
      refreshAll();
    };

    el("btn-sus-plus").onclick = function () {
      var found = findSelectedNote();
      if (!found) return;
      var stepMs = FC.stepCrochetMs(found.section.changeBpm ? found.section.bpm : state.chart.bpm);
      found.note.sustainLengthMs = Math.max(0, (found.note.sustainLengthMs || 0) + stepMs);
      refreshAll();
    };
    el("btn-sus-minus").onclick = function () {
      var found = findSelectedNote();
      if (!found) return;
      var stepMs = FC.stepCrochetMs(found.section.changeBpm ? found.section.bpm : state.chart.bpm);
      found.note.sustainLengthMs = Math.max(0, (found.note.sustainLengthMs || 0) - stepMs);
      refreshAll();
    };
    el("btn-del-note").onclick = function () {
      var found = findSelectedNote();
      if (!found) return;
      found.section.notes.splice(found.index, 1);
      state.selectedNoteId = null;
      refreshAll();
    };

    var presetRow = el("mod-preset-row");
    FC.MOD_PRESETS.forEach(function (name) {
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fc-chip";
      btn.textContent = "+ " + name;
      btn.onclick = function () {
        var curStep = Math.floor(state.chart.timeToStep(state.currentTimeMs));
        var ev = normalizeModEvent(FC.createPresetEvent(name, curStep));
        state.modchartEvents.push(ev);
        state.selectedModId = ev.id;
        refreshAll();
      };
      presetRow.appendChild(btn);
    });

    el("btn-add-blank-mod").onclick = function () {
      var curStep = Math.floor(state.chart.timeToStep(state.currentTimeMs));
      var ev = normalizeModEvent(FC.createPresetEvent("Strum Mod", curStep));
      ev.name = "Custom Mod";
      state.modchartEvents.push(ev);
      state.selectedModId = ev.id;
      refreshAll();
    };
    el("btn-delete-mod").onclick = function () {
      state.modchartEvents = state.modchartEvents.filter(function (e) { return e.id !== state.selectedModId; });
      state.selectedModId = state.modchartEvents.length ? state.modchartEvents[0].id : null;
      refreshAll();
    };

    function updateSelectedMod(fn) {
      var ev = state.modchartEvents.find(function (e) { return e.id === state.selectedModId; });
      if (!ev) return;
      fn(ev);
      renderStage();
      el("hud-counts").textContent = "Notes: " + state.chart.allNotesSorted().length + " | Mods: " + state.modchartEvents.length + " | Ev: " + state.chart.events.length;
    }

    el("mod-name").oninput = function (e) { updateSelectedMod(function (ev) { ev.name = e.target.value; refreshModchartPanel(); }); };
    el("mod-target").onchange = function (e) { updateSelectedMod(function (ev) { ev.target = e.target.value; ev.targetLanes = []; refreshModchartPanel(); }); };
    el("mod-start-step").oninput = function (e) {
      var parsed = parseFloat(e.target.value);
      if (!isNaN(parsed)) updateSelectedMod(function (ev) { ev.startStep = parsed; });
    };
    el("mod-end-step").oninput = function (e) {
      var parsed = parseFloat(e.target.value);
      if (!isNaN(parsed)) updateSelectedMod(function (ev) { ev.endStep = parsed; });
    };
    el("mod-easing").onchange = function (e) { updateSelectedMod(function (ev) { ev.easing = e.target.value; }); };
    el("mod-behavior").onchange = function (e) { updateSelectedMod(function (ev) { ev.behavior = e.target.value; refreshModchartPanel(); }); };
    el("mod-scroll-mode").onchange = function (e) { updateSelectedMod(function (ev) { ev.scrollMode = e.target.value; refreshModchartPanel(); }); };
    el("mod-middlescroll-mode").onchange = function (e) { updateSelectedMod(function (ev) { ev.middlescrollMode = e.target.value; refreshModchartPanel(); }); };

    el("btn-mod-mutual-mirror").onclick = function () {
      updateSelectedMod(function (ev) {
        ev.mutualMirror = !ev.mutualMirror;
        refreshModchartPanel();
      });
    };
    el("btn-mod-center").onclick = function () {
      updateSelectedMod(function (ev) {
        ev.offsetX = 0;
        ev.offsetY = 0;
        refreshModchartPanel();
      });
    };
    el("btn-mod-swap-sides").onclick = function () {
      updateSelectedMod(function (ev) {
        ev.mutualMirror = true;
        ev.target = "ALL";
        ev.targetLanes = [0, 1, 2, 3, 4, 5, 6, 7];
        ev.offsetX = 576;
        ev.offsetY = 0;
        refreshModchartPanel();
      });
    };

    (function wireMutualPad() {
      var pad = el("mutual-pad-canvas");
      var dragging = false;
      function applyPadPointer(clientX, clientY) {
        var rect = pad.getBoundingClientRect();
        var nx = ((clientX - rect.left) / Math.max(1, rect.width) - 0.5) / 0.44;
        var ny = ((clientY - rect.top) / Math.max(1, rect.height) - 0.5) / 0.42;
        var newX = Math.round(nx * 420);
        var newY = Math.round(ny * 420);
        updateSelectedMod(function (ev) {
          ev.offsetX = newX;
          ev.offsetY = newY;
          if (el("num-offsetX")) el("num-offsetX").value = String(newX);
          if (el("num-offsetY")) el("num-offsetY").value = String(newY);
          if (el("mod-offsetX")) el("mod-offsetX").value = String(Math.max(-640, Math.min(640, newX)));
          if (el("mod-offsetY")) el("mod-offsetY").value = String(Math.max(-640, Math.min(640, newY)));
          renderMutualPad(ev);
        });
      }
      pad.addEventListener("pointerdown", function (e) {
        dragging = true;
        pad.setPointerCapture(e.pointerId);
        applyPadPointer(e.clientX, e.clientY);
      });
      pad.addEventListener("pointermove", function (e) {
        if (!dragging) return;
        applyPadPointer(e.clientX, e.clientY);
      });
      pad.addEventListener("pointerup", function () { dragging = false; });
      pad.addEventListener("pointercancel", function () { dragging = false; });
    })();

    [
      "offsetX", "offsetY", "waveAmpX", "waveAmpY", "waveSpeed", "drunkAmp",
      "angleDeg", "scaleX", "scaleY", "alpha", "noteAlpha",
      "winOffsetX", "winOffsetY", "winWidthScale", "winHeightScale", "winAngleDeg", "winAlpha"
    ].forEach(function (k) {
      var sliderEl = el("mod-" + k);
      var numEl = el("num-" + k);
      function applyModNumeric(v, fromSlider) {
        if (isNaN(v)) return;
        updateSelectedMod(function (ev) {
          ev[k] = v;
          if (fromSlider && numEl) {
            numEl.value = (k === "scaleX" || k === "scaleY" || k === "alpha" || k === "noteAlpha" || k === "winWidthScale" || k === "winHeightScale" || k === "winAlpha")
              ? v.toFixed(2)
              : (k === "waveSpeed" ? v.toFixed(1) : String(Math.round(v)));
          }
          if (!fromSlider && sliderEl) {
            sliderEl.value = String(Math.max(Number(sliderEl.min), Math.min(Number(sliderEl.max), v)));
          }
          if (k === "offsetX" || k === "offsetY") renderMutualPad(ev);
        });
      }
      if (sliderEl) {
        sliderEl.oninput = function (e) { applyModNumeric(Number(e.target.value), true); };
      }
      if (numEl) {
        numEl.oninput = function (e) {
          var parsed = parseFloat(e.target.value);
          if (!isNaN(parsed)) applyModNumeric(parsed, false);
        };
      }
    });

    document.querySelectorAll(".fc-btn-xs[data-nudge]").forEach(function (btn) {
      btn.onclick = function () {
        var key = btn.getAttribute("data-nudge");
        var delta = Number(btn.getAttribute("data-delta") || 0);
        updateSelectedMod(function (ev) {
          ev[key] = (ev[key] || 0) + delta;
          refreshModchartPanel();
        });
      };
    });

    el("btn-mod-notes-vis").onclick = function () {
      updateSelectedMod(function (ev) { ev.notesVisible = !(ev.notesVisible !== false); refreshModchartPanel(); });
    };
    el("btn-mod-strums-vis").onclick = function () {
      updateSelectedMod(function (ev) { ev.strumsVisible = !(ev.strumsVisible !== false); refreshModchartPanel(); });
    };
    if (el("btn-mod-affect-win")) {
      el("btn-mod-affect-win").onclick = function () {
        updateSelectedMod(function (ev) { ev.affectWindow = !Boolean(ev.affectWindow); refreshModchartPanel(); });
      };
    }

    // Windows & Wallpaper behind Windows
    if (el("btn-win-enabled")) {
      el("btn-win-enabled").onclick = function () {
        state.windowConfig.enabled = !state.windowConfig.enabled;
        refreshWindowsPanel();
        renderStage();
      };
      el("btn-win-add-move").onclick = function () {
        var ev = { id: FC.nextId(), timeMs: state.currentTimeMs, eventName: "Move Window", value1: "0.28,0.34", value2: "0.45,sine" };
        state.chart.events.push(ev);
        state.chart.events.sort(function (a, b) { return a.timeMs - b.timeMs; });
        state.selectedSongEventId = ev.id;
        state.windowConfig.enabled = true;
        refreshAll();
        showToast("Added Move Window event at playhead");
      };
      el("btn-win-add-resize").onclick = function () {
        var ev = { id: FC.nextId(), timeMs: state.currentTimeMs, eventName: "Resize Window", value1: "0.58,0.58", value2: "0.45,back" };
        state.chart.events.push(ev);
        state.chart.events.sort(function (a, b) { return a.timeMs - b.timeMs; });
        state.selectedSongEventId = ev.id;
        state.windowConfig.enabled = true;
        refreshAll();
        showToast("Added Resize Window event at playhead");
      };
      el("btn-win-reset").onclick = function () {
        var keepImg = state.windowConfig.wallpaperImage;
        var keepName = state.windowConfig.wallpaperName;
        state.windowConfig = {
          enabled: state.windowConfig.enabled,
          title: "FunkinChart Window",
          normX: 0.5,
          normY: 0.5,
          widthScale: 0.82,
          heightScale: 0.82,
          cornerRadiusPx: 18,
          angleDeg: 0,
          alpha: 1.0,
          backdropAlpha: 0.78,
          showTitleBar: true,
          showBorder: true,
          accentColor: "#00E5FF",
          backdropColor: "#121420",
          wallpaperPreset: state.windowConfig.wallpaperPreset,
          wallpaperCustomColor: state.windowConfig.wallpaperCustomColor,
          wallpaperFit: state.windowConfig.wallpaperFit,
          wallpaperDim: state.windowConfig.wallpaperDim,
          wallpaperName: keepName,
          wallpaperImage: keepImg
        };
        refreshWindowsPanel();
        renderStage();
      };
      el("input-win-title").oninput = function (e) { state.windowConfig.title = e.target.value; renderStage(); };
      el("btn-win-titlebar").onclick = function () { state.windowConfig.showTitleBar = !(state.windowConfig.showTitleBar !== false); refreshWindowsPanel(); renderStage(); };
      el("btn-win-border").onclick = function () { state.windowConfig.showBorder = !(state.windowConfig.showBorder !== false); refreshWindowsPanel(); renderStage(); };

      function bindWinColor(pickerId, hexId, prop) {
        el(pickerId).oninput = function (e) {
          state.windowConfig[prop] = e.target.value.toUpperCase();
          el(hexId).value = state.windowConfig[prop];
          renderStage();
        };
        el(hexId).oninput = function (e) {
          var raw = e.target.value.trim();
          if (/^#?[0-9a-fA-F]{6}$/.test(raw)) {
            var norm = (raw.charAt(0) === "#" ? raw : "#" + raw).toUpperCase();
            state.windowConfig[prop] = norm;
            el(pickerId).value = norm;
            renderStage();
          }
        };
      }
      bindWinColor("input-win-accent", "input-win-accent-hex", "accentColor");
      bindWinColor("input-win-backdrop", "input-win-backdrop-hex", "backdropColor");
      bindWinColor("input-wp-color", "input-wp-hex", "wallpaperCustomColor");

      [
        ["win-x", "normX"],
        ["win-y", "normY"],
        ["win-w", "widthScale"],
        ["win-h", "heightScale"],
        ["win-radius", "cornerRadiusPx"],
        ["win-angle", "angleDeg"],
        ["win-alpha", "alpha"],
        ["win-bd-alpha", "backdropAlpha"],
        ["wallpaper-dim", "wallpaperDim"]
      ].forEach(function (pair) {
        el(pair[0]).oninput = function (e) {
          state.windowConfig[pair[1]] = Number(e.target.value);
          refreshWindowsPanel();
          renderStage();
        };
      });

      document.querySelectorAll("#wallpaper-preset-row .fc-chip").forEach(function (c) {
        c.onclick = function () {
          state.windowConfig.wallpaperPreset = c.getAttribute("data-wp") || "TRANSPARENT";
          if (!state.windowConfig.enabled && state.windowConfig.wallpaperPreset !== "TRANSPARENT") {
            state.windowConfig.enabled = true;
          }
          refreshWindowsPanel();
          renderStage();
        };
      });
      document.querySelectorAll("#wallpaper-fit-row .fc-chip").forEach(function (c) {
        c.onclick = function () {
          state.windowConfig.wallpaperFit = c.getAttribute("data-wpfit") || "COVER";
          refreshWindowsPanel();
          renderStage();
        };
      });
      el("input-wallpaper-img").onchange = function (e) {
        var file = e.target.files[0];
        if (!file) return;
        loadImageFile(file, function (img) {
          state.windowConfig.wallpaperImage = img;
          state.windowConfig.wallpaperName = file.name;
          state.windowConfig.enabled = true;
          refreshWindowsPanel();
          renderStage();
          showToast("Loaded wallpaper image: " + file.name);
        }, function () { showToast("Could not decode wallpaper image"); });
        e.target.value = "";
      };
      el("btn-clear-wallpaper-img").onclick = function () {
        state.windowConfig.wallpaperImage = null;
        state.windowConfig.wallpaperName = null;
        refreshWindowsPanel();
        renderStage();
      };
    }

    // Song Events Presets & Inspector
    var songEventPresetRow = el("song-event-preset-row");
    SONG_EVENT_PRESETS.forEach(function (preset) {
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fc-chip";
      btn.textContent = "+ " + preset.eventName;
      btn.onclick = function () {
        var ev = {
          id: FC.nextId(),
          timeMs: state.currentTimeMs,
          eventName: preset.eventName,
          value1: preset.defaultVal1,
          value2: preset.defaultVal2
        };
        state.chart.events.push(ev);
        state.chart.events.sort(function (a, b) { return a.timeMs - b.timeMs; });
        state.selectedSongEventId = ev.id;
        refreshAll();
        showToast("Added event '" + preset.eventName + "'");
      };
      songEventPresetRow.appendChild(btn);
    });

    el("input-import-events-json").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      file.text().then(function (txt) {
        try {
          var imported = FC.parseEventsJson(txt);
          state.chart.events = (state.chart.events || []).concat(imported).sort(function (a, b) { return a.timeMs - b.timeMs; });
          state.selectedSongEventId = imported[0].id;
          refreshAll();
          showToast("Imported " + imported.length + " events from " + file.name);
        } catch (err) {
          showToast("events.json error: " + err.message);
        }
      });
      e.target.value = "";
    };

    el("btn-add-blank-event").onclick = function () {
      var ev = {
        id: FC.nextId(),
        timeMs: state.currentTimeMs,
        eventName: "Add Camera Zoom",
        value1: "0.03",
        value2: "0.04"
      };
      state.chart.events.push(ev);
      state.chart.events.sort(function (a, b) { return a.timeMs - b.timeMs; });
      state.selectedSongEventId = ev.id;
      refreshAll();
    };
    el("btn-delete-song-event").onclick = function () {
      state.chart.events = state.chart.events.filter(function (e) { return e.id !== state.selectedSongEventId; });
      state.selectedSongEventId = state.chart.events.length ? state.chart.events[0].id : null;
      refreshAll();
    };
    function updateSelectedSongEvent(fn) {
      var ev = state.chart.events.find(function (e) { return e.id === state.selectedSongEventId; });
      if (!ev) return;
      fn(ev);
      state.chart.events.sort(function (a, b) { return a.timeMs - b.timeMs; });
      renderStage();
      renderGridCanvas();
      refreshEventsPanel();
      el("hud-counts").textContent = "Notes: " + state.chart.allNotesSorted().length + " | Mods: " + state.modchartEvents.length + " | Ev: " + state.chart.events.length;
    }
    el("ev-name").oninput = function (e) { updateSelectedSongEvent(function (ev) { ev.eventName = e.target.value; }); };
    el("ev-val1").oninput = function (e) { updateSelectedSongEvent(function (ev) { ev.value1 = e.target.value; }); };
    el("ev-val2").oninput = function (e) { updateSelectedSongEvent(function (ev) { ev.value2 = e.target.value; }); };
    el("btn-move-event-playhead").onclick = function () {
      updateSelectedSongEvent(function (ev) { ev.timeMs = state.currentTimeMs; });
      showToast("Moved event to playhead");
    };

    // Noteskin
    el("input-skin-png").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      loadImageFile(file, function (img) {
        state.noteskin.image = img;
        state.noteskin.sheetName = file.name;
        state.noteskin.enabled = true;
        refreshAll();
        showToast("Loaded spritesheet " + file.name);
      }, function () { showToast("Failed to decode PNG spritesheet"); });
      e.target.value = "";
    };
    el("input-skin-xml").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      file.text().then(function (xml) {
        try {
          state.noteskin.rawXml = xml;
          state.noteskin.xmlName = file.name;
          state.noteskin.atlas = FC.parseSparrowXml(xml, state.noteskin.preset);
          state.noteskin.enabled = true;
          refreshAll();
          showToast("Parsed Sparrow XML (" + state.noteskin.atlas.subTextures.length + " frames)");
        } catch (err) {
          showToast("XML error: " + err.message);
        }
      });
      e.target.value = "";
    };
    el("btn-toggle-skin").onclick = function () { state.noteskin.enabled = !state.noteskin.enabled; refreshAll(); };
    el("btn-clear-skin").onclick = function () {
      state.noteskin.image = null;
      state.noteskin.atlas = null;
      state.noteskin.rawXml = null;
      state.noteskin.sheetName = null;
      state.noteskin.xmlName = null;
      refreshAll();
    };

    // Custom Note Splash
    el("input-splash-png").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      loadImageFile(file, function (img) {
        state.customSplash.image = img;
        state.customSplash.sheetName = file.name;
        state.customSplash.enabled = true;
        refreshAll();
        showToast("Loaded splash PNG " + file.name);
      }, function () { showToast("Failed to decode splash PNG"); });
      e.target.value = "";
    };
    el("input-splash-xml").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      file.text().then(function (xml) {
        try {
          var parsed = FC.parseSplashXml(xml);
          state.customSplash.rawXml = xml;
          state.customSplash.xmlName = file.name;
          state.customSplash.byDirection = parsed.byDirection;
          state.customSplash.totalFrames = parsed.totalFrames;
          state.customSplash.detectedDirs = parsed.detectedDirs;
          state.customSplash.enabled = true;
          refreshAll();
          showToast("Parsed splash XML (" + parsed.totalFrames + " frames)");
        } catch (err) {
          showToast("Splash XML error: " + err.message);
        }
      });
      e.target.value = "";
    };
    el("btn-toggle-splash").onclick = function () { state.customSplash.enabled = !state.customSplash.enabled; refreshAll(); };
    el("btn-clear-splash").onclick = function () {
      state.customSplash.image = null;
      state.customSplash.byDirection = null;
      state.customSplash.rawXml = null;
      state.customSplash.sheetName = null;
      state.customSplash.xmlName = null;
      state.customSplash.totalFrames = 0;
      state.customSplash.detectedDirs = 0;
      refreshAll();
    };

    // Custom Health Icons (Main, Winning, Losing), Bar Colors & Custom Rating Popup
    function bindIconSlot(inputId, clearBtnId, imgProp, nameProp, label) {
      el(inputId).onchange = function (e) {
        var file = e.target.files[0];
        if (!file) return;
        loadImageFile(file, function (img) {
          state.customHud[imgProp] = img;
          state.customHud[nameProp] = file.name;
          refreshAll();
          showToast("Loaded " + label + " (" + file.name + ")");
        }, function () { showToast("Invalid " + label + " PNG"); });
        e.target.value = "";
      };
      el(clearBtnId).onclick = function () {
        state.customHud[imgProp] = null;
        state.customHud[nameProp] = null;
        refreshAll();
      };
    }

    bindIconSlot("input-opp-icon", "btn-clear-opp-icon", "oppIcon", "oppIconName", "Opponent main icon");
    bindIconSlot("input-opp-win-icon", "btn-clear-opp-win-icon", "oppWinIcon", "oppWinIconName", "Opponent winning icon");
    bindIconSlot("input-opp-lose-icon", "btn-clear-opp-lose-icon", "oppLoseIcon", "oppLoseIconName", "Opponent losing icon");
    bindIconSlot("input-opp-alt-icon", "btn-clear-opp-alt-icon", "oppAltIcon", "oppAltIconName", "Opponent alt icon");
    bindIconSlot("input-bf-icon", "btn-clear-bf-icon", "bfIcon", "bfIconName", "BF main icon");
    bindIconSlot("input-bf-win-icon", "btn-clear-bf-win-icon", "bfWinIcon", "bfWinIconName", "BF winning icon");
    bindIconSlot("input-bf-lose-icon", "btn-clear-bf-lose-icon", "bfLoseIcon", "bfLoseIconName", "BF losing icon");
    bindIconSlot("input-bf-alt-icon", "btn-clear-bf-alt-icon", "bfAltIcon", "bfAltIconName", "BF alt icon");

    el("hud-bar-length").oninput = function (e) {
      state.customHud.barLengthScale = Number(e.target.value);
      el("val-bar-length").textContent = Math.round(state.customHud.barLengthScale * 100) + "%";
      renderStage();
    };
    el("hud-bar-height").oninput = function (e) {
      state.customHud.barHeightScale = Number(e.target.value);
      el("val-bar-height").textContent = Math.round(state.customHud.barHeightScale * 100) + "%";
      renderStage();
    };
    el("hud-icon-size").oninput = function (e) {
      state.customHud.iconSizeScale = Number(e.target.value);
      el("val-icon-size").textContent = Math.round(state.customHud.iconSizeScale * 100) + "%";
      renderStage();
    };
    el("hud-bop-strength").oninput = function (e) {
      state.customHud.iconBopStrength = Number(e.target.value);
      el("val-bop-strength").textContent = Math.round(state.customHud.iconBopStrength * 100) + "%";
      renderStage();
    };
    el("hud-bop-tilt").oninput = function (e) {
      state.customHud.iconBopTiltDeg = Number(e.target.value);
      el("val-bop-tilt").textContent = Math.round(state.customHud.iconBopTiltDeg) + " deg";
      renderStage();
    };
    document.querySelectorAll("#hud-bop-beats-row .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        state.customHud.iconBopBeats = Number(chip.getAttribute("data-beats") || 1);
        refreshNoteskinPanel();
        renderStage();
      };
    });
    document.querySelectorAll("#hud-bop-style-row .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        state.customHud.iconBopStyle = chip.getAttribute("data-bopstyle") || "CLASSIC";
        refreshNoteskinPanel();
        renderStage();
      };
    });

    function bindBarColorPair(colorInputId, hexInputId, prop) {
      el(colorInputId).oninput = function (e) {
        state.customHud[prop] = e.target.value.toUpperCase();
        el(hexInputId).value = state.customHud[prop];
        renderStage();
      };
      el(hexInputId).oninput = function (e) {
        var raw = e.target.value.trim();
        if (/^#?[0-9a-fA-F]{6}$/.test(raw)) {
          var normalized = raw.charAt(0) === "#" ? raw.toUpperCase() : "#" + raw.toUpperCase();
          state.customHud[prop] = normalized;
          el(colorInputId).value = normalized;
          renderStage();
        }
      };
    }

    bindBarColorPair("input-opp-bar-color", "input-opp-bar-hex", "oppBarColor");
    bindBarColorPair("input-bf-bar-color", "input-bf-bar-hex", "bfBarColor");

    ["sick", "good", "bad", "shit", "miss"].forEach(function (slot) {
      el("input-rating-png-" + slot).onchange = function (e) {
        var file = e.target.files[0];
        if (!file) return;
        loadImageFile(file, function (img) {
          var rp = state.customHud.ratingPopup;
          rp.ratingPngs[slot] = img;
          rp.ratingPngNames[slot] = file.name;
          rp.enabled = true;
          state.customHud.showRatingPopup = true;
          refreshAll();
          showToast("Loaded " + slot.toUpperCase() + " rating PNG (" + file.name + ")");
        }, function () { showToast("Invalid " + slot + " PNG"); });
        e.target.value = "";
      };
      el("btn-clear-rating-png-" + slot).onclick = function () {
        delete state.customHud.ratingPopup.ratingPngs[slot];
        delete state.customHud.ratingPopup.ratingPngNames[slot];
        refreshAll();
      };
    });

    for (var dIdx = 0; dIdx <= 9; dIdx++) {
      (function (digit) {
        el("input-digit-png-" + digit).onchange = function (e) {
          var file = e.target.files[0];
          if (!file) return;
          loadImageFile(file, function (img) {
            var rp = state.customHud.ratingPopup;
            rp.digitPngs[digit] = img;
            rp.digitPngNames[digit] = file.name;
            rp.enabled = true;
            state.customHud.showRatingPopup = true;
            refreshAll();
            showToast("Loaded score digit " + digit + " PNG (" + file.name + ")");
          }, function () { showToast("Invalid digit " + digit + " PNG"); });
          e.target.value = "";
        };
      })(dIdx);
    }

    el("btn-clear-digits-all").onclick = function () {
      state.customHud.ratingPopup.digitPngs = {};
      state.customHud.ratingPopup.digitPngNames = {};
      refreshAll();
    };

    el("input-rating-png").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      loadImageFile(file, function (img) {
        state.customHud.ratingPopup.image = img;
        state.customHud.ratingPopup.sheetName = file.name;
        state.customHud.ratingPopup.enabled = true;
        state.customHud.showRatingPopup = true;
        refreshAll();
        showToast("Loaded rating popup PNG " + file.name);
      }, function () { showToast("Failed to decode rating popup PNG"); });
      e.target.value = "";
    };
    el("input-rating-xml").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      file.text().then(function (xml) {
        try {
          var parsed = FC.parseRatingPopupXml(xml);
          var rp = state.customHud.ratingPopup;
          rp.rawXml = xml;
          rp.xmlName = file.name;
          rp.sick = parsed.sick;
          rp.good = parsed.good;
          rp.bad = parsed.bad;
          rp.shit = parsed.shit;
          rp.miss = parsed.miss || [];
          rp.digits = parsed.digits;
          rp.detectedRatings = parsed.detectedRatings;
          rp.detectedDigits = parsed.detectedDigits;
          rp.totalFrames = parsed.totalFrames;
          rp.enabled = true;
          state.customHud.showRatingPopup = true;
          refreshAll();
          showToast("Parsed rating XML (" + parsed.detectedRatings + "/5 ratings, " + parsed.detectedDigits + "/10 digits)");
        } catch (err) {
          showToast("Rating XML error: " + err.message);
        }
      });
      e.target.value = "";
    };
    el("btn-toggle-rating").onclick = function () {
      state.customHud.ratingPopup.enabled = !(state.customHud.ratingPopup.enabled !== false);
      refreshAll();
    };
    el("btn-clear-rating").onclick = function () {
      state.customHud.ratingPopup = {
        sheetName: null,
        xmlName: null,
        rawXml: null,
        image: null,
        sick: [],
        good: [],
        bad: [],
        shit: [],
        miss: [],
        digits: {},
        ratingPngs: {},
        ratingPngNames: {},
        digitPngs: {},
        digitPngNames: {},
        detectedRatings: 0,
        detectedDigits: 0,
        totalFrames: 0,
        enabled: true
      };
      refreshAll();
    };

    el("input-hud-title").oninput = function (e) {
      state.customHud.customHudTitle = e.target.value;
      renderStage();
    };
    el("chip-hud-score").onclick = function () { state.customHud.showScoreText = !(state.customHud.showScoreText !== false); refreshAll(); };
    el("chip-hud-timebar").onclick = function () { state.customHud.showTimeBar = !(state.customHud.showTimeBar !== false); refreshAll(); };
    el("chip-hud-popup").onclick = function () { state.customHud.showRatingPopup = !(state.customHud.showRatingPopup !== false); refreshAll(); };

    // Section Panel
    el("btn-sec-musthit").onclick = function () { state.chart.sections[state.selectedSectionIndex].mustHitSection = !state.chart.sections[state.selectedSectionIndex].mustHitSection; refreshAll(); };
    el("btn-sec-altanim").onclick = function () { state.chart.sections[state.selectedSectionIndex].altAnim = !state.chart.sections[state.selectedSectionIndex].altAnim; refreshAll(); };
    el("btn-sec-changebpm").onclick = function () { state.chart.sections[state.selectedSectionIndex].changeBpm = !state.chart.sections[state.selectedSectionIndex].changeBpm; refreshAll(); };
    el("input-sec-bpm").onchange = function (e) { state.chart.sections[state.selectedSectionIndex].bpm = Math.max(20, Number(e.target.value || state.chart.bpm)); refreshAll(); };
    el("btn-copy-prev-sec").onclick = function () {
      if (state.selectedSectionIndex <= 0) return;
      var starts = state.chart.sectionStartTimesMs();
      var delta = starts[state.selectedSectionIndex] - starts[state.selectedSectionIndex - 1];
      var prev = state.chart.sections[state.selectedSectionIndex - 1];
      var cur = state.chart.sections[state.selectedSectionIndex];
      cur.notes = prev.notes.map(function (n) { return Object.assign({}, n, { id: FC.nextId(), strumTimeMs: n.strumTimeMs + delta }); });
      refreshAll();
    };
    el("btn-swap-sides").onclick = function () {
      state.chart.sections[state.selectedSectionIndex].notes.forEach(function (n) { n.lane = n.lane < 4 ? n.lane + 4 : n.lane - 4; });
      refreshAll();
    };
    el("btn-clear-sec").onclick = function () {
      state.chart.sections[state.selectedSectionIndex].notes = [];
      state.selectedNoteId = null;
      refreshAll();
    };
    el("btn-del-sec").onclick = function () {
      if (state.chart.sections.length <= 1) return;
      state.chart.sections.splice(state.selectedSectionIndex, 1);
      state.selectedSectionIndex = Math.max(0, Math.min(state.chart.sections.length - 1, state.selectedSectionIndex));
      refreshAll();
    };

    // Song Panel
    el("input-song-name").oninput = function (e) { state.chart.songName = e.target.value || "Untitled"; refreshAll(); };
    el("input-song-bpm").onchange = function (e) { state.chart.bpm = Math.max(20, Number(e.target.value || 120)); refreshAll(); };
    el("input-song-speed").onchange = function (e) { state.chart.speed = Math.max(0.2, Math.min(10, Number(e.target.value || 2.4))); refreshAll(); };
    el("input-song-p1").oninput = function (e) { state.chart.player1 = e.target.value || "bf"; renderStage(); el("hud-characters").textContent = state.chart.player1.toUpperCase() + " vs " + state.chart.player2.toUpperCase(); };
    el("input-song-p2").oninput = function (e) { state.chart.player2 = e.target.value || "dad"; renderStage(); el("hud-characters").textContent = state.chart.player1.toUpperCase() + " vs " + state.chart.player2.toUpperCase(); };
    el("btn-toggle-metronome").onclick = function () { state.metronomeEnabled = !state.metronomeEnabled; refreshSongPanel(); };

    el("input-import-audio").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      if (state.audioUrl) URL.revokeObjectURL(state.audioUrl);
      state.audioUrl = URL.createObjectURL(file);
      state.audioEl = new Audio(state.audioUrl);
      state.audioFileName = file.name;
      refreshSongPanel();
      showToast("Audio loaded: " + file.name);
      e.target.value = "";
    };
    el("btn-clear-audio").onclick = function () {
      if (state.audioEl) state.audioEl.pause();
      if (state.audioUrl) URL.revokeObjectURL(state.audioUrl);
      state.audioEl = null;
      state.audioUrl = null;
      state.audioFileName = null;
      refreshSongPanel();
    };
    el("input-vslice-meta").onchange = function (e) {
      var file = e.target.files[0];
      if (!file) return;
      file.text().then(function (txt) {
        try {
          state.vSliceMetadata = FC.parseVSliceMetadata(txt);
          if (state.lastImportedRawJson) {
            state.chart = FC.parseChart(state.lastImportedRawJson, state.chart.activeDifficulty, state.vSliceMetadata);
          } else {
            state.chart.songName = state.vSliceMetadata.songName;
            state.chart.bpm = state.vSliceMetadata.bpm;
            state.chart.player1 = state.vSliceMetadata.player1;
            state.chart.player2 = state.vSliceMetadata.player2;
            state.chart.stage = state.vSliceMetadata.stage;
          }
          refreshAll();
          showToast("Loaded V-Slice metadata: " + state.vSliceMetadata.songName);
        } catch (err) {
          showToast("Metadata error: " + err.message);
        }
      });
      e.target.value = "";
    };

    var bundlesRow = el("starter-bundles-row");
    FC.starterBundles().forEach(function (b) {
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fc-btn fc-btn-outline";
      btn.textContent = b.label;
      btn.onclick = function () {
        loadBundle(b);
        showToast("Loaded " + b.label);
      };
      bundlesRow.appendChild(btn);
    });

    // Export Panel
    var formatMeta = {
      WEBM_ALPHA: { label: "Download WebM Alpha", note: "VP8 WebM with embedded alpha channel for transparent overlays." },
      MOV_ALPHA: { label: "Download MOV Alpha", note: "QuickTime .mov (32-bit RGBA PNG) preserves full alpha transparency." },
      GIF_ALPHA: { label: "Download GIF Alpha", note: "Animated .gif with transparent background for universal overlays & chats." },
      WEBP_ALPHA: { label: "Download WebP Alpha", note: "Animated .webp with full alpha channel and smaller file sizes." },
      MP4: { label: "Download MP4 Video", note: "Standard .mp4 rendered on Black, Green Screen, Blue Screen, or Custom color." },
      PNG_ZIP: { label: "Download PNG Sequence ZIP", note: "Lossless 32-bit RGBA PNG frame sequence packaged in ZIP." },
      BOTH: { label: "Download WebM + PNG ZIP", note: "Downloads WebM Alpha video followed by lossless PNG sequence ZIP." }
    };
    function updateExportFormatMeta() {
      var meta = formatMeta[state.exportFormat] || formatMeta.WEBM_ALPHA;
      el("btn-download-video").textContent = meta.label;
      if (el("export-format-note")) el("export-format-note").textContent = meta.note;
      var mp4Box = el("mp4-bg-screen-box");
      if (mp4Box) {
        mp4Box.hidden = state.exportFormat !== "MP4";
        document.querySelectorAll("#mp4-bg-chips .fc-chip").forEach(function (c) {
          c.classList.toggle("fc-chip-active", c.getAttribute("data-mp4bg") === state.mp4BgMode);
        });
        el("mp4-bg-custom-row").hidden = state.mp4BgMode !== "CUSTOM";
        el("input-mp4-bg-color").value = state.mp4CustomColor;
        el("input-mp4-bg-hex").value = state.mp4CustomColor.toUpperCase();
      }
      renderStage();
    }
    document.querySelectorAll("#export-format-chips .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        document.querySelectorAll("#export-format-chips .fc-chip").forEach(function (c) { c.classList.remove("fc-chip-active"); });
        chip.classList.add("fc-chip-active");
        state.exportFormat = chip.getAttribute("data-format");
        updateExportFormatMeta();
      };
    });
    document.querySelectorAll("#mp4-bg-chips .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        state.mp4BgMode = chip.getAttribute("data-mp4bg") || "BLACK";
        updateExportFormatMeta();
      };
    });
    el("input-mp4-bg-color").oninput = function (e) {
      state.mp4BgMode = "CUSTOM";
      state.mp4CustomColor = e.target.value.toUpperCase();
      updateExportFormatMeta();
    };
    el("input-mp4-bg-hex").oninput = function (e) {
      var raw = e.target.value.trim();
      if (/^#?[0-9a-fA-F]{6}$/.test(raw)) {
        state.mp4BgMode = "CUSTOM";
        state.mp4CustomColor = (raw.charAt(0) === "#" ? raw : "#" + raw).toUpperCase();
        updateExportFormatMeta();
      }
    };
    updateExportFormatMeta();
    el("chip-exp-opp").onclick = function () { state.showOpponent = !state.showOpponent; refreshAll(); };
    el("chip-exp-bf").onclick = function () { state.showPlayer = !state.showPlayer; refreshAll(); };
    el("chip-exp-down").onclick = function () { state.downscroll = !state.downscroll; refreshAll(); };
    el("chip-exp-middle").onclick = function () { state.middlescroll = !state.middlescroll; refreshAll(); };
    el("chip-exp-health").onclick = function () { state.showHealthBar = !state.showHealthBar; refreshAll(); };
    el("chip-exp-splash").onclick = function () { state.showSplashes = !state.showSplashes; refreshAll(); };
    el("btn-download-video").onclick = runExportVideo;
    el("btn-cancel-export").onclick = function () {
      if (state.exportSignal) state.exportSignal.cancelled = true;
    };

    el("btn-export-chart-json").onclick = function () {
      var json = FC.exportChart(state.chart, state.exportTargetEngine);
      var suffix = state.exportTargetEngine === "V_SLICE" ? "-chart.json" : ".json";
      FC.triggerDownload(json, safeFilename(state.chart.songName) + suffix, "application/json");
      showToast("Downloaded " + FC.engineMeta(state.exportTargetEngine).label + " .json");
    };
    el("btn-export-events-json").onclick = function () {
      var json = FC.exportEventsJson(state.chart);
      FC.triggerDownload(json, "events.json", "application/json");
      showToast("Downloaded optional events.json");
    };
    el("btn-export-vslice-meta").onclick = function () {
      var json = FC.exportVSliceMetadataJson(state.chart);
      FC.triggerDownload(json, safeFilename(state.chart.songName) + "-metadata.json", "application/json");
      showToast("Downloaded V-Slice -metadata.json");
    };
    el("btn-export-lua").onclick = function () {
      var lua = FC.exportPsychLuaModchart(state.chart, state.modchartEvents);
      FC.triggerDownload(lua, safeFilename(state.chart.songName) + "_modchart.lua", "text/plain");
      showToast("Downloaded .lua modchart script");
    };

    // v0.10 Custom Skin Pack Collection
    el("btn-save-pack").onclick = saveCurrentAssetsAsPack;

    // v0.10 Custom Stats Font
    document.querySelectorAll("#stats-font-preset-row .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        state.customHud.statsFontPreset = chip.getAttribute("data-fontpreset") || "DEFAULT_MONO";
        state.customHud.statsFontFamily = null;
        state.customHud.statsFontName = null;
        refreshAll();
      };
    });
    el("input-stats-font").onchange = function (e) {
      var file = e.target.files[0];
      if (!file || typeof FontFace === "undefined") {
        showToast("Custom font loading requires a modern browser.");
        return;
      }
      file.arrayBuffer().then(function (buf) {
        var fam = "FcCustomFont_" + Date.now();
        var ff = new FontFace(fam, buf);
        return ff.load().then(function (loaded) {
          document.fonts.add(loaded);
          state.customHud.statsFontPreset = "CUSTOM_FILE";
          state.customHud.statsFontName = file.name;
          state.customHud.statsFontFamily = fam;
          refreshAll();
          showToast("Loaded custom stats font: " + file.name);
        });
      }).catch(function () {
        showToast("Could not decode .ttf/.otf font file.");
      });
      e.target.value = "";
    };
    el("btn-reset-stats-font").onclick = function () {
      state.customHud.statsFontPreset = "DEFAULT_MONO";
      state.customHud.statsFontName = null;
      state.customHud.statsFontFamily = null;
      state.customHud.statsFontScale = 1.0;
      state.customHud.statsFontColor = "#FFFFFF";
      refreshAll();
    };
    el("hud-font-scale").oninput = function (e) {
      state.customHud.statsFontScale = Number(e.target.value);
      refreshAll();
    };
    el("input-font-color").oninput = function (e) {
      state.customHud.statsFontColor = e.target.value.toUpperCase();
      refreshAll();
    };
    el("input-font-color-hex").oninput = function (e) {
      var raw = e.target.value.trim();
      if (/^#?[0-9a-fA-F]{6}$/.test(raw)) {
        state.customHud.statsFontColor = (raw.charAt(0) === "#" ? raw : "#" + raw).toUpperCase();
        refreshAll();
      }
    };

    // v0.10 Health Drain Editor
    el("chip-drain-enabled").onclick = function () {
      state.customHud.healthDrain.enabled = !(state.customHud.healthDrain.enabled !== false);
      refreshAll();
    };
    el("chip-opp-drain-enabled").onclick = function () {
      state.customHud.healthDrain.opponentDrainEnabled = !(state.customHud.healthDrain.opponentDrainEnabled !== false);
      refreshAll();
    };
    document.querySelectorAll("#drain-preset-row .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        var pid = chip.getAttribute("data-drainpreset");
        if (DRAIN_PRESETS[pid]) {
          state.customHud.healthDrain = Object.assign({}, DRAIN_PRESETS[pid]);
          refreshAll();
          showToast("Applied Health Drain preset: " + chip.textContent);
        }
      };
    });
    [
      ["drain-start-hp", "startingHealth"],
      ["drain-player-gain", "playerGainPerHit"],
      ["drain-hold-gain", "holdGainBonus"],
      ["drain-opp-hit", "opponentDrainPerHit"],
      ["drain-opp-hold", "opponentDrainPerHold"],
      ["drain-opp-floor", "opponentDrainFloor"],
      ["drain-miss-penalty", "missPenalty"]
    ].forEach(function (pair) {
      el(pair[0]).oninput = function (e) {
        state.customHud.healthDrain[pair[1]] = Number(e.target.value);
        refreshAll();
      };
    });

    // v0.10 Changelog & Secret Access Code Modals
    el("btn-open-changelog").onclick = function () { el("modal-changelog").hidden = false; };
    el("btn-close-changelog").onclick = function () { el("modal-changelog").hidden = true; };
    el("btn-dismiss-changelog").onclick = function () {
      try { localStorage.setItem(STORAGE_CHANGELOG_KEY, CHANGELOG_VERSION); } catch (_) {}
      el("modal-changelog").hidden = true;
    };

    el("btn-open-account").onclick = function () {
      refreshAccountModalUi();
      el("modal-account").hidden = false;
    };
    el("btn-close-account").onclick = function () { el("modal-account").hidden = true; };
    el("btn-copy-code").onclick = function () {
      if (!state.activeAccessCode) return;
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(state.activeAccessCode);
      }
      el("account-status-box").textContent = "Copied access code! Keep it private (DO NOT SHARE).";
    };
    el("btn-signup-code").onclick = async function () {
      var rem = remainingCodeCooldownMs();
      if (rem > 0) {
        var waitText = formatCooldown(rem);
        el("account-status-box").textContent = "Random code limit: 1 code every 3 days. Wait " + waitText + " or log in with your existing code.";
        showToast("Next random code available in " + waitText);
        refreshAccountModalUi();
        return;
      }
      var code = generateSecretAccessCode();
      var hash = await hashAccessCodeHex(code);
      var accounts = readAccountsMap();
      accounts[hash] = serializeWorkspaceSnapshot();
      try {
        localStorage.setItem(STORAGE_ACCOUNTS_KEY, JSON.stringify(accounts));
        localStorage.setItem(STORAGE_LAST_CODE_KEY, code);
        localStorage.setItem(STORAGE_CODE_GEN_TS_KEY, String(Date.now()));
      } catch (_) {}
      state.activeAccessCode = code;
      refreshAccountModalUi();
      el("account-status-box").textContent = "Account created & workspace saved under " + code + ". Do NOT share this code! Next new random code unlocks in 3 days.";
      showToast("Signed up! Save your secret code safely.");
    };
    el("btn-save-cloud").onclick = async function () {
      if (!state.activeAccessCode) return;
      var hash = await hashAccessCodeHex(state.activeAccessCode);
      var accounts = readAccountsMap();
      accounts[hash] = serializeWorkspaceSnapshot();
      try {
        localStorage.setItem(STORAGE_ACCOUNTS_KEY, JSON.stringify(accounts));
      } catch (_) {}
      el("account-status-box").textContent = "Saved current chart, events, modcharts & HUD under " + state.activeAccessCode + ".";
      showToast("Saved data for " + state.activeAccessCode);
    };
    el("btn-login-code").onclick = async function () {
      var raw = normalizeAccessCode(el("input-login-code").value);
      if (raw.replace(/-/g, "").length < 6) {
        el("account-status-box").textContent = "Enter a valid secret access code (e.g. FC-XXXX-XXXX-XXXX).";
        return;
      }
      var hash = await hashAccessCodeHex(raw);
      var accounts = readAccountsMap();
      var saved = accounts[hash];
      if (!saved) {
        el("account-status-box").textContent = "No saved workspace found for that code in this browser.";
        return;
      }
      state.activeAccessCode = raw;
      try { localStorage.setItem(STORAGE_LAST_CODE_KEY, raw); } catch (_) {}
      await applyWorkspaceSnapshot(saved);
      refreshAccountModalUi();
      el("account-status-box").textContent = "Logged in & restored saved data for " + raw + "!";
      showToast("Restored workspace from " + raw);
    };
    el("btn-continue-guest").onclick = function () {
      state.activeAccessCode = null;
      try { localStorage.removeItem(STORAGE_LAST_CODE_KEY); } catch (_) {}
      refreshAccountModalUi();
      el("modal-account").hidden = true;
      showToast("Continuing as Guest");
    };
  }

  document.addEventListener("DOMContentLoaded", function () {
    wireUi();
    loadBundle(FC.starterBundles()[0]);
    try {
      var lastCode = localStorage.getItem(STORAGE_LAST_CODE_KEY);
      if (lastCode) state.activeAccessCode = lastCode;
      refreshAccountModalUi();
      if (localStorage.getItem(STORAGE_CHANGELOG_KEY) !== CHANGELOG_VERSION) {
        el("modal-changelog").hidden = false;
      }
    } catch (_) {
      refreshAccountModalUi();
      el("modal-changelog").hidden = false;
    }
  });
})(window.FunkinChart = window.FunkinChart || {});
