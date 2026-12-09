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

  function renderStageFrame(canvas, opts) {
    var ctx = canvas.getContext("2d", { alpha: true });
    var width = canvas.width;
    var height = canvas.height;
    ctx.clearRect(0, 0, width, height);

    var chart = opts.chart;
    var events = opts.modchartEvents || [];
    var timeMs = opts.timeMs || 0;
    var downscroll = Boolean(opts.downscroll);
    var showOpponent = opts.showOpponent !== false;
    var showPlayer = opts.showPlayer !== false;
    var noteskin = opts.noteskin;
    var skinReady = Boolean(noteskin && noteskin.enabled && noteskin.image && noteskin.atlas);

    var unitScale = Math.max(0.45, Math.min(width / 1280, height / 720));
    var noteRadius = 46 * unitScale;
    var spriteTargetPx = 108 * unitScale;
    var laneSpacing = 112 * unitScale;
    var strumY = downscroll ? height - 120 * unitScale : 120 * unitScale;
    var scrollSign = downscroll ? -1 : 1;
    var pxPerMs = 0.45 * Math.max(0.5, chart.speed || 2.4) * unitScale;

    var oppCenterX = showPlayer ? width * 0.27 : width * 0.5;
    var bfCenterX = showOpponent ? width * 0.73 : width * 0.5;

    function laneBaseX(lane) {
      var local = lane % 4;
      var groupCenter = lane < 4 ? oppCenterX : bfCenterX;
      return groupCenter + (local - 1.5) * laneSpacing;
    }

    var currentStep = chart.timeToStep(timeMs);
    var allNotes = chart.allNotesSorted();

    // 1. Receptors
    for (var lane = 0; lane <= 7; lane++) {
      if (lane < 4 && !showOpponent) continue;
      if (lane >= 4 && !showPlayer) continue;

      var transform = FC.evaluateLaneTransform(lane, timeMs, currentStep, events);
      if (transform.alpha <= 0.01) continue;

      var dirName = DIR_NAMES[lane % 4];
      var baseX = laneBaseX(lane) + transform.offsetX * unitScale;
      var baseY = strumY + transform.offsetY * unitScale;

      var hitActive = false;
      for (var nIdx = 0; nIdx < allNotes.length; nIdx++) {
        var nt = allNotes[nIdx];
        if (nt.lane === lane) {
          if (Math.abs(nt.strumTimeMs - timeMs) < 95 || (nt.sustainLengthMs > 0 && timeMs >= nt.strumTimeMs && timeMs <= nt.strumTimeMs + nt.sustainLengthMs)) {
            hitActive = true;
            break;
          }
        }
      }

      var dirSet = skinReady ? noteskin.atlas.byDirection[dirName] : null;
      var receptorSub = null;
      if (skinReady && dirSet) {
        receptorSub = hitActive
          ? FC.frameAt(dirSet.confirmReceptor, timeMs) || FC.frameAt(dirSet.pressReceptor, timeMs) || FC.frameAt(dirSet.idleReceptor, timeMs)
          : FC.frameAt(dirSet.idleReceptor, timeMs);
      }

      if (skinReady && receptorSub) {
        drawSparrowSprite(ctx, noteskin.image, receptorSub, baseX, baseY, spriteTargetPx, transform.angleDeg, transform.scaleX, transform.scaleY, transform.alpha, false);
      } else {
        ctx.save();
        ctx.translate(baseX, baseY);
        ctx.rotate(((transform.angleDeg + DIR_ROT_DEG[dirName]) * Math.PI) / 180);
        var popScale = hitActive ? 1.12 : 1.0;
        ctx.scale(noteRadius * transform.scaleX * popScale, noteRadius * transform.scaleY * popScale);

        drawUnitArrow(ctx, 1.0);
        ctx.fillStyle = hitActive ? DIR_COLORS[dirName] : "#2B2D3C";
        ctx.globalAlpha = hitActive ? transform.alpha : transform.alpha * 0.72;
        ctx.fill();

        ctx.strokeStyle = hitActive ? "#FFFFFF" : "#8C92AC";
        ctx.globalAlpha = transform.alpha;
        ctx.lineWidth = 0.14;
        ctx.lineJoin = "round";
        ctx.stroke();

        if (hitActive) {
          drawUnitArrow(ctx, 0.68);
          ctx.fillStyle = "#FFFFFF";
          ctx.globalAlpha = transform.alpha * 0.45;
          ctx.fill();
        }
        ctx.restore();
      }
    }

    // 2. Sustain holds + tap notes
    var maxLookAheadMs = height / pxPerMs + 600;
    for (var i = 0; i < allNotes.length; i++) {
      var note = allNotes[i];
      if (note.lane < 4 && !showOpponent) continue;
      if (note.lane >= 4 && !showPlayer) continue;

      var noteEndMs = note.strumTimeMs + (note.sustainLengthMs || 0);
      if (noteEndMs < timeMs - 260 || note.strumTimeMs > timeMs + maxLookAheadMs) continue;

      var tr = FC.evaluateLaneTransform(note.lane, timeMs, currentStep, events);
      if (tr.alpha <= 0.01) continue;

      var dir = DIR_NAMES[note.lane % 4];
      var isHurt = String(note.noteType || "").toLowerCase().indexOf("hurt") >= 0;
      var mainColor = isHurt ? "#6A040F" : DIR_COLORS[dir];
      var edgeColor = isHurt ? "#FF1E38" : "#000000";

      var headTime = Math.max(note.strumTimeMs, timeMs);
      var dyHead = (headTime - timeMs) * pxPerMs * scrollSign;
      var noteX = laneBaseX(note.lane) + tr.offsetX * unitScale;
      var noteY = strumY + tr.offsetY * unitScale + dyHead;
      var dirSprites = skinReady ? noteskin.atlas.byDirection[dir] : null;

      // Sustain tail
      if (note.sustainLengthMs > 10 && noteEndMs > timeMs) {
        var tailDy = (noteEndMs - timeMs) * pxPerMs * scrollSign;
        var tailY = strumY + tr.offsetY * unitScale + tailDy;
        var topY = Math.min(noteY, tailY);
        var bottomY = Math.max(noteY, tailY);

        var pieceSub = dirSprites && dirSprites.holdPiece.length ? dirSprites.holdPiece[0] : null;
        var endSub = dirSprites && dirSprites.holdEnd.length ? dirSprites.holdEnd[0] : null;

        if (skinReady && pieceSub) {
          var holdW = 34 * unitScale * tr.scaleX;
          var halfW = holdW / 2;
          var endCapH = endSub ? (endSub.height / Math.max(1, endSub.width)) * holdW : 0;
          var bodyTop = downscroll ? topY + endCapH : topY;
          var bodyBottom = downscroll ? bottomY : Math.max(bodyTop, bottomY - endCapH);

          ctx.save();
          ctx.globalAlpha = tr.alpha * 0.85;
          if (isHurt) ctx.filter = "hue-rotate(-45deg) saturate(1.9) brightness(0.75)";
          if (bodyBottom > bodyTop) {
            ctx.drawImage(noteskin.image, pieceSub.x, pieceSub.y, pieceSub.width, pieceSub.height, noteX - halfW, bodyTop, holdW, bodyBottom - bodyTop);
          }
          if (endSub && endCapH > 1) {
            ctx.save();
            if (downscroll) {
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
          var halfHoldW = 14 * unitScale * tr.scaleX;
          ctx.save();
          drawRoundedRect(ctx, noteX - halfHoldW, topY, halfHoldW * 2, Math.max(4, bottomY - topY), halfHoldW);
          ctx.fillStyle = mainColor;
          ctx.globalAlpha = tr.alpha * 0.68;
          ctx.fill();
          ctx.strokeStyle = edgeColor;
          ctx.globalAlpha = tr.alpha * 0.75;
          ctx.lineWidth = 3 * unitScale;
          ctx.stroke();
          ctx.restore();
        }
      }

      // Tap note head
      if (note.strumTimeMs >= timeMs - 85) {
        var rawNoteDy = (note.strumTimeMs - timeMs) * pxPerMs * scrollSign;
        var headY = strumY + tr.offsetY * unitScale + rawNoteDy;
        var noteSub = skinReady && dirSprites ? FC.frameAt(dirSprites.noteArrow, timeMs) : null;

        if (skinReady && noteSub) {
          drawSparrowSprite(ctx, noteskin.image, noteSub, noteX, headY, spriteTargetPx, tr.angleDeg, tr.scaleX, tr.scaleY, tr.alpha, isHurt);
        } else {
          ctx.save();
          ctx.translate(noteX, headY);
          ctx.rotate(((tr.angleDeg + DIR_ROT_DEG[dir]) * Math.PI) / 180);
          ctx.scale(noteRadius * tr.scaleX, noteRadius * tr.scaleY);

          drawUnitArrow(ctx, 1.0);
          ctx.fillStyle = mainColor;
          ctx.globalAlpha = tr.alpha;
          ctx.fill();

          drawUnitArrow(ctx, 0.68);
          ctx.fillStyle = "#FFFFFF";
          ctx.globalAlpha = tr.alpha * 0.32;
          ctx.fill();

          drawUnitArrow(ctx, 1.0);
          ctx.strokeStyle = edgeColor;
          ctx.globalAlpha = tr.alpha;
          ctx.lineWidth = 0.14;
          ctx.lineJoin = "round";
          ctx.stroke();
          ctx.restore();
        }
      }
    }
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

  FC.renderStageFrame = renderStageFrame;
  FC.renderNoteskinPreview = renderNoteskinPreview;
})(window.FunkinChart = window.FunkinChart || {});
