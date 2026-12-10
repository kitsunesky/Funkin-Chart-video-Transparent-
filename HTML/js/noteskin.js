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

  function parseRawSubTextures(rawXml) {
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
    return { imagePathHint: imagePathHint, subTextures: subTextures };
  }

  function groupSubTextures(subTextures) {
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
    return { grouped: grouped, normalized: normalized };
  }

  function findAnim(grouped, normalized, candidates) {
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

  function parseSparrowXml(rawXml, preset) {
    preset = preset || "AUTO";
    var parsed = parseRawSubTextures(rawXml);
    var groups = groupSubTextures(parsed.subTextures);
    var grouped = groups.grouped;
    var normalized = groups.normalized;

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
        idleReceptor: findAnim(grouped, normalized, idleCandidates),
        pressReceptor: findAnim(grouped, normalized, pressCandidates),
        confirmReceptor: findAnim(grouped, normalized, confirmCandidates),
        noteArrow: findAnim(grouped, normalized, noteCandidates),
        holdPiece: findAnim(grouped, normalized, holdPieceCandidates),
        holdEnd: findAnim(grouped, normalized, holdEndCandidates)
      };
    });

    var detectedNotes = DIRECTIONS.filter(function (d) { return byDirection[d].noteArrow.length > 0; }).length;
    var detectedReceptors = DIRECTIONS.filter(function (d) { return byDirection[d].idleReceptor.length > 0; }).length;

    return {
      subTextures: parsed.subTextures,
      byDirection: byDirection,
      imagePathHint: parsed.imagePathHint,
      enginePreset: preset,
      detectedNotes: detectedNotes,
      detectedReceptors: detectedReceptors
    };
  }

  function parseSplashXml(rawXml) {
    var parsed = parseRawSubTextures(rawXml);
    var groups = groupSubTextures(parsed.subTextures);
    var grouped = groups.grouped;
    var normalized = groups.normalized;

    var byDirection = {};
    DIRECTIONS.forEach(function (dirName) {
      var colorName = COLORS[dirName];
      var candidates = [
        "note splash " + colorName + " 1",
        "note splash " + colorName + " 2",
        "note splash " + colorName,
        colorName + " splash",
        "splash " + colorName,
        "note splash " + dirName + " 1",
        "note splash " + dirName,
        dirName + " splash",
        "splash " + dirName,
        colorName,
        dirName
      ];
      var exact = findAnim(grouped, normalized, candidates);
      if (!exact.length) {
        var keys = Object.keys(normalized);
        for (var i = 0; i < keys.length; i++) {
          if (keys[i].indexOf("splash") >= 0 && normalized[keys[i]].length) {
            exact = normalized[keys[i]];
            break;
          }
        }
      }
      byDirection[dirName] = exact;
    });

    var detectedDirs = DIRECTIONS.filter(function (d) { return byDirection[d].length > 0; }).length;
    return {
      byDirection: byDirection,
      totalFrames: parsed.subTextures.length,
      detectedDirs: detectedDirs
    };
  }

  function splashFrameAt(customSplash, dirName, progress) {
    if (!customSplash || !customSplash.byDirection) return null;
    var frames = customSplash.byDirection[dirName] || [];
    if (!frames.length) {
      for (var i = 0; i < DIRECTIONS.length; i++) {
        var cand = customSplash.byDirection[DIRECTIONS[i]];
        if (cand && cand.length) { frames = cand; break; }
      }
    }
    if (!frames.length) return null;
    var idx = Math.max(0, Math.min(frames.length - 1, Math.floor(Math.max(0, Math.min(0.999, progress)) * frames.length)));
    return frames[idx];
  }

  function frameAt(frames, timeMs, fps) {
    if (!frames || !frames.length) return null;
    if (frames.length === 1) return frames[0];
    var idx = ((Math.floor((timeMs / 1000) * (fps || 24)) % frames.length) + frames.length) % frames.length;
    return frames[idx];
  }

  function parseRatingPopupXml(rawXml) {
    var parsed = parseRawSubTextures(rawXml);
    var groups = groupSubTextures(parsed.subTextures);
    var grouped = groups.grouped;
    var normalized = groups.normalized;

    var sick = findAnim(grouped, normalized, ["sick", "rating sick", "judgement sick", "marvelous"]);
    var good = findAnim(grouped, normalized, ["good", "rating good", "judgement good"]);
    var bad = findAnim(grouped, normalized, ["bad", "rating bad", "judgement bad"]);
    var shit = findAnim(grouped, normalized, ["shit", "rating shit", "judgement shit", "awful"]);
    var miss = findAnim(grouped, normalized, ["miss", "rating miss", "judgement miss", "note miss"]);

    var digits = {};
    var detectedDigits = 0;
    for (var d = 0; d <= 9; d++) {
      var matches = parsed.subTextures.filter(function (st) {
        var raw = st.name.trim().toLowerCase();
        var base = raw
          .replace(/(\d)\d{4}$/, "$1")
          .replace(/[_ -]+\d{4}$/, "")
          .trim();
        return (
          base === "num" + d ||
          base === "num " + d ||
          base === "num_" + d ||
          base === "num-" + d ||
          base === "digit" + d ||
          base === "digit " + d ||
          base === "digit_" + d ||
          base === "combo" + d ||
          base === "combo " + d ||
          base === "combo_" + d ||
          base === String(d)
        );
      }).sort(function (a, b) { return a.name.localeCompare(b.name); });
      if (matches.length) {
        digits[d] = matches;
        detectedDigits++;
      }
    }

    var detectedRatings = [sick, good, bad, shit, miss].filter(function (arr) { return arr.length > 0; }).length;
    return {
      sick: sick,
      good: good,
      bad: bad,
      shit: shit,
      miss: miss,
      digits: digits,
      detectedRatings: detectedRatings,
      detectedDigits: detectedDigits,
      totalFrames: parsed.subTextures.length
    };
  }

  function ratingFrameForLabel(ratingPopup, label, ageMs) {
    if (!ratingPopup) return null;
    var key = String(label || "").toLowerCase();
    var preferred = key.indexOf("miss") >= 0
      ? (ratingPopup.miss && ratingPopup.miss.length ? ratingPopup.miss : ratingPopup.shit)
      : (key.indexOf("sick") >= 0 || key.indexOf("ready") >= 0
        ? ratingPopup.sick
        : (key.indexOf("good") >= 0
          ? ratingPopup.good
          : (key.indexOf("bad") >= 0 ? ratingPopup.bad : ratingPopup.shit)));
    var frames = preferred && preferred.length
      ? preferred
      : [ratingPopup.sick, ratingPopup.good, ratingPopup.bad, ratingPopup.shit, ratingPopup.miss].find(function (arr) { return arr && arr.length; }) || [];
    return frameAt(frames, Math.max(0, ageMs || 0), 24);
  }

  function ratingFrameForDigit(ratingPopup, digit, ageMs) {
    if (!ratingPopup || !ratingPopup.digits) return null;
    var frames = ratingPopup.digits[digit] || [];
    return frameAt(frames, Math.max(0, ageMs || 0), 24);
  }

  FC.NOTESKIN_PRESETS = NOTESKIN_PRESETS;
  FC.parseSparrowXml = parseSparrowXml;
  FC.parseSplashXml = parseSplashXml;
  FC.parseRatingPopupXml = parseRatingPopupXml;
  FC.splashFrameAt = splashFrameAt;
  FC.ratingFrameForLabel = ratingFrameForLabel;
  FC.ratingFrameForDigit = ratingFrameForDigit;
  FC.frameAt = frameAt;
})(window.FunkinChart = window.FunkinChart || {});
