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

  function evaluateLaneTransform(lane, timeMs, currentStep, events) {
    var totalX = 0;
    var totalY = 0;
    var totalAngle = 0;
    var totalScaleX = 1;
    var totalScaleY = 1;
    var totalAlpha = 1;

    var secTime = timeMs / 1000.0;
    var lanePhase = (lane % 4) * 0.85 + (lane >= 4 ? 1.5 : 0);

    for (var i = 0; i < events.length; i++) {
      var ev = events[i];
      if (!targetMatchesLane(ev.target, lane)) continue;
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

      if (weight === 0) continue;

      var wavePhase = secTime * ev.waveSpeed * 2 * Math.PI + lanePhase;
      var waveX = Math.sin(wavePhase) * ev.waveAmpX;
      var waveY = Math.cos(wavePhase) * ev.waveAmpY;
      var drunkX = Math.sin(secTime * 2.4 + lane * 0.65) * ev.drunkAmp;
      var drunkY = Math.cos(secTime * 3.1 + lane * 0.9) * (ev.drunkAmp * 0.6);

      totalX += (ev.offsetX + waveX + drunkX) * weight;
      totalY += (ev.offsetY + waveY + drunkY) * weight;
      totalAngle += ev.angleDeg * weight;
      totalScaleX *= 1 + (ev.scaleX - 1) * weight;
      totalScaleY *= 1 + (ev.scaleY - 1) * weight;
      totalAlpha *= 1 + (ev.alpha - 1) * weight;
    }

    return {
      offsetX: totalX,
      offsetY: totalY,
      angleDeg: totalAngle,
      scaleX: Math.max(0.1, Math.min(3.5, totalScaleX)),
      scaleY: Math.max(0.1, Math.min(3.5, totalScaleY)),
      alpha: Math.max(0, Math.min(1, totalAlpha))
    };
  }

  var MOD_PRESETS = ["Wave Strum", "Drunk Sway", "360 Spin Drop", "Beat Bounce", "Ghost Fade", "Bounce Shift"];

  function createPresetEvent(presetName, startStep) {
    var safeStart = Math.max(0, Math.round(startStep || 0));
    var base = {
      id: FC.nextId(),
      name: presetName,
      target: "ALL",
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
      alpha: 1
    };
    switch (presetName) {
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
        break;
      case "Bounce Shift":
        base.target = "PLAYER";
        base.easing = "BOUNCE_OUT";
        base.behavior = "TWEEN_HOLD";
        base.offsetX = -48;
        break;
    }
    return base;
  }

  FC.MOD_PRESETS = MOD_PRESETS;
  FC.targetMatchesLane = targetMatchesLane;
  FC.evaluateLaneTransform = evaluateLaneTransform;
  FC.createPresetEvent = createPresetEvent;
})(window.FunkinChart = window.FunkinChart || {});
