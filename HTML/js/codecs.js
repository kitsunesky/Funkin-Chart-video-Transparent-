(function (FC) {
  "use strict";

  var ENGINES = [
    { id: "PSYCH", label: "Psych Engine", shortLabel: "Psych" },
    { id: "V_SLICE", label: "V-Slice (Base)", shortLabel: "V-Slice" },
    { id: "P_SLICE", label: "P-Slice", shortLabel: "P-Slice" },
    { id: "CODENAME", label: "Codename Engine", shortLabel: "Codename" },
    { id: "KADE", label: "Kade Engine", shortLabel: "Kade" },
    { id: "FOREVER", label: "Forever Engine", shortLabel: "Forever" },
    { id: "NIGHTMARE", label: "Nightmare Engine", shortLabel: "Nightmare" }
  ];

  function engineMeta(id) {
    return ENGINES.find(function (e) { return e.id === id; }) || ENGINES[0];
  }

  function psychNoteDataToUnifiedLane(rawNoteData, mustHitSection) {
    var clamped = ((rawNoteData % 8) + 8) % 8;
    if (mustHitSection) return clamped < 4 ? clamped + 4 : clamped - 4;
    return clamped;
  }

  function unifiedLaneToPsychNoteData(unifiedLane, mustHitSection) {
    var clamped = ((unifiedLane % 8) + 8) % 8;
    if (mustHitSection) return clamped >= 4 ? clamped - 4 : clamped + 4;
    return clamped;
  }

  function sliceNotesIntoSections(notes, bpm) {
    var sorted = notes.slice().sort(function (a, b) { return a.strumTimeMs - b.strumTimeMs; });
    var stepMs = FC.stepCrochetMs(bpm);
    var sectionDuration = 16.0 * stepMs;
    var maxTime = sectionDuration * 2;
    for (var i = 0; i < sorted.length; i++) {
      var end = sorted[i].strumTimeMs + (sorted[i].sustainLengthMs || 0);
      if (end > maxTime) maxTime = end;
    }
    var sectionCount = Math.max(2, Math.ceil(maxTime / sectionDuration));
    var buckets = [];
    for (var b = 0; b < sectionCount; b++) buckets.push([]);

    sorted.forEach(function (note) {
      var idx = Math.max(0, Math.min(sectionCount - 1, Math.floor(note.strumTimeMs / sectionDuration)));
      buckets[idx].push(note);
    });

    return buckets.map(function (bucket, idx) {
      var p1 = bucket.filter(function (n) { return n.lane >= 4; }).length;
      var p2 = bucket.filter(function (n) { return n.lane < 4; }).length;
      return {
        index: idx,
        sectionBeats: 4,
        lengthInSteps: 16,
        mustHitSection: p1 >= p2,
        changeBpm: false,
        bpm: bpm,
        altAnim: false,
        notes: bucket
      };
    });
  }

  function parseVSliceMetadata(rawJson) {
    var root = JSON.parse(rawJson.trim().replace(/^\uFEFF/, ""));
    if (!root || typeof root !== "object") throw new Error("Metadata JSON must be an object");
    var songName = root.songName || root.song || "V-Slice Song";
    var playData = root.playData || {};
    var chars = playData.characters || {};
    var rawChanges = Array.isArray(root.timeChanges) ? root.timeChanges : [];
    var changes = rawChanges
      .filter(function (c) { return c && typeof c === "object"; })
      .map(function (c) { return { t: Number(c.t || 0), bpm: Math.max(20, Number(c.bpm || 120)) }; })
      .sort(function (a, b) { return a.t - b.t; });
    return {
      songName: String(songName),
      bpm: changes.length ? changes[0].bpm : 120,
      player1: chars.player || "bf",
      player2: chars.opponent || "dad",
      gfVersion: chars.girlfriend || "gf",
      stage: playData.stage || "mainStage",
      timeChanges: changes
    };
  }

  function parseCodenameChart(root) {
    var bpm = Math.max(20, Number(root.bpm || 120));
    var speed = Math.max(0.2, Math.min(10, Number(root.scrollSpeed != null ? root.scrollSpeed : (root.speed || 2.4))));
    var stage = root.stage || "stage";
    var noteTypes = Array.isArray(root.noteTypes) ? root.noteTypes : [];
    var strumLines = Array.isArray(root.strumLines) ? root.strumLines : [];
    var player1 = "bf";
    var player2 = "dad";
    var gfVersion = "gf";
    var collected = [];

    strumLines.forEach(function (line, sIdx) {
      if (!line || typeof line !== "object") return;
      var typeNum = line.type != null ? Math.round(Number(line.type)) : sIdx;
      var pos = String(line.position || "").toLowerCase();
      var chars = Array.isArray(line.characters) ? line.characters : [];
      var firstChar = chars.length ? chars[0] : null;
      var isPlayer = pos === "boyfriend" || pos === "player" ? true : (pos === "opponent" || pos === "dad" ? false : (typeNum === 1 || (typeNum !== 0 && sIdx === 1)));
      if (isPlayer && firstChar) player1 = firstChar;
      if (!isPlayer && typeNum === 0 && firstChar) player2 = firstChar;
      if (typeNum === 2 && firstChar) gfVersion = firstChar;

      var rawNotes = Array.isArray(line.notes) ? line.notes : [];
      rawNotes.forEach(function (nObj) {
        if (!nObj || typeof nObj !== "object") return;
        var t = Number(nObj.time != null ? nObj.time : (nObj.t || 0));
        var dir = ((Math.round(Number(nObj.id != null ? nObj.id : (nObj.d || 0))) % 4) + 4) % 4;
        var sLen = Math.max(0, Number(nObj.sLen != null ? nObj.sLen : (nObj.l || 0)));
        var rawType = nObj.type != null ? nObj.type : nObj.n;
        var resolved = "";
        if (typeof rawType === "string") resolved = rawType;
        else if (typeof rawType === "number") {
          var idx = Math.round(rawType);
          if (idx >= 1 && idx <= noteTypes.length) resolved = String(noteTypes[idx - 1]);
          else if (idx !== 0 && noteTypes[idx] != null) resolved = String(noteTypes[idx]);
        }
        collected.push({
          id: FC.nextId(),
          strumTimeMs: t,
          lane: isPlayer ? dir + 4 : dir,
          sustainLengthMs: sLen,
          noteType: resolved
        });
      });
    });

    var codenameEvents = (Array.isArray(root.events) ? root.events : []).map(function (ev) {
      var params = Array.isArray(ev.params) ? ev.params : [];
      return {
        id: FC.nextId(),
        timeMs: Number(ev.time != null ? ev.time : (ev.t || 0)),
        eventName: String(ev.name || ev.e || "Custom Event"),
        value1: params[0] != null ? String(params[0]) : "",
        value2: params[1] != null ? String(params[1]) : ""
      };
    }).sort(function (a, b) { return a.timeMs - b.timeMs; });

    return FC.makeChartHelpers({
      songName: root.song || root.songName || "Codename Chart",
      bpm: bpm,
      speed: speed,
      needsVoices: true,
      player1: player1,
      player2: player2,
      gfVersion: gfVersion,
      stage: stage,
      sourceEngine: "CODENAME",
      activeDifficulty: "hard",
      availableDifficulties: ["hard"],
      sections: sliceNotesIntoSections(collected, bpm),
      events: codenameEvents
    });
  }

  function parseVSliceChart(root, preferredDifficulty, metadata) {
    var notesByDiff = root.notes || {};
    var diffs = Object.keys(notesByDiff);
    if (!diffs.length) diffs = ["hard"];
    var chosenDiff = preferredDifficulty && notesByDiff[preferredDifficulty] ? preferredDifficulty : (notesByDiff.hard ? "hard" : (notesByDiff.normal ? "normal" : diffs[0]));

    var speed = 2.4;
    if (root.scrollSpeed && typeof root.scrollSpeed === "object") {
      speed = Number(root.scrollSpeed[chosenDiff] != null ? root.scrollSpeed[chosenDiff] : (root.scrollSpeed.default || 2.4));
    } else if (typeof root.scrollSpeed === "number") {
      speed = root.scrollSpeed;
    }
    speed = Math.max(0.2, Math.min(10, speed));

    var bpm = metadata ? metadata.bpm : Math.max(20, Number(root.bpm || 120));
    var rawNotes = Array.isArray(notesByDiff[chosenDiff]) ? notesByDiff[chosenDiff] : [];
    var notes = rawNotes
      .filter(function (item) { return item && typeof item === "object"; })
      .map(function (obj) {
        var t = Number(obj.t != null ? obj.t : (obj.time || 0));
        var d = ((Math.round(Number(obj.d != null ? obj.d : (obj.id || 0))) % 8) + 8) % 8;
        var l = Math.max(0, Number(obj.l != null ? obj.l : (obj.sLen || 0)));
        var k = typeof obj.k === "string" ? obj.k : "";
        return {
          id: FC.nextId(),
          strumTimeMs: t,
          lane: d < 4 ? d + 4 : d - 4,
          sustainLengthMs: l,
          noteType: k
        };
      })
      .sort(function (a, b) { return a.strumTimeMs - b.strumTimeMs; });

    var verStr = String(root.version || "");
    var isPSlice = Object.prototype.hasOwnProperty.call(root, "song") || verStr.toLowerCase().indexOf("p") >= 0;

    var vsliceEvents = (Array.isArray(root.events) ? root.events : []).map(function (ev) {
      var v = ev.v && typeof ev.v === "object" ? ev.v : {};
      return {
        id: FC.nextId(),
        timeMs: Number(ev.t || 0),
        eventName: String(ev.e || "Add Camera Zoom"),
        value1: String(v.value1 != null ? v.value1 : (v.target || v.num || (typeof ev.v === "string" ? ev.v : ""))),
        value2: String(v.value2 != null ? v.value2 : (v.char || ""))
      };
    }).sort(function (a, b) { return a.timeMs - b.timeMs; });

    return FC.makeChartHelpers({
      songName: (metadata && metadata.songName) || root.songName || root.song || "V-Slice Chart",
      bpm: bpm,
      speed: speed,
      needsVoices: true,
      player1: (metadata && metadata.player1) || "bf",
      player2: (metadata && metadata.player2) || "dad",
      gfVersion: (metadata && metadata.gfVersion) || "gf",
      stage: (metadata && metadata.stage) || "stage",
      sourceEngine: isPSlice ? "P_SLICE" : "V_SLICE",
      activeDifficulty: chosenDiff,
      availableDifficulties: diffs,
      sections: sliceNotesIntoSections(notes, bpm),
      events: vsliceEvents
    });
  }

  function parseSectionBasedChart(root) {
    var songObj = root.song && typeof root.song === "object" && !Array.isArray(root.song) ? root.song : root;
    var rootFormat = String(root.format || songObj.format || "").toLowerCase();
    var rawSections = Array.isArray(songObj.notes) ? songObj.notes : [];
    var hasSectionBeats = rawSections.some(function (s) { return s && Object.prototype.hasOwnProperty.call(s, "sectionBeats"); });
    var hasForever = Object.prototype.hasOwnProperty.call(songObj, "assetModifier");
    var hasKade = Object.prototype.hasOwnProperty.call(songObj, "chartVersion") || (!hasSectionBeats && Object.prototype.hasOwnProperty.call(songObj, "validScore"));

    var detected = "PSYCH";
    if (rootFormat.indexOf("nightmare") >= 0 || Object.prototype.hasOwnProperty.call(songObj, "nightmare")) detected = "NIGHTMARE";
    else if (rootFormat.indexOf("p_slice") >= 0 || rootFormat.indexOf("pslice") >= 0) detected = "P_SLICE";
    else if (hasForever) detected = "FOREVER";
    else if (hasKade && rootFormat.indexOf("psych") < 0) detected = "KADE";

    var songName = String(songObj.song || "Imported Chart");
    var bpm = Math.max(20, Number(songObj.bpm || 120));
    var speed = Math.max(0.2, Math.min(10, Number(songObj.speed || 2.4)));
    var needsVoices = songObj.needsVoices !== false;
    var player1 = String(songObj.player1 || "bf");
    var player2 = String(songObj.player2 || "dad");
    var gfVersion = String(songObj.gfVersion || songObj.player3 || "gf");
    var stage = String(songObj.stage || "stage");

    var activeBpm = bpm;
    var sections = [];

    rawSections.forEach(function (secObj, idx) {
      if (!secObj || typeof secObj !== "object") return;
      var mustHit = secObj.mustHitSection !== false;
      var changeBpm = Boolean(secObj.changeBPM);
      var secBpm = Math.max(20, Number(secObj.bpm || activeBpm));
      if (changeBpm) activeBpm = secBpm;

      var sectionBeats = secObj.sectionBeats != null ? Math.max(0.5, Number(secObj.sectionBeats)) : Math.max(1, Math.round(Number(secObj.lengthInSteps || 16))) / 4;
      var lengthInSteps = Math.round(Number(secObj.lengthInSteps || sectionBeats * 4));
      var altAnim = Boolean(secObj.altAnim);
      var rawNotes = Array.isArray(secObj.sectionNotes) ? secObj.sectionNotes : [];
      var secNotes = [];

      rawNotes.forEach(function (arr) {
        if (!Array.isArray(arr) || arr.length < 2) return;
        var t = Number(arr[0] || 0);
        var rawD = Math.round(Number(arr[1] || 0));
        if (rawD < 0) return;
        var sus = arr.length >= 3 ? Math.max(0, Number(arr[2] || 0)) : 0;
        var nType = "";
        if (arr.length >= 4 && arr[3] != null) {
          if (typeof arr[3] === "string") nType = arr[3];
          else if (typeof arr[3] === "number") {
            var num = Math.round(arr[3]);
            if (num === 1) nType = "Alt Animation";
            else if (num === 2) nType = "Hurt Note";
            else if (num === 3) nType = "No Animation";
            else if (num !== 0) nType = String(num);
          }
        }
        secNotes.push({
          id: FC.nextId(),
          strumTimeMs: t,
          lane: psychNoteDataToUnifiedLane(rawD, mustHit),
          sustainLengthMs: sus,
          noteType: nType
        });
      });

      secNotes.sort(function (a, b) { return a.strumTimeMs - b.strumTimeMs; });
      sections.push({
        index: idx,
        sectionBeats: sectionBeats,
        lengthInSteps: lengthInSteps,
        mustHitSection: mustHit,
        changeBpm: changeBpm,
        bpm: secBpm,
        altAnim: altAnim,
        notes: secNotes
      });
    });

    if (!sections.length) {
      sections.push({ index: 0, sectionBeats: 4, lengthInSteps: 16, mustHitSection: true, changeBpm: false, bpm: bpm, altAnim: false, notes: [] });
    }

    var rawEvents = Array.isArray(songObj.events) ? songObj.events : (Array.isArray(root.events) ? root.events : []);
    var parsedEvents = [];
    rawEvents.forEach(function (pair) {
      if (!Array.isArray(pair) || pair.length < 2 || !Array.isArray(pair[1])) return;
      var t = Number(pair[0] || 0);
      pair[1].forEach(function (sub) {
        if (!Array.isArray(sub) || !sub[0]) return;
        parsedEvents.push({
          id: FC.nextId(),
          timeMs: t,
          eventName: String(sub[0]),
          value1: sub[1] != null ? String(sub[1]) : "",
          value2: sub[2] != null ? String(sub[2]) : ""
        });
      });
    });
    parsedEvents.sort(function (a, b) { return a.timeMs - b.timeMs; });

    return FC.makeChartHelpers({
      songName: songName,
      bpm: bpm,
      speed: speed,
      needsVoices: needsVoices,
      player1: player1,
      player2: player2,
      gfVersion: gfVersion,
      stage: stage,
      sourceEngine: detected,
      activeDifficulty: "hard",
      availableDifficulties: ["hard"],
      sections: sections,
      events: parsedEvents
    });
  }

  function parseChart(rawJson, preferredDifficulty, vSliceMetadata) {
    var cleaned = rawJson.trim().replace(/^\uFEFF/, "");
    var root = JSON.parse(cleaned);
    if (!root || typeof root !== "object") throw new Error("Chart JSON root must be an object.");
    if (root.codenameChart === true || Array.isArray(root.strumLines)) {
      return parseCodenameChart(root);
    }
    if (root.notes && typeof root.notes === "object" && !Array.isArray(root.notes)) {
      return parseVSliceChart(root, preferredDifficulty, vSliceMetadata);
    }
    return parseSectionBasedChart(root);
  }

  function exportVSliceChartJson(chart) {
    var diff = chart.activeDifficulty || "hard";
    var allNotes = chart.allNotesSorted();
    var speedObj = {};
    speedObj[diff] = Number(chart.speed.toFixed(3));
    var notesMap = {};
    notesMap[diff] = allNotes.map(function (n) {
      var obj = {
        t: Number(n.strumTimeMs.toFixed(3)),
        d: n.lane >= 4 ? n.lane - 4 : n.lane + 4,
        l: Number((n.sustainLengthMs || 0).toFixed(3))
      };
      if (n.noteType) obj.k = n.noteType;
      return obj;
    });
    var vEvents = (chart.events || []).slice().sort(function (a, b) { return a.timeMs - b.timeMs; }).map(function (ev) {
      return { t: Number(ev.timeMs.toFixed(3)), e: ev.eventName, v: { value1: ev.value1 || "", value2: ev.value2 || "" } };
    });
    return JSON.stringify({ version: "2.0.0", scrollSpeed: speedObj, events: vEvents, notes: notesMap }, null, 2);
  }

  function exportVSliceMetadataJson(chart) {
    var diff = chart.activeDifficulty || "hard";
    return JSON.stringify({
      version: "2.2.4",
      songName: chart.songName,
      artist: "FunkinChart Studio",
      charter: "FunkinChart",
      playData: {
        difficulties: [diff],
        characters: { player: chart.player1, girlfriend: chart.gfVersion, opponent: chart.player2 },
        stage: chart.stage,
        noteStyle: "funkin"
      },
      timeChanges: [{ t: 0, b: 0, bpm: Number(chart.bpm.toFixed(3)), n: 4, d: 4, bt: [4, 4, 4, 4] }]
    }, null, 2);
  }

  function exportCodenameChartJson(chart) {
    var allNotes = chart.allNotesSorted();
    var customTypes = [];
    allNotes.forEach(function (n) {
      if (n.noteType && customTypes.indexOf(n.noteType) < 0) customTypes.push(n.noteType);
    });
    function mapNotes(list) {
      return list.map(function (n) {
        return {
          time: Number(n.strumTimeMs.toFixed(3)),
          id: n.lane % 4,
          sLen: Number((n.sustainLengthMs || 0).toFixed(3)),
          type: n.noteType ? customTypes.indexOf(n.noteType) + 1 : 0
        };
      });
    }
    var cnEvents = (chart.events || []).slice().sort(function (a, b) { return a.timeMs - b.timeMs; }).map(function (ev) {
      return { time: Number(ev.timeMs.toFixed(3)), name: ev.eventName, params: [ev.value1 || "", ev.value2 || ""] };
    });
    return JSON.stringify({
      codenameChart: true,
      song: chart.songName,
      bpm: Number(chart.bpm.toFixed(3)),
      scrollSpeed: Number(chart.speed.toFixed(3)),
      stage: chart.stage,
      noteTypes: customTypes,
      strumLines: [
        { type: 0, position: "opponent", characters: [chart.player2], notes: mapNotes(allNotes.filter(function (n) { return n.lane < 4; })) },
        { type: 1, position: "boyfriend", characters: [chart.player1], notes: mapNotes(allNotes.filter(function (n) { return n.lane >= 4; })) }
      ],
      events: cnEvents
    }, null, 2);
  }

  function exportSectionBasedJson(chart, targetEngine) {
    var formatTags = {
      P_SLICE: "p_slice_v1",
      NIGHTMARE: "nightmare_v1",
      FOREVER: "forever_v1",
      KADE: "kade_legacy",
      PSYCH: "psych_v1"
    };
    var song = {
      song: chart.songName,
      bpm: Number(chart.bpm.toFixed(3)),
      speed: Number(chart.speed.toFixed(3)),
      needsVoices: chart.needsVoices,
      player1: chart.player1,
      player2: chart.player2
    };
    if (targetEngine === "FOREVER") {
      song.assetModifier = "base";
    } else {
      song.gfVersion = chart.gfVersion;
      song.stage = chart.stage;
    }
    if (targetEngine === "KADE") song.chartVersion = "KE1.8";
    song.validScore = true;
    song.notes = chart.sections.map(function (sec) {
      var sorted = sec.notes.slice().sort(function (a, b) { return a.strumTimeMs - b.strumTimeMs; });
      var outSec = {
        sectionNotes: sorted.map(function (n) {
          var row = [
            Number(n.strumTimeMs.toFixed(3)),
            unifiedLaneToPsychNoteData(n.lane, sec.mustHitSection),
            Number((n.sustainLengthMs || 0).toFixed(3))
          ];
          if (n.noteType) {
            if (targetEngine === "KADE") {
              var id = n.noteType.toLowerCase().indexOf("alt") >= 0 ? 1 : (n.noteType.toLowerCase().indexOf("hurt") >= 0 ? 2 : 0);
              if (id > 0) row.push(id);
            } else {
              row.push(n.noteType);
            }
          }
          return row;
        })
      };
      if (targetEngine !== "KADE") outSec.sectionBeats = sec.sectionBeats;
      outSec.lengthInSteps = sec.sectionBeats > 0 ? Math.max(1, Math.round(sec.sectionBeats * 4)) : sec.lengthInSteps;
      outSec.mustHitSection = sec.mustHitSection;
      outSec.bpm = Number(sec.bpm.toFixed(3));
      outSec.changeBPM = sec.changeBpm;
      outSec.altAnim = sec.altAnim;
      return outSec;
    });
    var evMap = {};
    (chart.events || []).slice().sort(function (a, b) { return a.timeMs - b.timeMs; }).forEach(function (ev) {
      var tKey = String(Number(ev.timeMs.toFixed(3)));
      if (!evMap[tKey]) evMap[tKey] = [];
      evMap[tKey].push([ev.eventName, ev.value1 || "", ev.value2 || ""]);
    });
    song.events = Object.keys(evMap).map(function (tKey) {
      return [Number(tKey), evMap[tKey]];
    });
    return JSON.stringify({ song: song, format: formatTags[targetEngine] || "psych_v1" }, null, 2);
  }

  function exportChart(chart, targetEngine) {
    if (targetEngine === "V_SLICE") return exportVSliceChartJson(chart);
    if (targetEngine === "CODENAME") return exportCodenameChartJson(chart);
    return exportSectionBasedJson(chart, targetEngine);
  }

  function exportPsychLuaModchart(chart, events) {
    var luaEase = {
      LINEAR: "linear",
      SINE_IN_OUT: "sineInOut",
      QUAD_OUT: "quadOut",
      CUBIC_IN_OUT: "cubeInOut",
      BACK_OUT: "backOut",
      ELASTIC_OUT: "elasticOut",
      BOUNCE_OUT: "bounceOut"
    };
    var lines = [
      "-- Generated by FunkinChart Studio (Psych / P-Slice / Nightmare Lua Modchart)",
      "-- Song: " + chart.songName + " | BPM: " + chart.bpm,
      "local defaultStrumX = {}",
      "local defaultStrumY = {}",
      "",
      "function onSongStart()",
      "  for i = 0, 7 do",
      "    defaultStrumX[i] = getPropertyFromGroup('strumLineNotes', i, 'x')",
      "    defaultStrumY[i] = getPropertyFromGroup('strumLineNotes', i, 'y')",
      "  end",
      "end",
      "",
      "function onStepHit()"
    ];
    events.forEach(function (ev, idx) {
      var lanes = FC.effectiveLanesForEvent ? FC.effectiveLanesForEvent(ev) : [];
      var durSec = (Math.max(0.05, ev.endStep - ev.startStep) * (FC.stepCrochetMs(chart.bpm) / 1000)).toFixed(3);
      var ease = luaEase[ev.easing] || "linear";
      lines.push("  if curStep == " + Math.round(ev.startStep) + " then -- " + ev.name);
      if (ev.scrollMode && ev.scrollMode !== "INHERIT") {
        lines.push("    setPropertyFromClass('ClientPrefs', 'downScroll', " + (ev.scrollMode === "DOWNSCROLL" ? "true" : "false") + ")");
      }
      if (ev.middlescrollMode && ev.middlescrollMode !== "INHERIT") {
        lines.push("    setPropertyFromClass('ClientPrefs', 'middleScroll', " + (ev.middlescrollMode === "MIDDLESCROLL" ? "true" : "false") + ")");
      }
      lanes.forEach(function (lane) {
        var tag = "fc_" + idx + "_" + lane;
        var sign = (ev.mutualMirror && lane >= 4) ? -1 : 1;
        if (ev.offsetX) lines.push("    noteTweenX('" + tag + "_x', " + lane + ", defaultStrumX[" + lane + "] + " + (ev.offsetX * sign) + ", " + durSec + ", '" + ease + "')");
        if (ev.offsetY) lines.push("    noteTweenY('" + tag + "_y', " + lane + ", defaultStrumY[" + lane + "] + " + ev.offsetY + ", " + durSec + ", '" + ease + "')");
        if (ev.angleDeg) lines.push("    noteTweenAngle('" + tag + "_ang', " + lane + ", " + (ev.angleDeg * sign) + ", " + durSec + ", '" + ease + "')");
        var strumAlpha = ev.strumsVisible === false ? 0 : (ev.alpha != null ? ev.alpha : 1);
        if (strumAlpha !== 1) lines.push("    noteTweenAlpha('" + tag + "_a', " + lane + ", " + strumAlpha + ", " + durSec + ", '" + ease + "')");
        if (ev.notesVisible === false) {
          lines.push("    -- Hide notes on lane " + lane + " (noteAlpha = 0)");
        } else if (ev.noteAlpha != null && ev.noteAlpha !== 1) {
          lines.push("    -- Set note opacity on lane " + lane + " to " + ev.noteAlpha);
        }
      });
      lines.push("  end");
    });
    lines.push("end");
    return lines.join("\n");
  }

  function parseEventsJson(rawJson) {
    var cleaned = rawJson.trim().replace(/^\uFEFF/, "");
    var parsed = JSON.parse(cleaned);
    var out = [];

    function pushPsychArray(arr) {
      arr.forEach(function (pair) {
        if (!Array.isArray(pair) || pair.length < 2) return;
        var t = Number(pair[0] || 0);
        if (Array.isArray(pair[1])) {
          pair[1].forEach(function (sub) {
            if (!Array.isArray(sub) || !sub[0]) return;
            out.push({
              id: FC.nextId(),
              timeMs: t,
              eventName: String(sub[0]),
              value1: sub[1] != null ? String(sub[1]) : "",
              value2: sub[2] != null ? String(sub[2]) : ""
            });
          });
        } else if (typeof pair[1] === "string") {
          out.push({
            id: FC.nextId(),
            timeMs: t,
            eventName: pair[1],
            value1: pair[2] != null ? String(pair[2]) : "",
            value2: pair[3] != null ? String(pair[3]) : ""
          });
        }
      });
    }

    function pushObjectArray(arr) {
      arr.forEach(function (ev) {
        if (!ev || typeof ev !== "object") return;
        if (Array.isArray(ev)) {
          pushPsychArray([ev]);
          return;
        }
        var t = Number(ev.time != null ? ev.time : (ev.t != null ? ev.t : (ev.timeMs || 0)));
        var name = ev.name || ev.e || ev.eventName;
        if (!name) return;
        var v1 = "";
        var v2 = "";
        if (Array.isArray(ev.params)) {
          v1 = ev.params[0] != null ? String(ev.params[0]) : "";
          v2 = ev.params[1] != null ? String(ev.params[1]) : "";
        } else if (ev.v && typeof ev.v === "object") {
          v1 = String(ev.v.value1 != null ? ev.v.value1 : (ev.v.target || ev.v.num || ""));
          v2 = String(ev.v.value2 != null ? ev.v.value2 : (ev.v.char || ""));
        } else {
          v1 = ev.value1 != null ? String(ev.value1) : (ev.v != null ? String(ev.v) : "");
          v2 = ev.value2 != null ? String(ev.value2) : "";
        }
        out.push({
          id: FC.nextId(),
          timeMs: t,
          eventName: String(name),
          value1: v1,
          value2: v2
        });
      });
    }

    if (Array.isArray(parsed)) {
      pushObjectArray(parsed);
    } else if (parsed && typeof parsed === "object") {
      var songObj = parsed.song && typeof parsed.song === "object" && !Array.isArray(parsed.song) ? parsed.song : parsed;
      var rawEvents = Array.isArray(songObj.events) ? songObj.events : (Array.isArray(parsed.events) ? parsed.events : null);
      if (!rawEvents) throw new Error("No events array found in events.json");
      pushObjectArray(rawEvents);
    } else {
      throw new Error("Invalid events.json root");
    }

    if (!out.length) throw new Error("No valid events found in events.json");
    return out.sort(function (a, b) { return a.timeMs - b.timeMs; });
  }

  function exportEventsJson(chart) {
    var evMap = {};
    (chart.events || []).slice().sort(function (a, b) { return a.timeMs - b.timeMs; }).forEach(function (ev) {
      var tKey = String(Number(ev.timeMs.toFixed(3)));
      if (!evMap[tKey]) evMap[tKey] = [];
      evMap[tKey].push([ev.eventName, ev.value1 || "", ev.value2 || ""]);
    });
    var packed = Object.keys(evMap).map(function (tKey) {
      return [Number(tKey), evMap[tKey]];
    });
    return JSON.stringify({ song: { events: packed } }, null, 2);
  }

  FC.ENGINES = ENGINES;
  FC.engineMeta = engineMeta;
  FC.parseChart = parseChart;
  FC.parseEventsJson = parseEventsJson;
  FC.exportEventsJson = exportEventsJson;
  FC.parseVSliceMetadata = parseVSliceMetadata;
  FC.exportChart = exportChart;
  FC.exportVSliceMetadataJson = exportVSliceMetadataJson;
  FC.exportPsychLuaModchart = exportPsychLuaModchart;
  FC.sliceNotesIntoSections = sliceNotesIntoSections;
})(window.FunkinChart = window.FunkinChart || {});
