(function (FC) {
  "use strict";

  function stepCrochetMs(bpm) {
    return 60000.0 / Math.max(1, bpm) / 4.0;
  }

  function nextId() {
    if (window.crypto && crypto.randomUUID) return crypto.randomUUID();
    return "fc_" + Math.random().toString(36).slice(2, 11);
  }

  function makeChartHelpers(chart) {
    chart.stepCrochetMs = function (b) {
      return stepCrochetMs(b || chart.bpm);
    };
    chart.allNotesSorted = function () {
      var out = [];
      for (var i = 0; i < chart.sections.length; i++) {
        var list = chart.sections[i].notes || [];
        for (var j = 0; j < list.length; j++) out.push(list[j]);
      }
      out.sort(function (a, b) {
        return a.strumTimeMs - b.strumTimeMs;
      });
      return out;
    };
    chart.sectionStartTimesMs = function () {
      var starts = [];
      var curTime = 0;
      var activeBpm = Math.max(1, chart.bpm);
      for (var i = 0; i < chart.sections.length; i++) {
        starts.push(curTime);
        var sec = chart.sections[i];
        if (sec.changeBpm && sec.bpm > 0) activeBpm = sec.bpm;
        var steps = sec.sectionBeats > 0 ? Math.max(1, Math.round(sec.sectionBeats * 4)) : Math.max(1, sec.lengthInSteps || 16);
        curTime += steps * stepCrochetMs(activeBpm);
      }
      return starts;
    };
    chart.totalDurationMs = function () {
      var curTime = 0;
      var activeBpm = Math.max(1, chart.bpm);
      for (var i = 0; i < chart.sections.length; i++) {
        var sec = chart.sections[i];
        if (sec.changeBpm && sec.bpm > 0) activeBpm = sec.bpm;
        var steps = sec.sectionBeats > 0 ? Math.max(1, Math.round(sec.sectionBeats * 4)) : Math.max(1, sec.lengthInSteps || 16);
        curTime += steps * stepCrochetMs(activeBpm);
      }
      var notes = chart.allNotesSorted();
      var maxNoteEnd = 0;
      for (var j = 0; j < notes.length; j++) {
        var end = notes[j].strumTimeMs + (notes[j].sustainLengthMs || 0) + 1500;
        if (end > maxNoteEnd) maxNoteEnd = end;
      }
      return Math.max(curTime, maxNoteEnd, 4000);
    };
    chart.bpmChangePoints = function () {
      var points = [{ t: 0, bpm: Math.max(1, chart.bpm) }];
      var starts = chart.sectionStartTimesMs();
      for (var i = 0; i < chart.sections.length; i++) {
        var s = chart.sections[i];
        if (s.changeBpm && s.bpm > 0) {
          points.push({ t: starts[i] || 0, bpm: Math.max(1, s.bpm) });
        }
      }
      var evs = chart.events || [];
      for (var j = 0; j < evs.length; j++) {
        var ev = evs[j];
        var name = String(ev.eventName || "").toLowerCase();
        if (name === "change bpm" || name === "bpm change") {
          var nextBpm = parseFloat(ev.value1);
          if (!isNaN(nextBpm) && nextBpm >= 20) {
            points.push({ t: Math.max(0, ev.timeMs || 0), bpm: Math.min(600, nextBpm) });
          }
        }
      }
      points.sort(function (a, b) { return a.t - b.t; });
      return points;
    };
    chart.timeToStep = function (timeMs) {
      var points = chart.bpmChangePoints();
      if (points.length <= 1) return timeMs / stepCrochetMs(Math.max(1, chart.bpm));
      var curTime = 0;
      var curStep = 0;
      var activeBpm = Math.max(1, chart.bpm);
      for (var i = 0; i < points.length; i++) {
        var pt = points[i];
        if (pt.t <= curTime + 0.001) {
          activeBpm = pt.bpm;
          continue;
        }
        var sMs = stepCrochetMs(activeBpm);
        if (timeMs <= pt.t) {
          return curStep + Math.max(0, (timeMs - curTime) / sMs);
        }
        curStep += (pt.t - curTime) / sMs;
        curTime = pt.t;
        activeBpm = pt.bpm;
      }
      return curStep + Math.max(0, (timeMs - curTime) / stepCrochetMs(activeBpm));
    };
    chart.effectiveBpmAt = function (timeMs) {
      var points = chart.bpmChangePoints();
      var activeBpm = Math.max(1, chart.bpm);
      for (var i = 0; i < points.length; i++) {
        if (points[i].t <= timeMs + 0.001) {
          activeBpm = points[i].bpm;
        } else {
          break;
        }
      }
      return activeBpm;
    };
    chart.sectionIndexAtTime = function (timeMs) {
      var starts = chart.sectionStartTimesMs();
      var idx = 0;
      for (var i = 0; i < starts.length; i++) {
        if (starts[i] <= timeMs + 0.5) idx = i;
        else break;
      }
      return idx;
    };
    return chart;
  }

  function buildFreshBeat() {
    var bpm = 120;
    var sMs = stepCrochetMs(bpm);
    var oppPattern = [
      [0, 0], [2, 0], [1, sMs * 2], [3, 0],
      [4, 0], [6, 0], [5, 0], [7, sMs * 2],
      [8, 0], [10, 0], [11, 0], [12, sMs * 3]
    ];
    var bfPattern = [
      [0, 0], [2, 0], [1, sMs * 2], [3, 0],
      [4, 0], [5, 0], [6, 0], [7, 0],
      [8, 0], [10, sMs * 2], [12, 0], [14, sMs * 2]
    ];
    var sections = [];
    for (var s = 0; s < 4; s++) {
      var mustHit = s % 2 === 1;
      var secStart = s * 16 * sMs;
      var notes = [];
      if (!mustHit) {
        oppPattern.forEach(function (pair, idx) {
          notes.push({ id: nextId(), strumTimeMs: secStart + pair[0] * sMs, lane: idx % 4, sustainLengthMs: pair[1], noteType: "" });
        });
      } else {
        bfPattern.forEach(function (pair, idx) {
          notes.push({ id: nextId(), strumTimeMs: secStart + pair[0] * sMs, lane: 4 + ((idx * 3 + 1) % 4), sustainLengthMs: pair[1], noteType: "" });
        });
      }
      sections.push({ index: s, sectionBeats: 4, lengthInSteps: 16, mustHitSection: mustHit, changeBpm: false, bpm: bpm, altAnim: false, notes: notes });
    }
    return {
      id: "fresh_beat",
      label: "Fresh Beat (120 BPM)",
      chart: makeChartHelpers({
        songName: "Fresh Beat",
        bpm: bpm,
        speed: 2.4,
        needsVoices: true,
        player1: "bf",
        player2: "dad",
        gfVersion: "gf",
        stage: "stage",
        sourceEngine: "PSYCH",
        activeDifficulty: "hard",
        availableDifficulties: ["hard"],
        sections: sections,
        events: [
          { id: nextId(), timeMs: sMs * 16, eventName: "Add Camera Zoom", value1: "0.04", value2: "0.04" },
          { id: nextId(), timeMs: sMs * 32, eventName: "Hey!", value1: "Both", value2: "" }
        ]
      }),
      modchartEvents: [
        {
          id: nextId(),
          name: "Intro Wave",
          target: "ALL",
          startStep: 16,
          endStep: 48,
          easing: "SINE_IN_OUT",
          behavior: "ACTIVE_WINDOW",
          offsetX: 0,
          offsetY: 0,
          waveAmpX: 0,
          waveAmpY: 20,
          waveSpeed: 1.25,
          drunkAmp: 0,
          angleDeg: 0,
          scaleX: 1,
          scaleY: 1,
          alpha: 1
        }
      ]
    };
  }

  function buildBopeeboPractice() {
    var bpm = 100;
    var sMs = stepCrochetMs(bpm);
    var steps = [0, 2, 4, 6, 8, 10, 12];
    var sections = [];
    for (var s = 0; s < 4; s++) {
      var mustHit = s % 2 === 1;
      var secStart = s * 16 * sMs;
      var laneBase = mustHit ? 4 : 0;
      var notes = steps.map(function (st, i) {
        return {
          id: nextId(),
          strumTimeMs: secStart + st * sMs,
          lane: laneBase + (i % 4),
          sustainLengthMs: st === 12 ? sMs * 3 : 0,
          noteType: st === 12 ? "Alt Animation" : ""
        };
      });
      sections.push({ index: s, sectionBeats: 4, lengthInSteps: 16, mustHitSection: mustHit, changeBpm: false, bpm: bpm, altAnim: false, notes: notes });
    }
    return {
      id: "bopeebo_practice",
      label: "Bopeebo Warmup (100 BPM)",
      chart: makeChartHelpers({
        songName: "Bopeebo Warmup",
        bpm: bpm,
        speed: 2.0,
        needsVoices: true,
        player1: "bf",
        player2: "dad",
        gfVersion: "gf",
        stage: "stage",
        sourceEngine: "PSYCH",
        activeDifficulty: "hard",
        availableDifficulties: ["hard"],
        sections: sections,
        events: []
      }),
      modchartEvents: []
    };
  }

  function buildBallisticModchart() {
    var bpm = 165;
    var sMs = stepCrochetMs(bpm);
    var dirs = [0, 1, 2, 3, 2, 1, 0, 3];
    var sections = [];
    for (var s = 0; s < 4; s++) {
      var mustHit = s >= 2;
      var secStart = s * 16 * sMs;
      var laneBase = mustHit ? 4 : 0;
      var notes = [];
      for (var st = 0; st < 16; st += 2) {
        var idx = st / 2;
        notes.push({
          id: nextId(),
          strumTimeMs: secStart + st * sMs,
          lane: laneBase + dirs[idx % 8],
          sustainLengthMs: st === 14 ? sMs * 2 : 0,
          noteType: ""
        });
      }
      sections.push({ index: s, sectionBeats: 4, lengthInSteps: 16, mustHitSection: mustHit, changeBpm: false, bpm: bpm, altAnim: false, notes: notes });
    }
    return {
      id: "ballistic_mod",
      label: "Modchart Showcase (165 BPM)",
      chart: makeChartHelpers({
        songName: "Modchart Showcase",
        bpm: bpm,
        speed: 3.1,
        needsVoices: true,
        player1: "bf",
        player2: "whitty",
        gfVersion: "gf",
        stage: "stage",
        sourceEngine: "PSYCH",
        activeDifficulty: "hard",
        availableDifficulties: ["hard"],
        sections: sections,
        events: [
          { id: nextId(), timeMs: sMs * 32, eventName: "Camera Flash", value1: "0.7", value2: "FFFFFF" },
          { id: nextId(), timeMs: sMs * 48, eventName: "Screen Shake", value1: "0.02", value2: "0.35" }
        ]
      }),
      modchartEvents: [
        {
          id: nextId(),
          name: "Opp Ghost Sway",
          target: "OPPONENT",
          startStep: 0,
          endStep: 32,
          easing: "SINE_IN_OUT",
          behavior: "ACTIVE_WINDOW",
          offsetX: 0,
          offsetY: 0,
          waveAmpX: 0,
          waveAmpY: 18,
          waveSpeed: 1.8,
          drunkAmp: 28,
          angleDeg: 0,
          scaleX: 1,
          scaleY: 1,
          alpha: 0.72
        },
        {
          id: nextId(),
          name: "360 Drop",
          target: "PLAYER",
          startStep: 28,
          endStep: 36,
          easing: "BACK_OUT",
          behavior: "TWEEN_HOLD",
          offsetX: 0,
          offsetY: 0,
          waveAmpX: 0,
          waveAmpY: 0,
          waveSpeed: 1.5,
          drunkAmp: 0,
          angleDeg: 360,
          scaleX: 1.12,
          scaleY: 1.12,
          alpha: 1
        },
        {
          id: nextId(),
          name: "Finisher Bounce",
          target: "ALL",
          startStep: 36,
          endStep: 64,
          easing: "ELASTIC_OUT",
          behavior: "ACTIVE_WINDOW",
          offsetX: 0,
          offsetY: 0,
          waveAmpX: 22,
          waveAmpY: 26,
          waveSpeed: 2.2,
          drunkAmp: 0,
          angleDeg: 0,
          scaleX: 1,
          scaleY: 1,
          alpha: 1
        }
      ]
    };
  }

  FC.nextId = nextId;
  FC.stepCrochetMs = stepCrochetMs;
  FC.makeChartHelpers = makeChartHelpers;
  FC.starterBundles = function () {
    return [buildFreshBeat(), buildBopeeboPractice(), buildBallisticModchart()];
  };
})(window.FunkinChart = window.FunkinChart || {});
