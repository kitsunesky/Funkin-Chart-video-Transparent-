(function (FC) {
  "use strict";

  var NOTESKIN_PRESETS = [
    { id: "AUTO", label: "Auto (All)" },
    { id: "PSYCH", label: "Psych / P-Slice" },
    { id: "V_SLICE", label: "V-Slice" },
    { id: "CODENAME", label: "Codename" },
    { id: "KADE", label: "Kade" },
    { id: "FOREVER", label: "Forever" },
    { id: "NIGHTMARE", label: "Nightmare" }
  ];

  var DIRECTIONS = ["left", "down", "up", "right"];
  var COLORS = { left: "purple", down: "blue", up: "green", right: "red" };

  function parseSparrowXml(rawXml, preset) {
    preset = preset || "AUTO";
    var cleaned = rawXml.trim().replace(/^\uFEFF/, "");
    var doc = new DOMParser().parseFromString(cleaned, "application/xml");
    var atlasEl = doc.querySelector("TextureAtlas");
    if (!atlasEl) throw new Error("Missing <TextureAtlas> root tag in Sparrow XML.");

    var imagePathHint = atlasEl.getAttribute("imagePath") || null;
    var nodes = doc.querySelectorAll("SubTexture");
    var subTextures = [];

    nodes.forEach(function (el) {
      var name = el.getAttribute("name");
      var x = parseInt(el.getAttribute("x"), 10);
      var y = parseInt(el.getAttribute("y"), 10);
      var w = parseInt(el.getAttribute("width"), 10);
      var h = parseInt(el.getAttribute("height"), 10);
      if (!name || isNaN(x) || isNaN(y) || !w || !h) return;

      var fx = parseInt(el.getAttribute("frameX"), 10);
      var fy = parseInt(el.getAttribute("frameY"), 10);
      var fw = parseInt(el.getAttribute("frameWidth"), 10);
      var fh = parseInt(el.getAttribute("frameHeight"), 10);

      subTextures.push({
        name: name,
        x: x,
        y: y,
        width: w,
        height: h,
        frameX: isNaN(fx) ? 0 : fx,
        frameY: isNaN(fy) ? 0 : fy,
        frameWidth: Math.max(1, isNaN(fw) ? w : fw),
        frameHeight: Math.max(1, isNaN(fh) ? h : fh),
        rotated: String(el.getAttribute("rotated") || "").toLowerCase() === "true"
      });
    });

    if (!subTextures.length) throw new Error("No <SubTexture> entries found in Sparrow XML.");

    var grouped = {};
    var normalized = {};
    subTextures.forEach(function (st) {
      var prefix = st.name.replace(/\d+$/, "").trim().toLowerCase();
      if (!grouped[prefix]) grouped[prefix] = [];
      grouped[prefix].push(st);

      var norm = prefix.replace(/[_-]+/g, " ").replace(/\s+/g, " ").trim();
      if (!normalized[norm]) normalized[norm] = [];
      normalized[norm].push(st);
    });

    Object.keys(grouped).forEach(function (k) { grouped[k].sort(function (a, b) { return a.name.localeCompare(b.name); }); });
    Object.keys(normalized).forEach(function (k) { normalized[k].sort(function (a, b) { return a.name.localeCompare(b.name); }); });

    function findAnim(candidates) {
      for (var i = 0; i < candidates.length; i++) {
        var c = candidates[i].toLowerCase();
        if (grouped[c] && grouped[c].length) return grouped[c];
        if (normalized[c] && normalized[c].length) return normalized[c];
      }
      for (var j = 0; j < candidates.length; j++) {
        var key = candidates[j].toLowerCase();
        var keys = Object.keys(normalized);
        for (var m = 0; m < keys.length; m++) {
          if (keys[m].indexOf(key) >= 0 && normalized[keys[m]].length) return normalized[keys[m]];
        }
      }
      return [];
    }

    var byDirection = {};
    DIRECTIONS.forEach(function (dirName) {
      var colorName = COLORS[dirName];
      var foreverIdle = ["static " + dirName, dirName + " static", "receptor " + dirName, "strum " + dirName];
      var vSliceIdle = ["static" + dirName, "arrow" + dirName, "static " + dirName, "receptor" + dirName];
      var stdIdle = ["arrow" + dirName, "arrow static " + dirName, dirName + " static", "static " + dirName, "receptor " + dirName];
      var idleCandidates = preset === "FOREVER" ? foreverIdle.concat(stdIdle) : (preset === "V_SLICE" ? vSliceIdle.concat(stdIdle) : stdIdle.concat(foreverIdle, vSliceIdle));

      var pressCandidates = [dirName + " press", "press " + dirName, "arrow" + dirName + " press", "press" + dirName, colorName + " press"];
      var confirmCandidates = [dirName + " confirm", "confirm " + dirName, "arrow" + dirName + " confirm", "confirm" + dirName, colorName + " confirm"];

      var foreverNote = ["note " + dirName, dirName + " note", colorName, colorName + " alone"];
      var vSliceNote = ["note" + dirName, colorName, "note " + dirName, dirName + " note"];
      var stdNote = [colorName, colorName + " alone", dirName + " note", "note " + dirName, dirName + " arrow", "arrow " + dirName];
      var noteCandidates = preset === "FOREVER" ? foreverNote.concat(stdNote) : (preset === "V_SLICE" ? vSliceNote.concat(stdNote) : stdNote.concat(foreverNote, vSliceNote));

      var holdPieceCandidates = [colorName + " hold piece", dirName + " hold piece", colorName + " hold", dirName + " hold", "hold piece " + dirName, "hold" + dirName];
      var holdEndCandidates = [];
      if (dirName === "left") holdEndCandidates.push("pruple end hold");
      holdEndCandidates.push(colorName + " hold end", colorName + " end hold", dirName + " hold end", dirName + " end hold", "hold end " + dirName, "holdend" + dirName, dirName + " tail", colorName + " tail");

      byDirection[dirName] = {
        idleReceptor: findAnim(idleCandidates),
        pressReceptor: findAnim(pressCandidates),
        confirmReceptor: findAnim(confirmCandidates),
        noteArrow: findAnim(noteCandidates),
        holdPiece: findAnim(holdPieceCandidates),
        holdEnd: findAnim(holdEndCandidates)
      };
    });

    var detectedNotes = DIRECTIONS.filter(function (d) { return byDirection[d].noteArrow.length > 0; }).length;
    var detectedReceptors = DIRECTIONS.filter(function (d) { return byDirection[d].idleReceptor.length > 0; }).length;

    return {
      subTextures: subTextures,
      byDirection: byDirection,
      imagePathHint: imagePathHint,
      enginePreset: preset,
      detectedNotes: detectedNotes,
      detectedReceptors: detectedReceptors
    };
  }

  function frameAt(frames, timeMs, fps) {
    if (!frames || !frames.length) return null;
    if (frames.length === 1) return frames[0];
    var idx = ((Math.floor((timeMs / 1000) * (fps || 24)) % frames.length) + frames.length) % frames.length;
    return frames[idx];
  }

  FC.NOTESKIN_PRESETS = NOTESKIN_PRESETS;
  FC.parseSparrowXml = parseSparrowXml;
  FC.frameAt = frameAt;
})(window.FunkinChart = window.FunkinChart || {});
