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
    { eventName: "Set GF Speed", defaultVal1: "2", defaultVal2: "" }
  ];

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
      }
    },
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
    return ev;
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
      customHud: state.customHud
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

    var sliderKeys = ["offsetX", "offsetY", "waveAmpX", "waveAmpY", "waveSpeed", "drunkAmp", "angleDeg", "scaleX", "scaleY", "alpha", "noteAlpha"];
    sliderKeys.forEach(function (k) {
      var sliderEl = el("mod-" + k);
      var numEl = el("num-" + k);
      var val = Number(sel[k] != null ? sel[k] : 0);
      if (sliderEl) {
        var sMin = Number(sliderEl.min);
        var sMax = Number(sliderEl.max);
        sliderEl.value = String(Math.max(sMin, Math.min(sMax, val)));
      }
      if (numEl) {
        numEl.value = (k === "scaleX" || k === "scaleY" || k === "alpha" || k === "noteAlpha")
          ? val.toFixed(2)
          : (k === "waveSpeed" ? val.toFixed(1) : String(Math.round(val)));
      }
    });

    el("btn-mod-notes-vis").classList.toggle("fc-chip-active", sel.notesVisible !== false);
    el("btn-mod-notes-vis").textContent = sel.notesVisible !== false ? "Notes Visible: ON" : "Notes Visible: OFF";
    el("btn-mod-strums-vis").classList.toggle("fc-chip-active", sel.strumsVisible !== false);
    el("btn-mod-strums-vis").textContent = sel.strumsVisible !== false ? "Strums Visible: ON" : "Strums Visible: OFF";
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
    } else {
      hintEl.hidden = true;
    }
    var curSt = Math.max(0, Math.floor(state.chart.timeToStep(state.currentTimeMs)));
    el("btn-move-event-playhead").textContent = "Move Event to Playhead (Step " + curSt + ")";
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
      if ((state.exportFormat === "PNG_ZIP" || state.exportFormat === "BOTH") && !signal.cancelled) {
        await FC.exportPngSequenceZip(Object.assign({}, commonOpts, { filename: baseName + "_frames.zip" }));
      }
      showToast("Transparent video download complete");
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
        document.querySelectorAll(".fc-tab").forEach(function (b) { b.classList.remove("active"); });
        document.querySelectorAll(".fc-panel").forEach(function (p) { p.classList.remove("active"); });
        tabBtn.classList.add("active");
        el("panel-" + name).classList.add("active");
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

    ["offsetX", "offsetY", "waveAmpX", "waveAmpY", "waveSpeed", "drunkAmp", "angleDeg", "scaleX", "scaleY", "alpha", "noteAlpha"].forEach(function (k) {
      var sliderEl = el("mod-" + k);
      var numEl = el("num-" + k);
      function applyModNumeric(v, fromSlider) {
        if (isNaN(v)) return;
        updateSelectedMod(function (ev) {
          ev[k] = v;
          if (fromSlider && numEl) {
            numEl.value = (k === "scaleX" || k === "scaleY" || k === "alpha" || k === "noteAlpha")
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
    document.querySelectorAll("#export-format-chips .fc-chip").forEach(function (chip) {
      chip.onclick = function () {
        document.querySelectorAll("#export-format-chips .fc-chip").forEach(function (c) { c.classList.remove("fc-chip-active"); });
        chip.classList.add("fc-chip-active");
        state.exportFormat = chip.getAttribute("data-format");
      };
    });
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
  }

  document.addEventListener("DOMContentLoaded", function () {
    wireUi();
    loadBundle(FC.starterBundles()[0]);
  });
})(window.FunkinChart = window.FunkinChart || {});
