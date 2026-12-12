(function (FC) {
  "use strict";

  function clamp01(v) {
    return Math.max(0, Math.min(1, v));
  }

  function bounceOut(t) {
    var n1 = 7.5625;
    var d1 = 2.75;
    if (t < 1 / d1) return n1 * t * t;
    if (t < 2 / d1) {
      t -= 1.5 / d1;
      return n1 * t * t + 0.75;
    }
    if (t < 2.5 / d1) {
      t -= 2.25 / d1;
      return n1 * t * t + 0.9375;
    }
    t -= 2.625 / d1;
    return n1 * t * t + 0.984375;
  }

  function applyEasing(easing, rawT) {
    var t = clamp01(rawT);
    switch (easing) {
      case "LINEAR":
        return t;
      case "SINE_IN_OUT":
        return -(Math.cos(Math.PI * t) - 1) / 2;
      case "QUAD_OUT":
        return 1 - (1 - t) * (1 - t);
      case "CUBIC_IN_OUT":
        return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
      case "BACK_OUT": {
        var c1 = 1.70158;
        var c3 = c1 + 1;
        return 1 + c3 * Math.pow(t - 1, 3) + c1 * Math.pow(t - 1, 2);
      }
      case "ELASTIC_OUT": {
        if (t === 0 || t === 1) return t;
        var c4 = (2 * Math.PI) / 3;
        return Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * c4) + 1;
      }
      case "BOUNCE_OUT":
        return bounceOut(t);
      default:
        return t;
    }
  }

  function targetMatchesLane(target, lane) {
    switch (target) {
      case "ALL": return true;
      case "OPPONENT": return lane >= 0 && lane <= 3;
      case "PLAYER": return lane >= 4 && lane <= 7;
      case "LANE_0": return lane === 0;
      case "LANE_1": return lane === 1;
      case "LANE_2": return lane === 2;
      case "LANE_3": return lane === 3;
      case "LANE_4": return lane === 4;
      case "LANE_5": return lane === 5;
      case "LANE_6": return lane === 6;
      case "LANE_7": return lane === 7;
      default: return true;
    }
  }

  function eventMatchesLane(ev, lane) {
    if (Array.isArray(ev.targetLanes) && ev.targetLanes.length > 0) {
      return ev.targetLanes.indexOf(lane) >= 0;
    }
    return targetMatchesLane(ev.target || "ALL", lane);
  }

  function effectiveLanesForEvent(ev) {
    if (Array.isArray(ev.targetLanes) && ev.targetLanes.length > 0) {
      return ev.targetLanes.slice().sort(function (a, b) { return a - b; });
    }
    var out = [];
    for (var l = 0; l <= 7; l++) {
      if (targetMatchesLane(ev.target || "ALL", l)) out.push(l);
    }
    return out;
  }

  function lerp(a, b, t) {
    return a + (b - a) * t;
  }

  function evaluateLaneTransform(lane, timeMs, currentStep, events) {
    var secTime = timeMs / 1000.0;
    var lanePhase = (lane % 4) * 0.85 + (lane >= 4 ? 1.5 : 0);

    var laneEvents = [];
    for (var i = 0; i < events.length; i++) {
      if (eventMatchesLane(events[i], lane)) laneEvents.push(events[i]);
    }

    // 1. Keyframe-chain events (KEYFRAME_EASE & STEP_INSTANT)
    var kfX = 0;
    var kfY = 0;
    var kfAngle = 0;
    var kfScaleX = 1;
    var kfScaleY = 1;
    var kfAlpha = 1;
    var kfNoteAlpha = 1;
    var kfNotesVisible = true;
    var kfStrumsVisible = true;

    var keyframeChain = laneEvents
      .filter(function (e) { return e.behavior === "KEYFRAME_EASE" || e.behavior === "STEP_INSTANT"; })
      .sort(function (a, b) { return a.startStep - b.startStep; });

    for (var ki = 0; ki < keyframeChain.length; ki++) {
      var kf = keyframeChain[ki];
      if (currentStep < kf.startStep) break;
      var mirrorSign = kf.mutualMirror && lane >= 4 ? -1 : 1;

      var wavePhaseKf = secTime * (kf.waveSpeed || 1.5) * 2 * Math.PI + lanePhase;
      var waveXKf = Math.sin(wavePhaseKf) * (kf.waveAmpX || 0) * mirrorSign;
      var waveYKf = Math.cos(wavePhaseKf) * (kf.waveAmpY || 0);
      var drunkXKf = Math.sin(secTime * 2.4 + lane * 0.65) * (kf.drunkAmp || 0) * mirrorSign;
      var drunkYKf = Math.cos(secTime * 3.1 + lane * 0.9) * ((kf.drunkAmp || 0) * 0.6);

      var targetX = (kf.offsetX || 0) * mirrorSign + waveXKf + drunkXKf;
      var targetY = (kf.offsetY || 0) + waveYKf + drunkYKf;
      var targetAngle = (kf.angleDeg || 0) * mirrorSign;
      var targetScaleX = kf.scaleX != null ? kf.scaleX : 1;
      var targetScaleY = kf.scaleY != null ? kf.scaleY : 1;
      var targetNotesVis = kf.notesVisible !== false;
      var targetStrumsVis = kf.strumsVisible !== false;
      var targetAlpha = targetStrumsVis ? (kf.alpha != null ? kf.alpha : 1) : 0;
      var targetNoteAlpha = targetNotesVis ? (kf.noteAlpha != null ? kf.noteAlpha : 1) : 0;

      var kfSpan = Math.max(0.01, (kf.endStep || (kf.startStep + 4)) - kf.startStep);
      if (kf.behavior === "STEP_INSTANT" || currentStep >= kf.endStep) {
        kfX = targetX;
        kfY = targetY;
        kfAngle = targetAngle;
        kfScaleX = targetScaleX;
        kfScaleY = targetScaleY;
        kfAlpha = targetAlpha;
        kfNoteAlpha = targetNoteAlpha;
        kfNotesVisible = targetNotesVis;
        kfStrumsVisible = targetStrumsVis;
      } else {
        var rawT = clamp01((currentStep - kf.startStep) / kfSpan);
        var easedT = applyEasing(kf.easing, rawT);
        kfX = lerp(kfX, targetX, easedT);
        kfY = lerp(kfY, targetY, easedT);
        kfAngle = lerp(kfAngle, targetAngle, easedT);
        kfScaleX = lerp(kfScaleX, targetScaleX, easedT);
        kfScaleY = lerp(kfScaleY, targetScaleY, easedT);
        kfAlpha = lerp(kfAlpha, targetAlpha, easedT);
        kfNoteAlpha = lerp(kfNoteAlpha, targetNoteAlpha, easedT);
        if (!targetNotesVis && rawT >= 0.999) kfNotesVisible = false;
        else if (targetNotesVis) kfNotesVisible = true;
        if (!targetStrumsVis && rawT >= 0.999) kfStrumsVisible = false;
        else if (targetStrumsVis) kfStrumsVisible = true;
      }
    }

    // 2. Layered envelope events (ACTIVE_WINDOW / TWEEN_HOLD / PING_PONG)
    var addX = 0;
    var addY = 0;
    var addAngle = 0;
    var multScaleX = 1;
    var multScaleY = 1;
    var multAlpha = 1;
    var multNoteAlpha = 1;
    var envNotesVis = true;
    var envStrumsVis = true;

    for (var li = 0; li < laneEvents.length; li++) {
      var ev = laneEvents[li];
      if (ev.behavior === "KEYFRAME_EASE" || ev.behavior === "STEP_INSTANT") continue;
      var span = Math.max(0.25, ev.endStep - ev.startStep);
      var weight = 0;

      if (ev.behavior === "TWEEN_HOLD") {
        if (currentStep < ev.startStep) weight = 0;
        else if (currentStep >= ev.endStep) weight = 1;
        else weight = applyEasing(ev.easing, (currentStep - ev.startStep) / span);
      } else if (ev.behavior === "ACTIVE_WINDOW") {
        if (currentStep >= ev.startStep && currentStep <= ev.endStep) {
          var localT = clamp01((currentStep - ev.startStep) / span);
          if (localT < 0.15) weight = applyEasing(ev.easing, localT / 0.15);
          else if (localT > 0.85) weight = applyEasing(ev.easing, (1 - localT) / 0.15);
          else weight = 1;
        }
      } else if (ev.behavior === "PING_PONG") {
        if (currentStep >= ev.startStep && currentStep <= ev.endStep) {
          var half = span / 2;
          var dist = currentStep - ev.startStep;
          if (dist <= half) weight = applyEasing(ev.easing, dist / half);
          else weight = applyEasing(ev.easing, 1 - (dist - half) / half);
        }
      }

      if (weight <= 0.0001) continue;

      var evMirrorSign = ev.mutualMirror && lane >= 4 ? -1 : 1;
      var wavePhase = secTime * (ev.waveSpeed || 1.5) * 2 * Math.PI + lanePhase;
      var waveX = Math.sin(wavePhase) * (ev.waveAmpX || 0) * evMirrorSign;
      var waveY = Math.cos(wavePhase) * (ev.waveAmpY || 0);
      var drunkX = Math.sin(secTime * 2.4 + lane * 0.65) * (ev.drunkAmp || 0) * evMirrorSign;
      var drunkY = Math.cos(secTime * 3.1 + lane * 0.9) * ((ev.drunkAmp || 0) * 0.6);

      addX += ((ev.offsetX || 0) * evMirrorSign + waveX + drunkX) * weight;
      addY += ((ev.offsetY || 0) + waveY + drunkY) * weight;
      addAngle += (ev.angleDeg || 0) * evMirrorSign * weight;
      multScaleX *= 1 + ((ev.scaleX != null ? ev.scaleX : 1) - 1) * weight;
      multScaleY *= 1 + ((ev.scaleY != null ? ev.scaleY : 1) - 1) * weight;
      multAlpha *= 1 + ((ev.alpha != null ? ev.alpha : 1) - 1) * weight;
      multNoteAlpha *= 1 + ((ev.noteAlpha != null ? ev.noteAlpha : 1) - 1) * weight;
      if (ev.notesVisible === false && weight >= 0.98) envNotesVis = false;
      if (ev.strumsVisible === false && weight >= 0.98) envStrumsVis = false;
    }

    return {
      offsetX: kfX + addX,
      offsetY: kfY + addY,
      angleDeg: kfAngle + addAngle,
      scaleX: Math.max(0.05, Math.min(8.0, kfScaleX * multScaleX)),
      scaleY: Math.max(0.05, Math.min(8.0, kfScaleY * multScaleY)),
      alpha: kfStrumsVisible && envStrumsVis ? clamp01(kfAlpha * multAlpha) : 0,
      noteAlpha: kfNotesVisible && envNotesVis ? clamp01(kfNoteAlpha * multNoteAlpha) : 0,
      notesVisible: kfNotesVisible && envNotesVis,
      strumsVisible: kfStrumsVisible && envStrumsVis
    };
  }

  function evaluateLayoutState(currentStep, baseDownscroll, baseMiddlescroll, events) {
    var downBlend = baseDownscroll ? 1 : 0;
    var midBlend = baseMiddlescroll ? 1 : 0;
    var sorted = (events || []).slice().sort(function (a, b) {
      return (a.startStep - b.startStep) || (a.endStep - b.endStep);
    });
    for (var i = 0; i < sorted.length; i++) {
      var ev = sorted[i];
      if (currentStep < ev.startStep) continue;
      var span = Math.max(0.01, (ev.endStep || (ev.startStep + 1)) - ev.startStep);
      var factor = 0;
      if (ev.behavior === "STEP_INSTANT") {
        factor = 1;
      } else if (ev.behavior === "KEYFRAME_EASE" || ev.behavior === "TWEEN_HOLD") {
        factor = currentStep >= ev.endStep ? 1 : applyEasing(ev.easing, clamp01((currentStep - ev.startStep) / span));
      } else if (ev.behavior === "ACTIVE_WINDOW") {
        if (currentStep <= ev.endStep) {
          var localT = clamp01((currentStep - ev.startStep) / span);
          if (localT < 0.15) factor = applyEasing(ev.easing, localT / 0.15);
          else if (localT > 0.85) factor = applyEasing(ev.easing, (1 - localT) / 0.15);
          else factor = 1;
        }
      } else if (ev.behavior === "PING_PONG") {
        if (currentStep <= ev.endStep) {
          var half = span / 2;
          var dist = currentStep - ev.startStep;
          factor = dist <= half
            ? applyEasing(ev.easing, dist / half)
            : applyEasing(ev.easing, 1 - (dist - half) / half);
        }
      }
      if (ev.scrollMode === "DOWNSCROLL") downBlend = lerp(downBlend, 1, factor);
      else if (ev.scrollMode === "UPSCROLL") downBlend = lerp(downBlend, 0, factor);

      if (ev.middlescrollMode === "MIDDLESCROLL") midBlend = lerp(midBlend, 1, factor);
      else if (ev.middlescrollMode === "SIDESCROLL") midBlend = lerp(midBlend, 0, factor);
    }
    var cDown = clamp01(downBlend);
    var cMid = clamp01(midBlend);
    return {
      downscroll: cDown >= 0.5,
      downscrollBlend: cDown,
      middlescroll: cMid >= 0.5,
      middlescrollBlend: cMid
    };
  }

  function evaluateWindowTransform(currentStep, events) {
    var kfX = 0;
    var kfY = 0;
    var kfW = 1;
    var kfH = 1;
    var kfAngle = 0;
    var kfAlpha = 1;

    var winEvents = (events || []).filter(function (e) { return Boolean(e.affectWindow); });
    var kfChain = winEvents
      .filter(function (e) { return e.behavior === "KEYFRAME_EASE" || e.behavior === "STEP_INSTANT"; })
      .sort(function (a, b) { return a.startStep - b.startStep; });

    for (var ki = 0; ki < kfChain.length; ki++) {
      var kf = kfChain[ki];
      if (currentStep < kf.startStep) break;
      var tX = kf.winOffsetX || 0;
      var tY = kf.winOffsetY || 0;
      var tW = kf.winWidthScale != null ? kf.winWidthScale : 1;
      var tH = kf.winHeightScale != null ? kf.winHeightScale : 1;
      var tAng = kf.winAngleDeg || 0;
      var tAlp = clamp01(kf.winAlpha != null ? kf.winAlpha : 1);
      var span = Math.max(0.01, (kf.endStep || (kf.startStep + 4)) - kf.startStep);
      if (kf.behavior === "STEP_INSTANT" || currentStep >= kf.endStep) {
        kfX = tX; kfY = tY; kfW = tW; kfH = tH; kfAngle = tAng; kfAlpha = tAlp;
      } else {
        var eT = applyEasing(kf.easing, clamp01((currentStep - kf.startStep) / span));
        kfX = lerp(kfX, tX, eT);
        kfY = lerp(kfY, tY, eT);
        kfW = lerp(kfW, tW, eT);
        kfH = lerp(kfH, tH, eT);
        kfAngle = lerp(kfAngle, tAng, eT);
        kfAlpha = lerp(kfAlpha, tAlp, eT);
      }
    }

    var addX = 0;
    var addY = 0;
    var multW = 1;
    var multH = 1;
    var addAngle = 0;
    var multAlpha = 1;

    for (var i = 0; i < winEvents.length; i++) {
      var ev = winEvents[i];
      if (ev.behavior === "KEYFRAME_EASE" || ev.behavior === "STEP_INSTANT") continue;
      var spanE = Math.max(0.25, ev.endStep - ev.startStep);
      var w = 0;
      if (ev.behavior === "TWEEN_HOLD") {
        if (currentStep < ev.startStep) w = 0;
        else if (currentStep >= ev.endStep) w = 1;
        else w = applyEasing(ev.easing, (currentStep - ev.startStep) / spanE);
      } else if (ev.behavior === "ACTIVE_WINDOW") {
        if (currentStep >= ev.startStep && currentStep <= ev.endStep) {
          var lT = clamp01((currentStep - ev.startStep) / spanE);
          if (lT < 0.15) w = applyEasing(ev.easing, lT / 0.15);
          else if (lT > 0.85) w = applyEasing(ev.easing, (1 - lT) / 0.15);
          else w = 1;
        }
      } else if (ev.behavior === "PING_PONG") {
        if (currentStep >= ev.startStep && currentStep <= ev.endStep) {
          var half = spanE / 2;
          var dist = currentStep - ev.startStep;
          w = dist <= half
            ? applyEasing(ev.easing, dist / half)
            : applyEasing(ev.easing, 1 - (dist - half) / half);
        }
      }
      if (w <= 0.0001) continue;
      addX += (ev.winOffsetX || 0) * w;
      addY += (ev.winOffsetY || 0) * w;
      multW *= 1 + ((ev.winWidthScale != null ? ev.winWidthScale : 1) - 1) * w;
      multH *= 1 + ((ev.winHeightScale != null ? ev.winHeightScale : 1) - 1) * w;
      addAngle += (ev.winAngleDeg || 0) * w;
      multAlpha *= 1 + ((ev.winAlpha != null ? ev.winAlpha : 1) - 1) * w;
    }

    return {
      offsetX: kfX + addX,
      offsetY: kfY + addY,
      widthScale: Math.max(0.15, Math.min(2.2, kfW * multW)),
      heightScale: Math.max(0.15, Math.min(2.2, kfH * multH)),
      angleDeg: kfAngle + addAngle,
      alpha: clamp01(kfAlpha * multAlpha)
    };
  }

  var MOD_PRESETS = [
    "Keyframe Slide",
    "Reset All",
    "Mutual Mirror Squeeze",
    "Mutual Orbit Swap",
    "To Downscroll",
    "To Upscroll",
    "To Middlescroll",
    "To Sidescroll",
    "Opp to BF Side",
    "BF to Opp Side",
    "Spiral Vortex",
    "Upside Flip",
    "ZigZag Snap",
    "Shrink & Fade",
    "Pulse Zoom",
    "Split Spread",
    "Hide Opp Notes",
    "Show Opp Notes",
    "Hide BF Notes",
    "Fade Notes 35%",
    "Hide Strums",
    "Wave Strum",
    "Drunk Sway",
    "360 Spin Drop",
    "Beat Bounce",
    "Ghost Fade",
    "Bounce Shift",
    "Window Orbit",
    "Window Squeeze Resize",
    "Window Shake Pop",
    "Window Spin Shrink",
    "Window Corner Minimize",
    "Window Center Reset"
  ];

  function createPresetEvent(presetName, startStep) {
    var safeStart = Math.max(0, Math.round(startStep || 0));
    var base = {
      id: FC.nextId(),
      name: presetName,
      target: "ALL",
      targetLanes: [],
      mutualMirror: false,
      scrollMode: "INHERIT",
      middlescrollMode: "INHERIT",
      startStep: safeStart,
      endStep: safeStart + 16,
      easing: "SINE_IN_OUT",
      behavior: "ACTIVE_WINDOW",
      offsetX: 0,
      offsetY: 0,
      waveAmpX: 0,
      waveAmpY: 0,
      waveSpeed: 1.5,
      drunkAmp: 0,
      angleDeg: 0,
      scaleX: 1,
      scaleY: 1,
      alpha: 1,
      noteAlpha: 1,
      notesVisible: true,
      strumsVisible: true,
      affectWindow: false,
      winOffsetX: 0,
      winOffsetY: 0,
      winWidthScale: 1,
      winHeightScale: 1,
      winAngleDeg: 0,
      winAlpha: 1
    };
    switch (presetName) {
      case "Mutual Mirror Squeeze":
        base.target = "ALL";
        base.targetLanes = [0, 1, 2, 3, 4, 5, 6, 7];
        base.mutualMirror = true;
        base.endStep = safeStart + 16;
        base.easing = "BACK_OUT";
        base.behavior = "PING_PONG";
        base.offsetX = 140;
        base.offsetY = -20;
        break;
      case "Mutual Orbit Swap":
        base.target = "ALL";
        base.targetLanes = [0, 1, 2, 3, 4, 5, 6, 7];
        base.mutualMirror = true;
        base.endStep = safeStart + 16;
        base.easing = "CUBIC_IN_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.offsetX = 576;
        base.angleDeg = 180;
        break;
      case "To Downscroll":
        base.endStep = safeStart + 1;
        base.easing = "LINEAR";
        base.behavior = "STEP_INSTANT";
        base.scrollMode = "DOWNSCROLL";
        break;
      case "To Upscroll":
        base.endStep = safeStart + 1;
        base.easing = "LINEAR";
        base.behavior = "STEP_INSTANT";
        base.scrollMode = "UPSCROLL";
        break;
      case "To Middlescroll":
        base.endStep = safeStart + 12;
        base.easing = "CUBIC_IN_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.middlescrollMode = "MIDDLESCROLL";
        break;
      case "To Sidescroll":
        base.endStep = safeStart + 12;
        base.easing = "CUBIC_IN_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.middlescrollMode = "SIDESCROLL";
        break;
      case "Keyframe Slide":
        base.endStep = safeStart + 16;
        base.easing = "BACK_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.offsetX = 64;
        base.offsetY = 20;
        base.angleDeg = 180;
        break;
      case "Reset All":
        base.endStep = safeStart + 8;
        base.easing = "QUAD_OUT";
        base.behavior = "KEYFRAME_EASE";
        break;
      case "Opp to BF Side":
        base.target = "OPPONENT";
        base.targetLanes = [0, 1, 2, 3];
        base.endStep = safeStart + 12;
        base.easing = "CUBIC_IN_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.offsetX = 576;
        break;
      case "BF to Opp Side":
        base.target = "PLAYER";
        base.targetLanes = [4, 5, 6, 7];
        base.endStep = safeStart + 12;
        base.easing = "CUBIC_IN_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.offsetX = -576;
        break;
      case "Spiral Vortex":
        base.endStep = safeStart + 32;
        base.waveAmpX = 48;
        base.waveAmpY = 44;
        base.waveSpeed = 2.4;
        base.angleDeg = 360;
        break;
      case "Upside Flip":
        base.endStep = safeStart + 16;
        base.easing = "BACK_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.offsetY = 48;
        base.angleDeg = 180;
        break;
      case "ZigZag Snap":
        base.endStep = safeStart + 16;
        base.easing = "BOUNCE_OUT";
        base.behavior = "PING_PONG";
        base.offsetX = 72;
        base.offsetY = 36;
        break;
      case "Shrink & Fade":
        base.endStep = safeStart + 16;
        base.easing = "QUAD_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.scaleX = 0.55;
        base.scaleY = 0.55;
        base.noteAlpha = 0.45;
        break;
      case "Pulse Zoom":
        base.target = "PLAYER";
        base.endStep = safeStart + 8;
        base.easing = "ELASTIC_OUT";
        base.behavior = "PING_PONG";
        base.scaleX = 1.42;
        base.scaleY = 1.42;
        base.noteAlpha = 0.78;
        break;
      case "Split Spread":
        base.endStep = safeStart + 24;
        base.waveAmpX = 36;
        base.waveSpeed = 1.1;
        base.offsetY = -20;
        base.scaleX = 0.9;
        break;
      case "Hide Opp Notes":
        base.target = "OPPONENT";
        base.targetLanes = [0, 1, 2, 3];
        base.endStep = safeStart + 1;
        base.easing = "LINEAR";
        base.behavior = "STEP_INSTANT";
        base.notesVisible = false;
        base.noteAlpha = 0;
        break;
      case "Show Opp Notes":
        base.target = "OPPONENT";
        base.targetLanes = [0, 1, 2, 3];
        base.endStep = safeStart + 8;
        base.easing = "QUAD_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.notesVisible = true;
        base.noteAlpha = 1;
        break;
      case "Hide BF Notes":
        base.target = "PLAYER";
        base.targetLanes = [4, 5, 6, 7];
        base.endStep = safeStart + 1;
        base.easing = "LINEAR";
        base.behavior = "STEP_INSTANT";
        base.notesVisible = false;
        base.noteAlpha = 0;
        break;
      case "Fade Notes 35%":
        base.target = "PLAYER";
        base.targetLanes = [4, 5, 6, 7];
        base.endStep = safeStart + 12;
        base.easing = "SINE_IN_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.noteAlpha = 0.35;
        break;
      case "Hide Strums":
        base.target = "OPPONENT";
        base.targetLanes = [0, 1, 2, 3];
        base.endStep = safeStart + 1;
        base.easing = "LINEAR";
        base.behavior = "STEP_INSTANT";
        base.strumsVisible = false;
        base.alpha = 0;
        base.noteAlpha = 0.6;
        break;
      case "Wave Strum":
        base.endStep = safeStart + 32;
        base.waveAmpX = 18;
        base.waveAmpY = 26;
        base.waveSpeed = 1.6;
        break;
      case "Drunk Sway":
        base.target = "PLAYER";
        base.endStep = safeStart + 32;
        base.easing = "QUAD_OUT";
        base.drunkAmp = 34;
        base.angleDeg = 12;
        break;
      case "360 Spin Drop":
        base.easing = "BACK_OUT";
        base.behavior = "TWEEN_HOLD";
        base.angleDeg = 360;
        base.offsetY = 24;
        break;
      case "Beat Bounce":
        base.endStep = safeStart + 8;
        base.easing = "ELASTIC_OUT";
        base.behavior = "PING_PONG";
        base.scaleX = 1.32;
        base.scaleY = 0.78;
        base.offsetY = -28;
        break;
      case "Ghost Fade":
        base.target = "OPPONENT";
        base.easing = "CUBIC_IN_OUT";
        base.behavior = "PING_PONG";
        base.alpha = 0.2;
        base.noteAlpha = 0.2;
        break;
      case "Bounce Shift":
        base.target = "PLAYER";
        base.easing = "BOUNCE_OUT";
        base.behavior = "TWEEN_HOLD";
        base.offsetX = -48;
        break;
      case "Window Orbit":
        base.endStep = safeStart + 16;
        base.easing = "SINE_IN_OUT";
        base.behavior = "PING_PONG";
        base.affectWindow = true;
        base.winOffsetX = 140;
        base.winOffsetY = -55;
        base.winAngleDeg = 8;
        break;
      case "Window Squeeze Resize":
        base.endStep = safeStart + 12;
        base.easing = "ELASTIC_OUT";
        base.behavior = "PING_PONG";
        base.affectWindow = true;
        base.winWidthScale = 0.68;
        base.winHeightScale = 1.15;
        break;
      case "Window Shake Pop":
        base.endStep = safeStart + 8;
        base.easing = "BOUNCE_OUT";
        base.behavior = "PING_PONG";
        base.affectWindow = true;
        base.winOffsetX = -60;
        base.winOffsetY = 36;
        base.winWidthScale = 1.12;
        base.winHeightScale = 0.92;
        base.winAngleDeg = -6;
        break;
      case "Window Spin Shrink":
        base.endStep = safeStart + 16;
        base.easing = "BACK_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.affectWindow = true;
        base.winWidthScale = 0.64;
        base.winHeightScale = 0.64;
        base.winAngleDeg = 360;
        break;
      case "Window Corner Minimize":
        base.endStep = safeStart + 12;
        base.easing = "CUBIC_IN_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.affectWindow = true;
        base.winOffsetX = 240;
        base.winOffsetY = 140;
        base.winWidthScale = 0.45;
        base.winHeightScale = 0.45;
        base.winAlpha = 0.85;
        break;
      case "Window Center Reset":
        base.endStep = safeStart + 8;
        base.easing = "QUAD_OUT";
        base.behavior = "KEYFRAME_EASE";
        base.affectWindow = true;
        base.winOffsetX = 0;
        base.winOffsetY = 0;
        base.winWidthScale = 1;
        base.winHeightScale = 1;
        base.winAngleDeg = 0;
        base.winAlpha = 1;
        break;
    }
    return base;
  }

  FC.MOD_PRESETS = MOD_PRESETS;
  FC.targetMatchesLane = targetMatchesLane;
  FC.eventMatchesLane = eventMatchesLane;
  FC.effectiveLanesForEvent = effectiveLanesForEvent;
  FC.evaluateLaneTransform = evaluateLaneTransform;
  FC.evaluateLayoutState = evaluateLayoutState;
  FC.evaluateWindowTransform = evaluateWindowTransform;
  FC.createPresetEvent = createPresetEvent;
})(window.FunkinChart = window.FunkinChart || {});
