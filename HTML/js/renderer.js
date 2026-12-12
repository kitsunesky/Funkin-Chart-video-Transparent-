(function (FC) {
  "use strict";

  var DIR_NAMES = ["left", "down", "up", "right"];
  var DIR_COLORS = {
    left: "#C24B99",
    down: "#00FFFF",
    up: "#12FA05",
    right: "#F9393F"
  };
  var DIR_ROT_DEG = { left: -90, down: 180, up: 0, right: 90 };
  var UP_POINTS = [
    [0.0, -0.88],
    [0.86, 0.02],
    [0.4, 0.02],
    [0.4, 0.84],
    [-0.4, 0.84],
    [-0.4, 0.02],
    [-0.86, 0.02]
  ];

  function drawUnitArrow(ctx, scaleFactor) {
    ctx.beginPath();
    for (var i = 0; i < UP_POINTS.length; i++) {
      var x = UP_POINTS[i][0] * scaleFactor;
      var y = UP_POINTS[i][1] * scaleFactor;
      if (i === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    }
    ctx.closePath();
  }

  function drawRoundedRect(ctx, x, y, w, h, r) {
    var rad = Math.min(r, w / 2, h / 2);
    ctx.beginPath();
    ctx.moveTo(x + rad, y);
    ctx.lineTo(x + w - rad, y);
    ctx.quadraticCurveTo(x + w, y, x + w, y + rad);
    ctx.lineTo(x + w, y + h - rad);
    ctx.quadraticCurveTo(x + w, y + h, x + w - rad, y + h);
    ctx.lineTo(x + rad, y + h);
    ctx.quadraticCurveTo(x, y + h, x, y + h - rad);
    ctx.lineTo(x, y + rad);
    ctx.quadraticCurveTo(x, y, x + rad, y);
    ctx.closePath();
  }

  function drawSparrowSprite(ctx, sheetImg, sub, cx, cy, targetSize, angleDeg, scaleX, scaleY, alpha, isHurt) {
    var maxDim = Math.max(1, sub.frameWidth, sub.frameHeight);
    var normScale = targetSize / maxDim;

    ctx.save();
    ctx.globalAlpha = alpha;
    if (isHurt) ctx.filter = "hue-rotate(-45deg) saturate(1.9) brightness(0.75)";
    ctx.translate(cx, cy);
    ctx.rotate((angleDeg * Math.PI) / 180);
    ctx.scale(scaleX * normScale, scaleY * normScale);

    var left = -sub.frameWidth / 2 - sub.frameX;
    var top = -sub.frameHeight / 2 - sub.frameY;

    if (sub.rotated) {
      ctx.translate(left + sub.height / 2, top + sub.width / 2);
      ctx.rotate(Math.PI / 2);
      ctx.drawImage(sheetImg, sub.x, sub.y, sub.width, sub.height, -sub.width / 2, -sub.height / 2, sub.width, sub.height);
    } else {
      ctx.drawImage(sheetImg, sub.x, sub.y, sub.width, sub.height, left, top, sub.width, sub.height);
    }
    ctx.restore();
  }

  function drawHealthIcon(ctx, iconImg, cx, cy, size, isLosing, isWinning, forceSingleFrame, flipX) {
    var w = iconImg.width;
    var h = iconImg.height;
    var sx = 0;
    var sw = w;
    if (!forceSingleFrame) {
      var hasThree = w >= h * 2.65;
      var hasTwo = !hasThree && w >= h * 1.75;
      var count = hasThree ? 3 : (hasTwo ? 2 : 1);
      var frameIdx = count === 3 ? (isLosing ? 1 : (isWinning ? 2 : 0)) : (count === 2 ? (isLosing ? 1 : 0) : 0);
      sw = Math.max(1, Math.floor(w / count));
      sx = frameIdx * sw;
    }
    var aspect = sw / Math.max(1, h);
    var drawH = size;
    var drawW = drawH * aspect;

    ctx.save();
    ctx.translate(cx, cy);
    if (flipX) ctx.scale(-1, 1);
    ctx.drawImage(iconImg, sx, 0, sw, h, -drawW / 2, -drawH / 2, drawW, drawH);
    ctx.restore();
  }

  function drawIndividualSprite(ctx, img, cx, cy, targetHeight, alpha, angleDeg, scaleX, scaleY) {
    if (!img) return;
    var w = Math.max(1, img.width);
    var h = Math.max(1, img.height);
    var aspect = w / h;
    var drawH = targetHeight;
    var drawW = drawH * aspect;
    ctx.save();
    ctx.globalAlpha = Math.max(0, Math.min(1, alpha != null ? alpha : 1));
    ctx.translate(cx, cy);
    if (angleDeg) ctx.rotate((angleDeg * Math.PI) / 180);
    if ((scaleX != null && scaleX !== 1) || (scaleY != null && scaleY !== 1)) {
      ctx.scale(scaleX != null ? scaleX : 1, scaleY != null ? scaleY : 1);
    }
    ctx.drawImage(img, 0, 0, w, h, -drawW / 2, -drawH / 2, drawW, drawH);
    ctx.restore();
  }

  // Smooth continuous integral timeline for "Change Scroll Speed" events
  function createScrollTimeline(chart) {
    var baseSpeed = Math.max(0.2, Math.min(10, chart.speed || 2.4));
    var sorted = (chart.events || [])
      .filter(function (ev) {
        var key = String(ev.eventName || "").toLowerCase();
        return key === "change scroll speed" || key === "scroll speed";
      })
      .slice()
      .sort(function (a, b) { return a.timeMs - b.timeMs; });

    var segments = [];
    var curTime = 0;
    var curSpeed = baseSpeed;
    var curIntegral = 0;

    function integrateRamp(s0, s1, dur, elapsed) {
      if (elapsed <= 0) return 0;
      if (elapsed >= dur) return (s0 + s1) * 0.5 * dur;
      var u = elapsed / dur;
      return s0 * elapsed + (s1 - s0) * (elapsed * 0.5 - (dur / (2 * Math.PI)) * Math.sin(Math.PI * u));
    }

    for (var i = 0; i < sorted.length; i++) {
      var ev = sorted[i];
      var t0 = Math.max(curTime, ev.timeMs || 0);
      if (t0 > curTime) {
        segments.push({ tStart: curTime, tEnd: t0, s0: curSpeed, s1: curSpeed, startIntegral: curIntegral, isRamp: false });
        curIntegral += curSpeed * (t0 - curTime);
        curTime = t0;
      }
      var mult = parseFloat(ev.value1);
      if (isNaN(mult)) mult = 1.0;
      var targetSpeed = Math.max(0.2, Math.min(10, baseSpeed * Math.max(0.15, Math.min(4.0, mult))));
      var durSec = parseFloat(ev.value2);
      if (isNaN(durSec)) durSec = 0.6;
      var durMs = Math.max(0, Math.min(8000, durSec * 1000));
      if (durMs > 1 && Math.abs(targetSpeed - curSpeed) > 0.001) {
        var t1 = t0 + durMs;
        segments.push({ tStart: t0, tEnd: t1, s0: curSpeed, s1: targetSpeed, startIntegral: curIntegral, isRamp: true });
        curIntegral += integrateRamp(curSpeed, targetSpeed, durMs, durMs);
        curTime = t1;
      }
      curSpeed = targetSpeed;
    }
    segments.push({ tStart: curTime, tEnd: 1e12, s0: curSpeed, s1: curSpeed, startIntegral: curIntegral, isRamp: false });

    function cumulativeSpeedTime(timeMs) {
      for (var i = 0; i < segments.length; i++) {
        var seg = segments[i];
        if (timeMs <= seg.tEnd || i === segments.length - 1) {
          var elapsed = Math.max(0, timeMs - seg.tStart);
          if (!seg.isRamp) return seg.startIntegral + seg.s0 * elapsed;
          return seg.startIntegral + integrateRamp(seg.s0, seg.s1, Math.max(1, seg.tEnd - seg.tStart), elapsed);
        }
      }
      return curIntegral;
    }

    function speedAt(timeMs) {
      for (var i = 0; i < segments.length; i++) {
        var seg = segments[i];
        if (timeMs <= seg.tEnd || i === segments.length - 1) {
          if (!seg.isRamp) return seg.s0;
          var u = Math.max(0, Math.min(1, (timeMs - seg.tStart) / Math.max(1, seg.tEnd - seg.tStart)));
          var eased = -(Math.cos(Math.PI * u) - 1) / 2;
          return seg.s0 + (seg.s1 - seg.s0) * eased;
        }
      }
      return curSpeed;
    }

    return {
      cumulativeSpeedTime: cumulativeSpeedTime,
      speedAt: speedAt
    };
  }

  function evaluateLaneHit(lane, allNotes, timeMs) {
    var bestHold = null;
    var bestTap = null;
    for (var i = 0; i < allNotes.length; i++) {
      var n = allNotes[i];
      if (n.lane !== lane) continue;
      var endMs = n.strumTimeMs + (n.sustainLengthMs || 0);
      if (n.sustainLengthMs > 10) {
        if (timeMs >= n.strumTimeMs - 8 && timeMs <= endMs) bestHold = n;
      } else {
        var dt = timeMs - n.strumTimeMs;
        if (dt >= -8 && dt <= 170) bestTap = n;
      }
    }
    var chosen = bestHold || bestTap;
    if (!chosen) return { isPressed: false, isHolding: false, hitStartMs: 0, isHurt: false };
    return {
      isPressed: true,
      isHolding: Boolean(bestHold),
      hitStartMs: chosen.strumTimeMs,
      isHurt: String(chosen.noteType || "").toLowerCase().indexOf("hurt") >= 0
    };
  }

  function evaluateLaneSplash(lane, allNotes, timeMs) {
    var latestNote = null;
    var activeHold = null;
    for (var i = 0; i < allNotes.length; i++) {
      var n = allNotes[i];
      if (n.lane !== lane) continue;
      var dt = timeMs - n.strumTimeMs;
      if (dt >= -8 && dt <= 310) latestNote = n;
      if (n.sustainLengthMs > 10 && timeMs >= n.strumTimeMs - 8 && timeMs <= n.strumTimeMs + n.sustainLengthMs) {
        activeHold = n;
      }
    }
    if (latestNote) {
      return {
        active: true,
        progress: Math.max(0, Math.min(1, (timeMs - latestNote.strumTimeMs) / 310)),
        isHolding: Boolean(activeHold),
        isHurt: String(latestNote.noteType || "").toLowerCase().indexOf("hurt") >= 0
      };
    }
    if (activeHold) {
      var cycle = ((Math.max(0, timeMs - activeHold.strumTimeMs) % 150) / 150);
      return {
        active: true,
        progress: Math.max(0, Math.min(1, cycle)),
        isHolding: true,
        isHurt: String(activeHold.noteType || "").toLowerCase().indexOf("hurt") >= 0
      };
    }
    return { active: false, progress: 0, isHolding: false, isHurt: false };
  }

  function evaluateHudStats(allNotes, timeMs, healthDrain) {
    var drain = healthDrain || {};
    var drainEnabled = drain.enabled !== false;
    var oppDrainEnabled = drain.opponentDrainEnabled !== false;
    var startHp = drain.startingHealth != null ? Number(drain.startingHealth) : 1.0;
    var playerGain = drain.playerGainPerHit != null ? Number(drain.playerGainPerHit) : 0.045;
    var holdGainBonus = drain.holdGainBonus != null ? Number(drain.holdGainBonus) : 0.04;
    var oppDrainHit = drain.opponentDrainPerHit != null ? Number(drain.opponentDrainPerHit) : 0.015;
    var oppDrainHold = drain.opponentDrainPerHold != null ? Number(drain.opponentDrainPerHold) : 0.008;
    var oppFloor = Math.max(0.04, Math.min(1.0, drain.opponentDrainFloor != null ? Number(drain.opponentDrainFloor) : 0.30));
    var missPenalty = drain.missPenalty != null ? Number(drain.missPenalty) : 0.28;

    var hp = Math.max(0.05, Math.min(1.96, startHp));
    var combo = 0;
    var score = 0;
    var misses = 0;
    var hitCount = 0;
    var lastHitTime = -1e9;
    var lastRating = "Sick!!";
    for (var i = 0; i < allNotes.length; i++) {
      var n = allNotes[i];
      if (n.strumTimeMs > timeMs) break;
      var isHurt = String(n.noteType || "").toLowerCase().indexOf("hurt") >= 0;
      if (n.lane >= 4) {
        if (isHurt) {
          if (drainEnabled) hp = Math.max(0.05, hp - missPenalty);
          combo = 0;
          misses += 1;
          score = Math.max(0, score - 150);
          lastHitTime = n.strumTimeMs;
          lastRating = "Miss";
        } else {
          if (drainEnabled) {
            var holdFrac = n.sustainLengthMs > 10 ? Math.max(0, Math.min(1, (timeMs - n.strumTimeMs) / n.sustainLengthMs)) : 0;
            hp = Math.min(1.96, hp + playerGain + (n.sustainLengthMs > 10 ? holdGainBonus * holdFrac : 0));
          }
          combo++;
          hitCount++;
          score += 350 + (n.sustainLengthMs > 10 ? 75 : 0);
          lastHitTime = n.strumTimeMs;
          lastRating = "Sick!!";
        }
      } else if (drainEnabled && oppDrainEnabled && hp > oppFloor) {
        var oppDrainFrac = n.sustainLengthMs > 10 ? Math.max(0, Math.min(1, (timeMs - n.strumTimeMs) / n.sustainLengthMs)) : 0;
        var oppTotalDrain = oppDrainHit + (n.sustainLengthMs > 10 ? oppDrainHold * oppDrainFrac : 0);
        hp = Math.max(oppFloor, hp - oppTotalDrain);
      }
    }
    var acc = hitCount + misses > 0 ? (hitCount / (hitCount + misses)) * 100 : 100;
    return {
      hp: hp,
      combo: combo,
      score: score,
      misses: misses,
      ratingLabel: lastRating,
      accuracyPct: acc,
      lastHitAgeMs: lastHitTime > -1e8 ? Math.max(0, timeMs - lastHitTime) : 1e9
    };
  }

  function parseEventLanes(raw) {
    var token = String(raw || "").trim().toLowerCase();
    if (!token || token === "all") return [0, 1, 2, 3, 4, 5, 6, 7];
    if (token === "opp" || token === "opponent") return [0, 1, 2, 3];
    if (token === "bf" || token === "player") return [4, 5, 6, 7];
    var parts = token.split(/[,\s]+/);
    var out = [];
    for (var i = 0; i < parts.length; i++) {
      var n = parseInt(parts[i], 10);
      if (!isNaN(n) && n >= 0 && n <= 7 && out.indexOf(n) < 0) out.push(n);
    }
    return out.length ? out : [0, 1, 2, 3, 4, 5, 6, 7];
  }

  function evaluateSongEvents(chart, timeMs) {
    var zoomAdd = 0;
    var shakeX = 0;
    var shakeY = 0;
    var flashAlpha = 0;
    var bannerText = null;
    var hiddenNoteLanes = {};
    var laneNoteAlpha = {};
    var oppIconOverride = null;
    var bfIconOverride = null;
    var evList = chart.events || [];

    for (var i = 0; i < evList.length; i++) {
      var ev = evList[i];
      var dt = timeMs - ev.timeMs;
      if (dt < 0) continue;
      var key = String(ev.eventName || "").toLowerCase();

      if (key === "set note visibility" || key === "notes visible" || key.indexOf("visibility") >= 0) {
        var visLanes = parseEventLanes(ev.value1);
        var val2L = String(ev.value2 || "").toLowerCase();
        var isVisible = !(val2L === "false" || val2L === "0" || val2L === "hide" || val2L === "invisible");
        for (var vi = 0; vi < visLanes.length; vi++) {
          if (isVisible) delete hiddenNoteLanes[visLanes[vi]];
          else hiddenNoteLanes[visLanes[vi]] = true;
        }
      } else if (key === "set note opacity" || key === "note alpha" || key.indexOf("opacity") >= 0 || key.indexOf("alpha") >= 0) {
        var opLanes = parseEventLanes(ev.value1);
        var aVal = parseFloat(ev.value2);
        if (isNaN(aVal)) aVal = 1.0;
        aVal = Math.max(0, Math.min(1, aVal));
        for (var oi = 0; oi < opLanes.length; oi++) {
          laneNoteAlpha[opLanes[oi]] = aVal;
        }
      } else if (key.indexOf("change icon") >= 0 || key.indexOf("change health icon") >= 0 || key === "swap icon") {
        var side = String(ev.value1 || "").trim().toLowerCase();
        var token = String(ev.value2 || "").trim();
        var resolved = (!token || token.toLowerCase() === "default" || token.toLowerCase() === "reset" || token.toLowerCase() === "main") ? null : token;
        if (side === "bf" || side === "p1" || side === "player" || side === "boyfriend") {
          bfIconOverride = resolved;
        } else if (side === "both" || side === "all") {
          oppIconOverride = resolved;
          bfIconOverride = resolved;
        } else {
          oppIconOverride = resolved;
        }
      }

      if (dt > 1200) continue;
      if (key.indexOf("zoom") >= 0 && dt <= 360) {
        var mag = Math.max(0.01, Math.min(0.25, parseFloat(ev.value1) || 0.04));
        zoomAdd += mag * (1 - dt / 360) * 2.2;
      } else if (key.indexOf("flash") >= 0 && dt <= 420) {
        var baseA = Math.max(0.1, Math.min(1.0, parseFloat(ev.value1) || 0.7));
        flashAlpha = Math.max(flashAlpha, baseA * (1 - dt / 420));
      } else if (key.indexOf("shake") >= 0 && dt <= 420) {
        var amp = Math.max(0.005, Math.min(0.1, parseFloat(ev.value1) || 0.02)) * 320;
        var dec = 1 - dt / 420;
        shakeX += Math.sin(timeMs * 0.09) * amp * dec;
        shakeY += Math.cos(timeMs * 0.11) * amp * dec;
      }
    }

    return {
      camZoom: Math.max(0.95, Math.min(1.28, 1 + zoomAdd)),
      shakeX: shakeX,
      shakeY: shakeY,
      flashAlpha: Math.max(0, Math.min(0.85, flashAlpha)),
      bannerText: null,
      hiddenNoteLanes: hiddenNoteLanes,
      laneNoteAlpha: laneNoteAlpha,
      oppIconOverride: oppIconOverride,
      bfIconOverride: bfIconOverride
    };
  }

  function laneGeometryBlended(lane, width, laneSpacing, middlescrollBlend, showOpponent, showPlayer) {
    var local = lane % 4;
    var isPlayer = lane >= 4;
    var t = Math.max(0, Math.min(1, middlescrollBlend || 0));

    var oppCenterX = showPlayer ? width * 0.27 : width * 0.5;
    var bfCenterX = showOpponent ? width * 0.73 : width * 0.5;
    var sideX = (isPlayer ? bfCenterX : oppCenterX) + (local - 1.5) * laneSpacing;

    var midX, midScale, midAlpha;
    if (isPlayer) {
      midX = width * 0.5 + (local - 1.5) * laneSpacing;
      midScale = 1;
      midAlpha = 1;
    } else {
      var oppScale = 0.72;
      var oppSpacing = laneSpacing * oppScale;
      midX = local < 2
        ? width * 0.13 + (local - 0.5) * oppSpacing
        : width * 0.87 + (local - 2.5) * oppSpacing;
      midScale = oppScale;
      midAlpha = 0.42;
    }

    return {
      x: sideX + (midX - sideX) * t,
      scaleMult: 1 + (midScale - 1) * t,
      alphaMult: 1 + (midAlpha - 1) * t
    };
  }

  function laneGeometry(lane, width, laneSpacing, middlescroll, showOpponent, showPlayer) {
    return laneGeometryBlended(lane, width, laneSpacing, middlescroll ? 1 : 0, showOpponent, showPlayer);
  }

  function computeIconBop(timeMs, effectiveBpm, hud) {
    var h = hud || {};
    var beats = Math.max(1, Math.min(4, Math.round(h.iconBopBeats != null ? h.iconBopBeats : 1)));
    var beatCrochet = 60000 / Math.max(1, effectiveBpm || 120);
    var intervalMs = Math.max(120, beatCrochet * beats);
    var safeTime = Math.max(0, timeMs || 0);
    var beatIdx = Math.floor(safeTime / intervalMs);
    var frac = Math.max(0, Math.min(1, (safeTime % intervalMs) / intervalMs));
    var style = h.iconBopStyle || "CLASSIC";
    var env;
    if (style === "PSYCH_TILT") env = Math.pow(Math.max(0, 1 - frac), 1.6);
    else if (style === "SNAP") env = frac < 0.25 ? 1 - frac / 0.25 : 0;
    else if (style === "SINE") env = (Math.cos(frac * Math.PI) + 1) * 0.5;
    else env = Math.max(0, 1 - frac);

    var strength = Math.max(0, Math.min(0.7, h.iconBopStrength != null ? h.iconBopStrength : 0.16));
    var scale = 1 + strength * env;
    var altSign = beatIdx % 2 === 0 ? 1 : -1;
    var tiltDeg = Math.max(0, Math.min(30, h.iconBopTiltDeg != null ? h.iconBopTiltDeg : 8));
    var tilt = tiltDeg * env * altSign;
    return { scale: scale, oppTiltDeg: -tilt, bfTiltDeg: tilt };
  }

  function resolveCharacterColorHex(token, fallbackHex) {
    var key = String(token || "").trim().toLowerCase();
    if (!key) return fallbackHex;
    if (key.indexOf("pico") >= 0) return "#B7D855";
    if (key.indexOf("mom") >= 0) return "#D8558E";
    if (key.indexOf("spooky") >= 0 || key.indexOf("skid") >= 0 || key.indexOf("pump") >= 0) return "#D57E00";
    if (key.indexOf("senpai") >= 0) return "#FFAA6F";
    if (key.indexOf("spirit") >= 0) return "#FF3C6E";
    if (key.indexOf("tank") >= 0) return "#565864";
    if (key.indexOf("gf") >= 0 || key.indexOf("girlfriend") >= 0) return "#A5004D";
    if (key.indexOf("dad") >= 0 || key.indexOf("daddy") >= 0) return "#AF66CE";
    if (key.indexOf("bf") >= 0 || key.indexOf("boyfriend") >= 0) return "#31B0D1";
    if (key.indexOf("gold") >= 0 || key.indexOf("alt") >= 0) return "#FFCC33";
    return fallbackHex;
  }

  function resolveStatsFontFamily(customHud) {
    var hud = customHud || {};
    if (hud.statsFontFamily) return '"' + String(hud.statsFontFamily).replace(/"/g, "") + '", monospace';
    if (hud.statsFontPreset === "BOLD_SANS") return "system-ui, -apple-system, Segoe UI, Arial, sans-serif";
    if (hud.statsFontPreset === "SERIF_CLASSIC") return "Georgia, Times New Roman, serif";
    return "ui-monospace, SFMono-Regular, Consolas, monospace";
  }

  function easeWindowToken(token, t) {
    var u = Math.max(0, Math.min(1, t));
    var k = String(token || "sine").trim().toLowerCase();
    if (k.indexOf("linear") >= 0) return u;
    if (k.indexOf("back") >= 0) {
      var c1 = 1.70158;
      var c3 = c1 + 1;
      return 1 + c3 * Math.pow(u - 1, 3) + c1 * Math.pow(u - 1, 2);
    }
    if (k.indexOf("elastic") >= 0) {
      if (u === 0 || u === 1) return u;
      return Math.pow(2, -10 * u) * Math.sin((u * 10 - 0.75) * ((2 * Math.PI) / 3)) + 1;
    }
    if (k.indexOf("bounce") >= 0) {
      var n1 = 7.5625;
      var d1 = 2.75;
      var x = u;
      if (x < 1 / d1) return n1 * x * x;
      if (x < 2 / d1) { x -= 1.5 / d1; return n1 * x * x + 0.75; }
      if (x < 2.5 / d1) { x -= 2.25 / d1; return n1 * x * x + 0.9375; }
      x -= 2.625 / d1;
      return n1 * x * x + 0.984375;
    }
    if (k.indexOf("quad") >= 0) return 1 - (1 - u) * (1 - u);
    return -(Math.cos(Math.PI * u) - 1) / 2;
  }

  function parsePairNumbers(raw, defA, defB) {
    var parts = String(raw || "").split(/[,\s/]+/).filter(Boolean);
    var a = parts.length > 0 ? parseFloat(parts[0]) : NaN;
    var b = parts.length > 1 ? parseFloat(parts[1]) : NaN;
    return [isNaN(a) ? defA : a, isNaN(b) ? defB : b];
  }

  function parseDurationAndEase(raw) {
    var parts = String(raw || "").split(/[,\s/]+/).filter(Boolean);
    var dur = parts.length > 0 ? parseFloat(parts[0]) : 0.45;
    if (isNaN(dur)) dur = 0.45;
    var ease = parts.length > 1 ? parts[1] : "sine";
    return { durMs: Math.max(0, Math.min(8000, dur * 1000)), ease: ease };
  }

  function evaluateWindowState(chart, modEvents, timeMs, currentStep, windowConfig) {
    var wc = windowConfig || {};
    var normX = wc.normX != null ? wc.normX : 0.5;
    var normY = wc.normY != null ? wc.normY : 0.5;
    var wScale = wc.widthScale != null ? wc.widthScale : 0.82;
    var hScale = wc.heightScale != null ? wc.heightScale : 0.82;
    var angleDeg = wc.angleDeg != null ? wc.angleDeg : 0;
    var alpha = wc.alpha != null ? wc.alpha : 1.0;

    var songEvents = (chart && chart.events ? chart.events : []).slice().sort(function (a, b) {
      return a.timeMs - b.timeMs;
    });
    for (var i = 0; i < songEvents.length; i++) {
      var ev = songEvents[i];
      if (timeMs < ev.timeMs) break;
      var k = String(ev.eventName || "").trim().toLowerCase();
      if (k === "move window" || k === "window move" || k === "win move") {
        var xy = parsePairNumbers(ev.value1, normX, normY);
        var tx = Math.abs(xy[0]) > 1.5 ? 0.5 + xy[0] / 1280 : xy[0];
        var ty = Math.abs(xy[1]) > 1.5 ? 0.5 + xy[1] / 720 : xy[1];
        var metaM = parseDurationAndEase(ev.value2);
        var tM = metaM.durMs <= 1 ? 1 : easeWindowToken(metaM.ease, (timeMs - ev.timeMs) / metaM.durMs);
        normX = normX + (Math.max(-0.5, Math.min(1.5, tx)) - normX) * tM;
        normY = normY + (Math.max(-0.5, Math.min(1.5, ty)) - normY) * tM;
      } else if (k === "resize window" || k === "window resize" || k === "win resize") {
        var wh = parsePairNumbers(ev.value1, wScale, hScale);
        var tw = Math.abs(wh[0]) > 3 ? wh[0] / 1280 : wh[0];
        var th = Math.abs(wh[1]) > 3 ? wh[1] / 720 : wh[1];
        var metaR = parseDurationAndEase(ev.value2);
        var tR = metaR.durMs <= 1 ? 1 : easeWindowToken(metaR.ease, (timeMs - ev.timeMs) / metaR.durMs);
        wScale = wScale + (Math.max(0.15, Math.min(2.0, tw)) - wScale) * tR;
        hScale = hScale + (Math.max(0.15, Math.min(2.0, th)) - hScale) * tR;
      }
    }

    if (FC.evaluateWindowTransform) {
      var modWin = FC.evaluateWindowTransform(currentStep, modEvents);
      normX += modWin.offsetX / 1280;
      normY += modWin.offsetY / 720;
      wScale = Math.max(0.15, Math.min(2.2, wScale * modWin.widthScale));
      hScale = Math.max(0.15, Math.min(2.2, hScale * modWin.heightScale));
      angleDeg += modWin.angleDeg;
      alpha = Math.max(0, Math.min(1, alpha * modWin.alpha));
    }

    return {
      normX: normX,
      normY: normY,
      widthScale: wScale,
      heightScale: hScale,
      angleDeg: angleDeg,
      alpha: alpha
    };
  }

  function evaluateRatingComboMotion(style, ageMs, unitScale, digitIndex) {
    var dur = 520;
    var p = Math.max(0, Math.min(1, ageMs / dur));
    var fadeAlpha = Math.max(0, Math.min(1, 1 - Math.max(0, p - 0.55) / 0.45));
    var secT = ageMs / 1000;
    var stag = digitIndex < 0 ? 0 : (digitIndex + 1) * 0.05;
    var sp = Math.max(0, Math.min(1, p - stag * 0.35));
    var dx = 0;
    var dy = 0;
    var scaleX = 1;
    var scaleY = 1;
    var angleDeg = 0;

    switch (style) {
      case "ELASTIC_POP": {
        var pop = sp < 0.25 ? 1.48 - 0.48 * Math.sin((sp / 0.25) * (Math.PI / 2)) : 1.0;
        dy = -26 * sp * unitScale;
        scaleX = pop;
        scaleY = pop;
        break;
      }
      case "SWIRL_SPIRAL": {
        var rad = (1 - sp) * 32 * unitScale;
        var ang = p * Math.PI * 2 + (digitIndex < 0 ? 0 : digitIndex * 0.65);
        dx = Math.cos(ang) * rad;
        dy = Math.sin(ang) * rad - sp * 18 * unitScale;
        angleDeg = (1 - sp) * (digitIndex < 0 ? -18 : 22);
        scaleX = 0.85 + 0.2 * sp;
        scaleY = 0.85 + 0.2 * sp;
        break;
      }
      case "SHAKE_SLAM": {
        var amp = Math.max(0, 1 - p * 2.2) * 14 * unitScale;
        dx = Math.sin(ageMs * 0.14 + digitIndex * 1.4) * amp;
        dy = Math.cos(ageMs * 0.17 + digitIndex) * amp * 0.5;
        var slam = p < 0.14 ? 1.35 - (p / 0.14) * 0.35 : 1.0;
        scaleX = slam;
        scaleY = slam;
        angleDeg = Math.sin(ageMs * 0.11) * (1 - p) * 12;
        break;
      }
      case "FLOAT_DRIFT": {
        dx = Math.sin(p * Math.PI * 2 + digitIndex * 0.7) * 18 * unitScale;
        dy = -64 * p * unitScale;
        angleDeg = Math.sin(p * Math.PI * 2) * 6;
        break;
      }
      case "ZOOM_SNAP": {
        var z = p < 0.18 ? 0.35 + (p / 0.18) * 0.85 : 1.2 - 0.2 * ((p - 0.18) / 0.82);
        scaleX = z;
        scaleY = z;
        dy = -14 * p * unitScale;
        break;
      }
      case "WAVE_CASCADE": {
        var wavePhase = ageMs * 0.015 + (digitIndex < 0 ? 0 : digitIndex * 0.9);
        dy = (-22 * sp + Math.sin(wavePhase) * 16) * unitScale;
        dx = Math.cos(wavePhase * 0.7) * 6 * unitScale;
        angleDeg = Math.sin(wavePhase) * 10;
        break;
      }
      case "FLIP_SPIN": {
        var spinP = Math.min(1, p * 2.4);
        scaleX = Math.max(0.18, Math.abs(Math.cos(spinP * Math.PI)));
        scaleY = 1.0 + 0.15 * Math.sin(spinP * Math.PI);
        dy = -24 * p * unitScale;
        angleDeg = digitIndex >= 0 ? Math.sin(spinP * Math.PI) * 14 : 0;
        break;
      }
      case "GRAVITY_ARC": {
        var side = digitIndex < 0 ? -1 : (digitIndex % 2 === 0 ? 1 : -1);
        dx = side * (32 + Math.max(0, digitIndex) * 10) * secT * unitScale;
        dy = (-240 * secT + 580 * secT * secT) * unitScale;
        angleDeg = side * secT * 36;
        break;
      }
      case "GLITCH_JITTER": {
        var tick = Math.floor(ageMs / 42);
        var j = Math.sin((tick + 1) * 91.7 + digitIndex * 17.3);
        dx = j * 14 * unitScale;
        dy = Math.cos((tick + 1) * 47.2 + digitIndex) * 7 * unitScale;
        scaleX = tick % 3 === 0 ? 1.18 : 0.94;
        scaleY = tick % 3 === 0 ? 0.86 : 1.06;
        break;
      }
      case "SLIDE_LEFT": {
        var inP = Math.min(1, p / 0.22);
        var easeOut = 1 - Math.pow(1 - inP, 3);
        dx = ((1 - easeOut) * 95 - p * 26) * unitScale;
        dy = -10 * p * unitScale;
        break;
      }
      case "BOUNCE_DROP": {
        var groundY = 14 * unitScale;
        var dropT = Math.min(1, (p + stag * 0.2) * 1.45);
        var bVal = Math.abs(Math.cos(dropT * Math.PI * 2.5)) * (1 - dropT);
        dy = groundY - bVal * 72 * unitScale;
        scaleY = bVal < 0.08 ? 0.88 : 1.0;
        scaleX = bVal < 0.08 ? 1.12 : 1.0;
        break;
      }
      default: {
        // CLASSIC_HOP
        dy = (-165 * secT + 310 * secT * secT) * unitScale;
        break;
      }
    }

    return { dx: dx, dy: dy, scaleX: scaleX, scaleY: scaleY, angleDeg: angleDeg, alpha: fadeAlpha };
  }

  function hexToRgba(hex, alpha) {
    var clean = String(hex || "#121420").replace("#", "");
    if (clean.length === 3) {
      clean = clean[0] + clean[0] + clean[1] + clean[1] + clean[2] + clean[2];
    }
    var n = parseInt(clean, 16);
    if (isNaN(n)) return "rgba(18,20,32," + alpha + ")";
    var r = (n >> 16) & 255;
    var g = (n >> 8) & 255;
    var b = n & 255;
    return "rgba(" + r + "," + g + "," + b + "," + alpha + ")";
  }

  function drawWallpaperBackdrop(ctx, width, height, unitScale, windowConfig) {
    var wc = windowConfig || {};
    var preset = wc.wallpaperPreset || "TRANSPARENT";
    var wpImg = wc.wallpaperImage || null;

    if (wpImg) {
      var fit = wc.wallpaperFit || "COVER";
      var iw = Math.max(1, wpImg.naturalWidth || wpImg.width);
      var ih = Math.max(1, wpImg.naturalHeight || wpImg.height);
      ctx.save();
      if (fit === "TILE") {
        var pat = ctx.createPattern(wpImg, "repeat");
        if (pat) {
          ctx.fillStyle = pat;
          ctx.fillRect(0, 0, width, height);
        }
      } else {
        var scale = fit === "CONTAIN" ? Math.min(width / iw, height / ih) : Math.max(width / iw, height / ih);
        var dw = iw * scale;
        var dh = ih * scale;
        ctx.drawImage(wpImg, (width - dw) / 2, (height - dh) / 2, dw, dh);
      }
      ctx.restore();
    } else if (preset === "DARK_GRID") {
      ctx.fillStyle = "#10121E";
      ctx.fillRect(0, 0, width, height);
      var step = Math.max(16, 48 * unitScale);
      ctx.save();
      ctx.strokeStyle = "rgba(0,229,255,0.14)";
      ctx.lineWidth = Math.max(1, 1.5 * unitScale);
      for (var gx = 0; gx <= width; gx += step) {
        ctx.beginPath(); ctx.moveTo(gx, 0); ctx.lineTo(gx, height); ctx.stroke();
      }
      for (var gy = 0; gy <= height; gy += step) {
        ctx.beginPath(); ctx.moveTo(0, gy); ctx.lineTo(width, gy); ctx.stroke();
      }
      ctx.restore();
    } else if (preset === "SYNTHWAVE_SUNSET") {
      var sg = ctx.createLinearGradient(0, 0, 0, height);
      sg.addColorStop(0, "#1A0736");
      sg.addColorStop(0.55, "#5B135E");
      sg.addColorStop(1, "#FF2A7A");
      ctx.fillStyle = sg;
      ctx.fillRect(0, 0, width, height);
      ctx.save();
      ctx.strokeStyle = "rgba(255,230,0,0.16)";
      ctx.lineWidth = Math.max(1, 1.5 * unitScale);
      var horizonY = height * 0.62;
      for (var row = 0; row < 6; row++) {
        var ry = horizonY + row * ((height - horizonY) / 5);
        ctx.beginPath(); ctx.moveTo(0, ry); ctx.lineTo(width, ry); ctx.stroke();
      }
      ctx.restore();
    } else if (preset === "MIDNIGHT_NEON") {
      var mg = ctx.createLinearGradient(0, 0, width, height);
      mg.addColorStop(0, "#0A0C16");
      mg.addColorStop(0.5, "#191032");
      mg.addColorStop(1, "#0B2436");
      ctx.fillStyle = mg;
      ctx.fillRect(0, 0, width, height);
    } else if (preset === "CYBER_BLUE") {
      var cg = ctx.createLinearGradient(0, 0, 0, height);
      cg.addColorStop(0, "#07152B");
      cg.addColorStop(1, "#0D2B4F");
      ctx.fillStyle = cg;
      ctx.fillRect(0, 0, width, height);
    } else if (preset === "SOLID_CUSTOM") {
      ctx.fillStyle = wc.wallpaperCustomColor || "#14182B";
      ctx.fillRect(0, 0, width, height);
    }

    var dim = Math.max(0, Math.min(0.85, wc.wallpaperDim != null ? wc.wallpaperDim : 0));
    if (dim > 0.005 && (wpImg || preset !== "TRANSPARENT")) {
      ctx.save();
      ctx.fillStyle = "rgba(0,0,0," + dim + ")";
      ctx.fillRect(0, 0, width, height);
      ctx.restore();
    }
  }

  function renderStageFrame(canvas, opts) {
    var ctx = canvas.getContext("2d", { alpha: true });
    var width = canvas.width;
    var height = canvas.height;
    ctx.clearRect(0, 0, width, height);

    if (opts.mp4BgPreviewColor) {
      ctx.fillStyle = opts.mp4BgPreviewColor;
      ctx.fillRect(0, 0, width, height);
    }

    var chart = opts.chart;
    var events = opts.modchartEvents || [];
    var timeMs = opts.timeMs || 0;
    var downscroll = Boolean(opts.downscroll);
    var middlescroll = Boolean(opts.middlescroll);
    var showOpponent = opts.showOpponent !== false;
    var showPlayer = opts.showPlayer !== false;
    var showHealthBar = opts.showHealthBar !== false;
    var showSplashes = opts.showSplashes !== false;
    var noteskin = opts.noteskin;
    var customSplash = opts.customSplash;
    var customHud = opts.customHud || {};
    var windowConfig = opts.windowConfig || null;
    var skinReady = Boolean(noteskin && noteskin.enabled && noteskin.image && noteskin.atlas);
    var splashSheetReady = Boolean(customSplash && customSplash.enabled && customSplash.image && customSplash.detectedDirs > 0);

    var unitScale = Math.max(0.45, Math.min(width / 1280, height / 720));
    var noteRadius = 46 * unitScale;
    var spriteTargetPx = 108 * unitScale;
    var laneSpacing = 112 * unitScale;

    var timeline = createScrollTimeline(chart);
    var pxPerUnitSpeedMs = 0.45 * unitScale;
    var curIntegral = timeline.cumulativeSpeedTime(timeMs);

    var currentStep = chart.timeToStep(timeMs);
    var layoutState = FC.evaluateLayoutState
      ? FC.evaluateLayoutState(currentStep, downscroll, middlescroll, events)
      : { downscroll: downscroll, downscrollBlend: downscroll ? 1 : 0, middlescroll: middlescroll, middlescrollBlend: middlescroll ? 1 : 0 };
    var effDownscroll = layoutState.downscroll;
    var upStrumY = 120 * unitScale;
    var downStrumY = height - 135 * unitScale;
    var strumY = upStrumY + (downStrumY - upStrumY) * layoutState.downscrollBlend;
    var scrollSign = effDownscroll ? -1 : 1;

    var allNotes = chart.allNotesSorted();
    var songEffects = evaluateSongEvents(chart, timeMs);
    var hudStats = evaluateHudStats(allNotes, timeMs, customHud.healthDrain);
    var statsFontFamily = resolveStatsFontFamily(customHud);
    var statsFontScale = Math.max(0.65, Math.min(1.85, customHud.statsFontScale != null ? Number(customHud.statsFontScale) : 1.0));
    var statsFontColor = customHud.statsFontColor || "#FFFFFF";

    var windowActive = Boolean(windowConfig && windowConfig.enabled);
    if (windowActive) {
      drawWallpaperBackdrop(ctx, width, height, unitScale, windowConfig);
      var winSt = evaluateWindowState(chart, events, timeMs, currentStep, windowConfig);
      var winW = Math.max(120 * unitScale, width * winSt.widthScale);
      var winH = Math.max(90 * unitScale, height * winSt.heightScale);
      var winCx = winSt.normX * width;
      var winCy = winSt.normY * height;
      var winR = Math.max(0, Math.min(winW / 4, winH / 4, (windowConfig.cornerRadiusPx != null ? windowConfig.cornerRadiusPx : 18) * unitScale));
      var titleH = windowConfig.showTitleBar !== false ? Math.max(20 * unitScale, 32 * unitScale) : 0;

      ctx.save();
      ctx.globalAlpha = winSt.alpha;
      ctx.translate(winCx, winCy);
      if (Math.abs(winSt.angleDeg) > 0.05) ctx.rotate((winSt.angleDeg * Math.PI) / 180);

      var wx = -winW / 2;
      var wy = -winH / 2;
      drawRoundedRect(ctx, wx, wy, winW, winH, winR);
      ctx.fillStyle = hexToRgba(windowConfig.backdropColor || "#121420", windowConfig.backdropAlpha != null ? windowConfig.backdropAlpha : 0.78);
      ctx.fill();

      ctx.save();
      drawRoundedRect(ctx, wx, wy, winW, winH, winR);
      ctx.clip();

      if (titleH > 0) {
        ctx.fillStyle = hexToRgba(windowConfig.accentColor || "#00E5FF", 0.22);
        ctx.fillRect(wx, wy, winW, titleH);
        var dotR = Math.max(3.5 * unitScale, 5 * unitScale);
        var dotY = wy + titleH / 2;
        ["#FF2A7A", "#FFE600", "#00E5FF"].forEach(function (dc, di) {
          ctx.beginPath();
          ctx.arc(wx + (16 + di * 16) * unitScale, dotY, dotR, 0, Math.PI * 2);
          ctx.fillStyle = dc;
          ctx.fill();
        });
        ctx.fillStyle = "#F3F4FF";
        ctx.font = "bold " + Math.round(13 * unitScale) + "px " + statsFontFamily;
        ctx.textAlign = "left";
        ctx.textBaseline = "middle";
        ctx.fillText(windowConfig.title || "FunkinChart Window", wx + 66 * unitScale, dotY);
        ctx.textBaseline = "alphabetic";
      }

      var innerTop = wy + titleH;
      var innerH = Math.max(10, winH - titleH);
      ctx.beginPath();
      ctx.rect(wx, innerTop, winW, innerH);
      ctx.clip();
      ctx.translate(wx, innerTop);
      ctx.scale(winW / width, innerH / height);
    }

    ctx.save();
    ctx.translate(width / 2 + songEffects.shakeX * unitScale, height / 2 + songEffects.shakeY * unitScale);
    ctx.scale(songEffects.camZoom, songEffects.camZoom);
    ctx.translate(-width / 2, -height / 2);

    // 1. Receptors
    for (var lane = 0; lane <= 7; lane++) {
      if (lane < 4 && !showOpponent) continue;
      if (lane >= 4 && !showPlayer) continue;

      var geom = laneGeometryBlended(lane, width, laneSpacing, layoutState.middlescrollBlend, showOpponent, showPlayer);
      var transform = FC.evaluateLaneTransform(lane, timeMs, currentStep, events);
      if (transform.strumsVisible === false) continue;
      var effectiveAlpha = Math.max(0, Math.min(1, transform.alpha * geom.alphaMult));
      if (effectiveAlpha <= 0.01) continue;

      var dirName = DIR_NAMES[lane % 4];
      var baseX = geom.x + transform.offsetX * unitScale;
      var baseY = strumY + transform.offsetY * unitScale;
      var hitState = evaluateLaneHit(lane, allNotes, timeMs);
      var holdPulse = hitState.isHolding ? 1.08 + 0.06 * Math.sin(timeMs * 0.025) : 1.15;
      var pressScale = hitState.isPressed ? holdPulse : 1.0;

      var dirSet = skinReady ? noteskin.atlas.byDirection[dirName] : null;
      var animTime = hitState.isPressed ? Math.max(0, timeMs - hitState.hitStartMs) : timeMs;
      var receptorSub = null;
      if (skinReady && dirSet) {
        receptorSub = hitState.isPressed
          ? FC.frameAt(dirSet.confirmReceptor, animTime) || FC.frameAt(dirSet.pressReceptor, animTime) || FC.frameAt(dirSet.idleReceptor, timeMs)
          : FC.frameAt(dirSet.idleReceptor, timeMs);
      }

      if (skinReady && receptorSub) {
        drawSparrowSprite(ctx, noteskin.image, receptorSub, baseX, baseY, spriteTargetPx * geom.scaleMult * pressScale, transform.angleDeg, transform.scaleX, transform.scaleY, effectiveAlpha, false);
      } else {
        ctx.save();
        ctx.translate(baseX, baseY);
        ctx.rotate(((transform.angleDeg + DIR_ROT_DEG[dirName]) * Math.PI) / 180);
        ctx.scale(noteRadius * geom.scaleMult * transform.scaleX * pressScale, noteRadius * geom.scaleMult * transform.scaleY * pressScale);

        drawUnitArrow(ctx, 1.0);
        ctx.fillStyle = hitState.isPressed ? (hitState.isHurt ? "#FF1E38" : DIR_COLORS[dirName]) : "#2B2D3C";
        ctx.globalAlpha = hitState.isPressed ? effectiveAlpha : effectiveAlpha * 0.72;
        ctx.fill();

        ctx.strokeStyle = hitState.isPressed ? "#FFFFFF" : "#8C92AC";
        ctx.globalAlpha = effectiveAlpha;
        ctx.lineWidth = 0.14;
        ctx.lineJoin = "round";
        ctx.stroke();

        if (hitState.isPressed) {
          drawUnitArrow(ctx, 0.68);
          ctx.fillStyle = "#FFFFFF";
          ctx.globalAlpha = effectiveAlpha * 0.55;
          ctx.fill();
        }
        ctx.restore();
      }
    }

    // 2. Sustain holds + tap notes (smooth integral scroll offsets)
    var lookAheadMs = (height / Math.max(0.25, pxPerUnitSpeedMs * 0.5)) + 900;
    for (var i = 0; i < allNotes.length; i++) {
      var note = allNotes[i];
      if (note.lane < 4 && !showOpponent) continue;
      if (note.lane >= 4 && !showPlayer) continue;
      if (songEffects.hiddenNoteLanes[note.lane]) continue;

      var noteEndMs = note.strumTimeMs + (note.sustainLengthMs || 0);
      if (noteEndMs < timeMs - 260 || note.strumTimeMs > timeMs + lookAheadMs) continue;

      var nGeom = laneGeometryBlended(note.lane, width, laneSpacing, layoutState.middlescrollBlend, showOpponent, showPlayer);
      var tr = FC.evaluateLaneTransform(note.lane, timeMs, currentStep, events);
      if (tr.notesVisible === false) continue;

      var evNoteAlpha = songEffects.laneNoteAlpha[note.lane] != null ? songEffects.laneNoteAlpha[note.lane] : 1;
      var baseNoteAlpha = tr.noteAlpha != null ? tr.noteAlpha : 1;
      var effAlpha = Math.max(0, Math.min(1, tr.alpha * baseNoteAlpha * evNoteAlpha * nGeom.alphaMult));
      if (effAlpha <= 0.01) continue;

      var dir = DIR_NAMES[note.lane % 4];
      var isHurt = String(note.noteType || "").toLowerCase().indexOf("hurt") >= 0;
      var mainColor = isHurt ? "#6A040F" : DIR_COLORS[dir];
      var edgeColor = isHurt ? "#FF1E38" : "#000000";

      var headTime = Math.max(note.strumTimeMs, timeMs);
      var dyHead = (timeline.cumulativeSpeedTime(headTime) - curIntegral) * pxPerUnitSpeedMs * scrollSign;
      var noteX = nGeom.x + tr.offsetX * unitScale;
      var noteY = strumY + tr.offsetY * unitScale + dyHead;
      var dirSprites = skinReady ? noteskin.atlas.byDirection[dir] : null;

      if (note.sustainLengthMs > 10 && noteEndMs > timeMs) {
        var tailDy = (timeline.cumulativeSpeedTime(noteEndMs) - curIntegral) * pxPerUnitSpeedMs * scrollSign;
        var tailY = strumY + tr.offsetY * unitScale + tailDy;
        var topY = Math.min(noteY, tailY);
        var bottomY = Math.max(noteY, tailY);
        var totalSpan = Math.max(1, bottomY - topY);

        var pieceSub = dirSprites && dirSprites.holdPiece.length ? dirSprites.holdPiece[0] : null;
        var endSub = dirSprites && dirSprites.holdEnd.length ? dirSprites.holdEnd[0] : null;

        if (skinReady && pieceSub) {
          var holdW = 36 * unitScale * nGeom.scaleMult * tr.scaleX;
          var halfW = holdW / 2;
          var rawEndH = endSub ? (endSub.height / Math.max(1, endSub.width)) * holdW : 0;
          var endCapH = Math.min(rawEndH, totalSpan);
          var bodyTop = effDownscroll ? topY + endCapH : topY;
          var bodyBottom = effDownscroll ? bottomY : Math.max(bodyTop, bottomY - endCapH);

          ctx.save();
          ctx.globalAlpha = effAlpha * 0.88;
          if (isHurt) ctx.filter = "hue-rotate(-45deg) saturate(1.9) brightness(0.75)";
          if (bodyBottom > bodyTop + 1) {
            ctx.drawImage(noteskin.image, pieceSub.x, pieceSub.y, pieceSub.width, pieceSub.height, noteX - halfW, bodyTop, holdW, bodyBottom - bodyTop);
          }
          if (endSub && endCapH > 1) {
            ctx.save();
            if (effDownscroll) {
              ctx.translate(noteX, topY + endCapH / 2);
              ctx.scale(1, -1);
              ctx.drawImage(noteskin.image, endSub.x, endSub.y, endSub.width, endSub.height, -halfW, -endCapH / 2, holdW, endCapH);
            } else {
              ctx.drawImage(noteskin.image, endSub.x, endSub.y, endSub.width, endSub.height, noteX - halfW, bottomY - endCapH, holdW, endCapH);
            }
            ctx.restore();
          }
          ctx.restore();
        } else {
          var halfHoldW = 16 * unitScale * nGeom.scaleMult * tr.scaleX;
          ctx.save();
          drawRoundedRect(ctx, noteX - halfHoldW, topY, halfHoldW * 2, Math.max(4, bottomY - topY), halfHoldW);
          ctx.fillStyle = mainColor;
          ctx.globalAlpha = effAlpha * 0.76;
          ctx.fill();

          drawRoundedRect(ctx, noteX - halfHoldW * 0.4, topY + 2, halfHoldW * 0.8, Math.max(2, bottomY - topY - 4), halfHoldW * 0.4);
          ctx.fillStyle = "#FFFFFF";
          ctx.globalAlpha = effAlpha * 0.35;
          ctx.fill();

          drawRoundedRect(ctx, noteX - halfHoldW, topY, halfHoldW * 2, Math.max(4, bottomY - topY), halfHoldW);
          ctx.strokeStyle = edgeColor;
          ctx.globalAlpha = effAlpha * 0.82;
          ctx.lineWidth = 2.5 * unitScale;
          ctx.stroke();
          ctx.restore();
        }
      }

      if (note.strumTimeMs >= timeMs - 15) {
        var rawNoteDy = (timeline.cumulativeSpeedTime(note.strumTimeMs) - curIntegral) * pxPerUnitSpeedMs * scrollSign;
        var headY = strumY + tr.offsetY * unitScale + rawNoteDy;
        var noteSub = skinReady && dirSprites ? FC.frameAt(dirSprites.noteArrow, timeMs) : null;

        if (skinReady && noteSub) {
          drawSparrowSprite(ctx, noteskin.image, noteSub, noteX, headY, spriteTargetPx * nGeom.scaleMult, tr.angleDeg, tr.scaleX, tr.scaleY, effAlpha, isHurt);
        } else {
          ctx.save();
          ctx.translate(noteX, headY);
          ctx.rotate(((tr.angleDeg + DIR_ROT_DEG[dir]) * Math.PI) / 180);
          ctx.scale(noteRadius * nGeom.scaleMult * tr.scaleX, noteRadius * nGeom.scaleMult * tr.scaleY);

          drawUnitArrow(ctx, 1.0);
          ctx.fillStyle = mainColor;
          ctx.globalAlpha = effAlpha;
          ctx.fill();

          drawUnitArrow(ctx, 0.68);
          ctx.fillStyle = "#FFFFFF";
          ctx.globalAlpha = effAlpha * 0.36;
          ctx.fill();

          drawUnitArrow(ctx, 1.0);
          ctx.strokeStyle = edgeColor;
          ctx.globalAlpha = effAlpha;
          ctx.lineWidth = 0.14;
          ctx.lineJoin = "round";
          ctx.stroke();
          ctx.restore();
        }
      }
    }

    // 3. Note Splashes & Custom Splash Spritesheet
    if (showSplashes) {
      for (var sl = 0; sl <= 7; sl++) {
        if (sl < 4 && !showOpponent) continue;
        if (sl >= 4 && !showPlayer) continue;

        var splash = evaluateLaneSplash(sl, allNotes, timeMs);
        if (!splash.active) continue;

        var sGeom = laneGeometryBlended(sl, width, laneSpacing, layoutState.middlescrollBlend, showOpponent, showPlayer);
        var sTr = FC.evaluateLaneTransform(sl, timeMs, currentStep, events);
        if (sTr.strumsVisible === false) continue;
        var sAlpha = Math.max(0, Math.min(1, sTr.alpha * sGeom.alphaMult));
        if (sAlpha <= 0.01) continue;

        var scx = sGeom.x + sTr.offsetX * unitScale;
        var scy = strumY + sTr.offsetY * unitScale;
        var sDirName = DIR_NAMES[sl % 4];
        var p = splash.progress;
        var customSub = splashSheetReady && FC.splashFrameAt ? FC.splashFrameAt(customSplash, sDirName, p) : null;

        if (splashSheetReady && customSub) {
          drawSparrowSprite(ctx, customSplash.image, customSub, scx, scy, spriteTargetPx * 2.1 * sGeom.scaleMult, sTr.angleDeg, sTr.scaleX, sTr.scaleY, Math.max(0, 1 - p * 0.25) * sAlpha, splash.isHurt);
        } else {
          var sColor = splash.isHurt ? "#FF1E38" : DIR_COLORS[sDirName];
          var fade = Math.max(0, 1 - p) * sAlpha;

          ctx.save();
          ctx.beginPath();
          ctx.arc(scx, scy, (36 + p * 54) * unitScale * sGeom.scaleMult, 0, Math.PI * 2);
          ctx.strokeStyle = sColor;
          ctx.globalAlpha = fade * 0.85;
          ctx.lineWidth = 8 * (1 - p * 0.7) * unitScale;
          ctx.stroke();

          ctx.beginPath();
          ctx.arc(scx, scy, (28 + p * 18) * unitScale * sGeom.scaleMult, 0, Math.PI * 2);
          ctx.fillStyle = "#FFFFFF";
          ctx.globalAlpha = fade * 0.55;
          ctx.fill();

          var sparkCount = 6;
          var dist = (24 + p * 68) * unitScale * sGeom.scaleMult;
          var sparkR = 8.5 * (1 - p * 0.55) * unitScale * sGeom.scaleMult;
          for (var k = 0; k < sparkCount; k++) {
            var ang = k * ((Math.PI * 2) / sparkCount) + sl * 0.4 + (splash.isHolding ? p * 1.2 : 0);
            ctx.beginPath();
            ctx.arc(scx + Math.cos(ang) * dist, scy + Math.sin(ang) * dist, sparkR, 0, Math.PI * 2);
            ctx.fillStyle = k % 2 === 0 ? sColor : "#FFFFFF";
            ctx.globalAlpha = fade;
            ctx.fill();
          }
          ctx.restore();
        }
      }
    }

    ctx.restore();

    // 4. Optional 2021 FNF Health Bar, Icons, Bop, Change Icon, Score Digits & Rating Popups
    if (showHealthBar) {
      var baseBarW = Math.min(560 * unitScale, width * 0.6);
      var barW = Math.max(80, Math.min(width * 0.94, baseBarW * Math.max(0.35, Math.min(1.85, customHud.barLengthScale != null ? customHud.barLengthScale : 1))));
      var barH = 18 * unitScale * Math.max(0.5, Math.min(2.2, customHud.barHeightScale != null ? customHud.barHeightScale : 1));
      var centerX = width / 2;
      var barY = effDownscroll ? 56 * unitScale : height - 56 * unitScale;
      var barLeft = centerX - barW / 2;
      var oppRatio = Math.max(0.03, Math.min(0.97, 1 - hudStats.hp / 2));
      var oppW = barW * oppRatio;
      var splitX = barLeft + oppW;
      var oppColor = resolveCharacterColorHex(songEffects.oppIconOverride, customHud.oppBarColor || "#AF66CE");
      var bfColor = resolveCharacterColorHex(songEffects.bfIconOverride, customHud.bfBarColor || "#31B0D1");

      // Song Time Bar
      if (customHud.showTimeBar !== false) {
        var totalDur = Math.max(1000, chart.totalDurationMs());
        var frac = Math.max(0, Math.min(1, timeMs / totalDur));
        var tbW = Math.min(340 * unitScale, width * 0.42);
        var tbH = 11 * unitScale;
        var tbX = centerX - tbW / 2;
        var tbY = effDownscroll ? height - 30 * unitScale : 16 * unitScale;

        ctx.save();
        drawRoundedRect(ctx, tbX - 3 * unitScale, tbY - 3 * unitScale, tbW + 6 * unitScale, tbH + 6 * unitScale, 4 * unitScale);
        ctx.fillStyle = "#000000";
        ctx.fill();
        ctx.fillStyle = "#222434";
        ctx.fillRect(tbX, tbY, tbW, tbH);
        ctx.fillStyle = bfColor;
        ctx.fillRect(tbX, tbY, tbW * frac, tbH);
        ctx.font = "bold " + Math.round(12 * unitScale * statsFontScale) + "px " + statsFontFamily;
        ctx.textAlign = "center";
        var remSec = Math.max(0, Math.floor((totalDur - timeMs) / 1000));
        var mStr = String(Math.floor(remSec / 60));
        var sStr = String(remSec % 60).padStart(2, "0");
        ctx.fillStyle = statsFontColor;
        ctx.fillText(chart.songName + " (" + mStr + ":" + sStr + ")", centerX, tbY + (effDownscroll ? -8 * unitScale : tbH + 14 * unitScale * Math.max(1, statsFontScale * 0.9)));
        ctx.restore();
      }

      ctx.save();
      drawRoundedRect(ctx, barLeft - 4 * unitScale, barY - 4 * unitScale, barW + 8 * unitScale, barH + 8 * unitScale, 6 * unitScale);
      ctx.fillStyle = "#000000";
      ctx.fill();

      ctx.fillStyle = oppColor;
      ctx.fillRect(barLeft, barY, oppW, barH);
      ctx.fillStyle = bfColor;
      ctx.fillRect(splitX, barY, barW - oppW, barH);

      var bop = computeIconBop(timeMs, chart.effectiveBpmAt(timeMs), customHud);
      var iconY = barY + barH / 2;
      var iconScaleMult = Math.max(0.45, Math.min(2.4, customHud.iconSizeScale != null ? customHud.iconSizeScale : 1));
      var iconTarget = 64 * unitScale * iconScaleMult * bop.scale;
      var iconGap = 30 * unitScale * Math.max(0.8, iconScaleMult);
      var oppLosing = hudStats.hp >= 1.6;
      var oppWinning = hudStats.hp <= 0.4;
      var bfLosing = hudStats.hp <= 0.4;
      var bfWinning = hudStats.hp >= 1.6;

      var oppChosen = songEffects.oppIconOverride && customHud.oppAltIcon
        ? { img: customHud.oppAltIcon, single: true }
        : (oppWinning && customHud.oppWinIcon
          ? { img: customHud.oppWinIcon, single: true }
          : (oppLosing && customHud.oppLoseIcon
            ? { img: customHud.oppLoseIcon, single: true }
            : (customHud.oppIcon && !songEffects.oppIconOverride ? { img: customHud.oppIcon, single: false } : null)));

      var oppCx = splitX - iconGap;
      ctx.save();
      ctx.translate(oppCx, iconY);
      ctx.rotate((bop.oppTiltDeg * Math.PI) / 180);
      if (oppChosen) {
        drawHealthIcon(
          ctx,
          oppChosen.img,
          0,
          0,
          iconTarget,
          oppChosen.single ? false : oppLosing,
          oppChosen.single ? false : oppWinning,
          oppChosen.single,
          false
        );
      } else {
        var iconR = 22 * unitScale * iconScaleMult * bop.scale;
        ctx.beginPath();
        ctx.arc(0, 0, iconR, 0, Math.PI * 2);
        ctx.fillStyle = oppColor;
        ctx.fill();
        ctx.lineWidth = 3 * unitScale;
        ctx.strokeStyle = "#000000";
        ctx.stroke();
        ctx.fillStyle = "#000000";
        ctx.font = "bold " + Math.round(13 * unitScale * Math.min(1.5, iconScaleMult)) + "px monospace";
        ctx.textAlign = "center";
        ctx.fillText(String(songEffects.oppIconOverride || chart.player2 || "DAD").slice(0, 3).toUpperCase(), 0, 5 * unitScale);
      }
      ctx.restore();

      var bfChosen = songEffects.bfIconOverride && customHud.bfAltIcon
        ? { img: customHud.bfAltIcon, single: true }
        : (bfWinning && customHud.bfWinIcon
          ? { img: customHud.bfWinIcon, single: true }
          : (bfLosing && customHud.bfLoseIcon
            ? { img: customHud.bfLoseIcon, single: true }
            : (customHud.bfIcon && !songEffects.bfIconOverride ? { img: customHud.bfIcon, single: false } : null)));

      var bfCx = splitX + iconGap;
      ctx.save();
      ctx.translate(bfCx, iconY);
      ctx.rotate((bop.bfTiltDeg * Math.PI) / 180);
      if (bfChosen) {
        drawHealthIcon(
          ctx,
          bfChosen.img,
          0,
          0,
          iconTarget,
          bfChosen.single ? false : bfLosing,
          bfChosen.single ? false : bfWinning,
          bfChosen.single,
          false
        );
      } else {
        var bfR = 22 * unitScale * iconScaleMult * bop.scale;
        ctx.beginPath();
        ctx.arc(0, 0, bfR, 0, Math.PI * 2);
        ctx.fillStyle = bfColor;
        ctx.fill();
        ctx.lineWidth = 3 * unitScale;
        ctx.strokeStyle = "#000000";
        ctx.stroke();
        ctx.fillStyle = "#000000";
        ctx.font = "bold " + Math.round(13 * unitScale * Math.min(1.5, iconScaleMult)) + "px monospace";
        ctx.textAlign = "center";
        ctx.fillText(String(songEffects.bfIconOverride || chart.player1 || "BF").slice(0, 3).toUpperCase(), 0, 5 * unitScale);
      }
      ctx.restore();

      var rp = customHud.ratingPopup || {};
      var digitPngs = rp.digitPngs || {};
      var ratingPngs = rp.ratingPngs || {};
      var hasAnyDigitPng = Object.keys(digitPngs).some(function (k) { return Boolean(digitPngs[k]); });

      if (customHud.showScoreText !== false) {
        if (rp.enabled !== false && hasAnyDigitPng) {
          var scoreStr = String(hudStats.score);
          var scoreDigitStep = 20 * unitScale;
          var scoreY = effDownscroll ? barY + barH + 22 * unitScale : barY - 22 * unitScale;
          var scoreStartX = centerX - ((scoreStr.length - 1) * scoreDigitStep) / 2;
          for (var si = 0; si < scoreStr.length; si++) {
            var dImg = digitPngs[Number(scoreStr[si])];
            if (dImg) {
              drawIndividualSprite(ctx, dImg, scoreStartX + si * scoreDigitStep, scoreY, 24 * unitScale, 0.96);
            }
          }
        }
        var hudLine = "Score: " + hudStats.score + " | Misses: " + hudStats.misses + " | Rating: " + hudStats.ratingLabel + " (" + hudStats.accuracyPct.toFixed(1) + "%) | Combo: " + hudStats.combo;
        if (customHud.customHudTitle) hudLine += " | " + customHud.customHudTitle;
        ctx.fillStyle = "#000000";
        ctx.font = "bold " + Math.round(14 * unitScale * statsFontScale) + "px " + statsFontFamily;
        ctx.textAlign = "center";
        ctx.fillText(hudLine, centerX + 1.5, barY + barH + 25.5 * unitScale);
        ctx.fillStyle = statsFontColor;
        ctx.fillText(hudLine, centerX, barY + barH + 24 * unitScale);
      }
      ctx.restore();

      // Hit Rating & Combo Popup (Individual PNGs incl. Miss OR Sparrow XML OR Text Fallback)
      var hasCustomRp = rp.enabled !== false && (
        Boolean(ratingPngs.sick || ratingPngs.good || ratingPngs.bad || ratingPngs.shit || ratingPngs.miss) ||
        hasAnyDigitPng ||
        (rp.image && (rp.detectedRatings > 0 || rp.detectedDigits > 0))
      );
      if (customHud.showRatingPopup !== false && (hudStats.combo > 0 || hudStats.ratingLabel === "Miss") && hudStats.lastHitAgeMs <= 520) {
        var animStyle = customHud.ratingComboAnim || "CLASSIC_HOP";
        var age = hudStats.lastHitAgeMs;
        var ratingMotion = evaluateRatingComboMotion(animStyle, age, unitScale, -1);

        if (hasCustomRp) {
          var rpCx = width * 0.56 + ratingMotion.dx;
          var rpCy = height * 0.44 + ratingMotion.dy;

          var rl = String(hudStats.ratingLabel || "").toLowerCase();
          var indRatingImg = rl.indexOf("miss") >= 0
            ? ratingPngs.miss
            : (rl.indexOf("good") >= 0
              ? ratingPngs.good
              : (rl.indexOf("bad") >= 0
                ? ratingPngs.bad
                : (rl.indexOf("shit") >= 0 ? ratingPngs.shit : ratingPngs.sick)));

          if (indRatingImg) {
            drawIndividualSprite(ctx, indRatingImg, rpCx, rpCy, 118 * unitScale, ratingMotion.alpha, ratingMotion.angleDeg, ratingMotion.scaleX, ratingMotion.scaleY);
          } else if (rp.image) {
            var ratingSub = FC.ratingFrameForLabel ? FC.ratingFrameForLabel(rp, hudStats.ratingLabel, age) : null;
            if (ratingSub) {
              drawSparrowSprite(ctx, rp.image, ratingSub, rpCx, rpCy, 156 * unitScale, ratingMotion.angleDeg, ratingMotion.scaleX, ratingMotion.scaleY, ratingMotion.alpha, false);
            }
          }

          if (hudStats.combo > 0 && (hasAnyDigitPng || (rp.image && rp.detectedDigits > 0))) {
            var dStr = String(hudStats.combo).padStart(3, "0");
            var stepDigit = 34 * unitScale;
            var baseComboX = width * 0.56;
            var baseComboY = height * 0.44 + 54 * unitScale;
            var startDx = baseComboX - ((dStr.length - 1) * stepDigit) / 2;
            for (var di = 0; di < dStr.length; di++) {
              var dMotion = evaluateRatingComboMotion(animStyle, age, unitScale, di);
              var digitNum = Number(dStr[di]);
              var indDigitImg = digitPngs[digitNum];
              var dCx = startDx + di * stepDigit + dMotion.dx;
              var dCy = baseComboY + dMotion.dy;
              if (indDigitImg) {
                drawIndividualSprite(ctx, indDigitImg, dCx, dCy, 46 * unitScale, dMotion.alpha, dMotion.angleDeg, dMotion.scaleX, dMotion.scaleY);
              } else if (rp.image) {
                var digitSub = FC.ratingFrameForDigit ? FC.ratingFrameForDigit(rp, digitNum, age) : null;
                if (digitSub) {
                  drawSparrowSprite(ctx, rp.image, digitSub, dCx, dCy, 48 * unitScale, dMotion.angleDeg, dMotion.scaleX, dMotion.scaleY, dMotion.alpha, false);
                }
              }
            }
          }
        } else if (hudStats.lastHitAgeMs <= 480) {
          var popColor = hudStats.ratingLabel === "Miss" ? "#FF1E38" : (statsFontColor && statsFontColor !== "#FFFFFF" ? statsFontColor : "#00E5FF");
          var popX = width * 0.56 + ratingMotion.dx;
          var popY = height * 0.44 + ratingMotion.dy;
          ctx.save();
          ctx.globalAlpha = ratingMotion.alpha;
          ctx.translate(popX, popY);
          if (ratingMotion.angleDeg) ctx.rotate((ratingMotion.angleDeg * Math.PI) / 180);
          ctx.scale(ratingMotion.scaleX, ratingMotion.scaleY);
          ctx.textAlign = "center";
          ctx.font = "bold " + Math.round(28 * unitScale * statsFontScale) + "px " + statsFontFamily;
          ctx.fillStyle = "#000000";
          var popText = hudStats.ratingLabel === "Miss" ? "MISS" : hudStats.ratingLabel + " x" + hudStats.combo;
          ctx.fillText(popText, 2, 2);
          ctx.fillStyle = popColor;
          ctx.fillText(popText, 0, 0);
          ctx.restore();
        }
      }
    }

    // 5. Event Camera Flash (Event text notices removed)
    if (songEffects.flashAlpha > 0.01) {
      ctx.save();
      ctx.fillStyle = "rgba(255,255,255," + songEffects.flashAlpha + ")";
      ctx.fillRect(0, 0, width, height);
      ctx.restore();
    }

    if (windowActive) {
      ctx.restore(); // pop inner clip + scale
      if (windowConfig.showBorder !== false) {
        drawRoundedRect(ctx, -winW / 2, -winH / 2, winW, winH, winR);
        ctx.strokeStyle = windowConfig.accentColor || "#00E5FF";
        ctx.lineWidth = Math.max(1.5, 2.8 * unitScale);
        ctx.stroke();
      }
      ctx.restore(); // pop window outer transform
    }

    return songEffects;
  }

  function renderNoteskinPreview(canvas, noteskin) {
    var ctx = canvas.getContext("2d", { alpha: true });
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    if (!noteskin || !noteskin.image || !noteskin.atlas) return;
    var stepX = canvas.width / 4;
    DIR_NAMES.forEach(function (dir, i) {
      var set = noteskin.atlas.byDirection[dir];
      var sub = (set && set.noteArrow[0]) || (set && set.idleReceptor[0]);
      if (sub) {
        drawSparrowSprite(ctx, noteskin.image, sub, stepX * i + stepX / 2, canvas.height / 2, 76, 0, 1, 1, 1, false);
      }
    });
  }

  function renderSplashPreview(canvas, customSplash) {
    var ctx = canvas.getContext("2d", { alpha: true });
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    if (!customSplash || !customSplash.image || !customSplash.byDirection) return;
    var stepX = canvas.width / 4;
    DIR_NAMES.forEach(function (dir, i) {
      var sub = FC.splashFrameAt ? FC.splashFrameAt(customSplash, dir, 0.35) : null;
      if (sub) {
        drawSparrowSprite(ctx, customSplash.image, sub, stepX * i + stepX / 2, canvas.height / 2, 82, 0, 1, 1, 1, false);
      }
    });
  }

  function renderRatingPreview(canvas, ratingPopup) {
    if (!canvas) return;
    var ctx = canvas.getContext("2d", { alpha: true });
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    if (!ratingPopup) return;
    var items = [];
    var rPngs = ratingPopup.ratingPngs || {};
    var dPngs = ratingPopup.digitPngs || {};
    ["sick", "good", "bad", "shit", "miss"].forEach(function (lbl) {
      if (rPngs[lbl]) {
        items.push({ type: "img", img: rPngs[lbl] });
      } else if (ratingPopup.image && FC.ratingFrameForLabel) {
        var sub = FC.ratingFrameForLabel(ratingPopup, lbl, 0);
        if (sub) items.push({ type: "sub", sub: sub });
      }
    });
    for (var d = 0; d <= 9; d++) {
      if (dPngs[d]) {
        items.push({ type: "img", img: dPngs[d] });
      } else if (d <= 2 && ratingPopup.image && FC.ratingFrameForDigit) {
        var dSub = FC.ratingFrameForDigit(ratingPopup, d, 0);
        if (dSub) items.push({ type: "sub", sub: dSub });
      }
    }
    if (!items.length) return;
    var stepX = canvas.width / items.length;
    items.forEach(function (it, i) {
      var cx = stepX * i + stepX / 2;
      var cy = canvas.height / 2;
      var target = Math.min(stepX * 0.85, canvas.height * 0.72);
      if (it.type === "img") {
        drawIndividualSprite(ctx, it.img, cx, cy, target, 1);
      } else if (ratingPopup.image) {
        drawSparrowSprite(ctx, ratingPopup.image, it.sub, cx, cy, target, 0, 1, 1, 1, false);
      }
    });
  }

  FC.createScrollTimeline = createScrollTimeline;
  FC.evaluateHudStats = evaluateHudStats;
  FC.evaluateSongEvents = evaluateSongEvents;
  FC.laneGeometryBlended = laneGeometryBlended;
  FC.computeIconBop = computeIconBop;
  FC.resolveCharacterColorHex = resolveCharacterColorHex;
  FC.resolveStatsFontFamily = resolveStatsFontFamily;
  FC.renderStageFrame = renderStageFrame;
  FC.renderNoteskinPreview = renderNoteskinPreview;
  FC.renderSplashPreview = renderSplashPreview;
  FC.renderRatingPreview = renderRatingPreview;
})(window.FunkinChart = window.FunkinChart || {});
