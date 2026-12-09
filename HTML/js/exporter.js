(function (FC) {
  "use strict";

  // Pure-JS CRC32 table for zero-dependency Store-mode ZIP packaging
  var CRC_TABLE = (function () {
    var table = new Uint32Array(256);
    for (var n = 0; n < 256; n++) {
      var c = n;
      for (var k = 0; k < 8; k++) {
        c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
      }
      table[n] = c >>> 0;
    }
    return table;
  })();

  function crc32(bytes) {
    var c = 0xffffffff;
    for (var i = 0; i < bytes.length; i++) {
      c = CRC_TABLE[(c ^ bytes[i]) & 0xff] ^ (c >>> 8);
    }
    return (c ^ 0xffffffff) >>> 0;
  }

  function buildZipBlob(entries) {
    var encoder = new TextEncoder();
    var localParts = [];
    var centralParts = [];
    var offset = 0;

    entries.forEach(function (entry) {
      var nameBytes = encoder.encode(entry.name);
      var data = entry.data;
      var crc = crc32(data);

      var lh = new Uint8Array(30 + nameBytes.length);
      var dv = new DataView(lh.buffer);
      dv.setUint32(0, 0x04034b50, true);
      dv.setUint16(4, 20, true);
      dv.setUint16(6, 0, true);
      dv.setUint16(8, 0, true);
      dv.setUint16(10, 0, true);
      dv.setUint16(12, 0x5421, true);
      dv.setUint32(14, crc, true);
      dv.setUint32(18, data.length, true);
      dv.setUint32(22, data.length, true);
      dv.setUint16(26, nameBytes.length, true);
      dv.setUint16(28, 0, true);
      lh.set(nameBytes, 30);

      localParts.push(lh, data);

      var ch = new Uint8Array(46 + nameBytes.length);
      var cdv = new DataView(ch.buffer);
      cdv.setUint32(0, 0x02014b50, true);
      cdv.setUint16(4, 20, true);
      cdv.setUint16(6, 20, true);
      cdv.setUint16(8, 0, true);
      cdv.setUint16(10, 0, true);
      cdv.setUint16(12, 0, true);
      cdv.setUint16(14, 0x5421, true);
      cdv.setUint32(16, crc, true);
      cdv.setUint32(20, data.length, true);
      cdv.setUint32(24, data.length, true);
      cdv.setUint16(28, nameBytes.length, true);
      cdv.setUint16(30, 0, true);
      cdv.setUint16(32, 0, true);
      cdv.setUint16(34, 0, true);
      cdv.setUint16(36, 0, true);
      cdv.setUint32(38, 0, true);
      cdv.setUint32(42, offset, true);
      ch.set(nameBytes, 46);

      centralParts.push(ch);
      offset += lh.length + data.length;
    });

    var centralSize = centralParts.reduce(function (sum, arr) { return sum + arr.length; }, 0);
    var eocd = new Uint8Array(22);
    var edv = new DataView(eocd.buffer);
    edv.setUint32(0, 0x06054b50, true);
    edv.setUint16(4, 0, true);
    edv.setUint16(6, 0, true);
    edv.setUint16(8, entries.length, true);
    edv.setUint16(10, entries.length, true);
    edv.setUint32(12, centralSize, true);
    edv.setUint32(16, offset, true);
    edv.setUint16(20, 0, true);

    return new Blob(localParts.concat(centralParts, [eocd]), { type: "application/zip" });
  }

  function canvasToPngBytes(canvas) {
    return new Promise(function (resolve, reject) {
      canvas.toBlob(function (blob) {
        if (!blob) {
          reject(new Error("Canvas PNG conversion failed"));
          return;
        }
        blob.arrayBuffer().then(function (buf) { resolve(new Uint8Array(buf)); }, reject);
      }, "image/png");
    });
  }

  function waitMs(ms) {
    return new Promise(function (r) { setTimeout(r, ms); });
  }

  function triggerDownload(content, filename, mimeType) {
    var blob = content instanceof Blob ? content : new Blob([content], { type: mimeType || "application/octet-stream" });
    var url = URL.createObjectURL(blob);
    var a = document.createElement("a");
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    setTimeout(function () {
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    }, 1000);
  }

  async function exportPngSequenceZip(opts) {
    var canvas = document.createElement("canvas");
    canvas.width = opts.width;
    canvas.height = opts.height;

    var frameStepMs = 1000 / opts.fps;
    var totalFrames = Math.max(1, Math.ceil((opts.endMs - opts.startMs) / frameStepMs));
    var entries = [];

    for (var i = 0; i < totalFrames; i++) {
      if (opts.signal && opts.signal.cancelled) throw new Error("Export cancelled");
      var t = opts.startMs + i * frameStepMs;
      FC.renderStageFrame(canvas, {
        chart: opts.chart,
        modchartEvents: opts.modchartEvents,
        timeMs: t,
        downscroll: opts.downscroll,
        middlescroll: opts.middlescroll,
        showHealthBar: opts.showHealthBar,
        showSplashes: opts.showSplashes,
        showOpponent: opts.showOpponent,
        showPlayer: opts.showPlayer,
        noteskin: opts.noteskin,
        customSplash: opts.customSplash,
        customHud: opts.customHud
      });
      var pngBytes = await canvasToPngBytes(canvas);
      var num = String(i).padStart(5, "0");
      entries.push({ name: "frame_" + num + ".png", data: pngBytes });
      if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Packing PNG frame " + (i + 1) + "/" + totalFrames);
    }

    var zipBlob = buildZipBlob(entries);
    triggerDownload(zipBlob, opts.filename, "application/zip");
  }

  async function exportWebmAlpha(opts) {
    if (typeof MediaRecorder === "undefined") {
      throw new Error("WebM MediaRecorder is not supported in this browser. Use PNG Sequence ZIP.");
    }
    var candidates = [
      "video/webm;codecs=vp9",
      "video/webm;codecs=vp8",
      "video/webm"
    ];
    var chosenMime = candidates.find(function (m) { return MediaRecorder.isTypeSupported(m); });
    if (!chosenMime) {
      throw new Error("No supported WebM encoder found. Use PNG Sequence ZIP.");
    }

    var canvas = document.createElement("canvas");
    canvas.width = opts.width;
    canvas.height = opts.height;

    var stream = canvas.captureStream(opts.fps);
    var chunks = [];
    var recorder = new MediaRecorder(stream, {
      mimeType: chosenMime,
      videoBitsPerSecond: opts.width >= 1920 ? 12000000 : 8000000
    });

    var stoppedPromise = new Promise(function (resolve, reject) {
      recorder.ondataavailable = function (e) {
        if (e.data && e.data.size > 0) chunks.push(e.data);
      };
      recorder.onerror = function (err) {
        reject(err.error || new Error("WebM recording failed"));
      };
      recorder.onstop = function () {
        resolve(new Blob(chunks, { type: "video/webm" }));
      };
    });

    var frameStepMs = 1000 / opts.fps;
    var totalFrames = Math.max(1, Math.ceil((opts.endMs - opts.startMs) / frameStepMs));

    recorder.start(200);
    for (var i = 0; i < totalFrames; i++) {
      if (opts.signal && opts.signal.cancelled) {
        recorder.stop();
        throw new Error("Export cancelled");
      }
      var t = opts.startMs + i * frameStepMs;
      FC.renderStageFrame(canvas, {
        chart: opts.chart,
        modchartEvents: opts.modchartEvents,
        timeMs: t,
        downscroll: opts.downscroll,
        middlescroll: opts.middlescroll,
        showHealthBar: opts.showHealthBar,
        showSplashes: opts.showSplashes,
        showOpponent: opts.showOpponent,
        showPlayer: opts.showPlayer,
        noteskin: opts.noteskin,
        customSplash: opts.customSplash,
        customHud: opts.customHud
      });
      if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Encoding WebM alpha frame " + (i + 1) + "/" + totalFrames);
      await waitMs(frameStepMs);
    }

    recorder.stop();
    var webmBlob = await stoppedPromise;
    triggerDownload(webmBlob, opts.filename, "video/webm");
  }

  FC.buildZipBlob = buildZipBlob;
  FC.triggerDownload = triggerDownload;
  FC.exportPngSequenceZip = exportPngSequenceZip;
  FC.exportWebmAlpha = exportWebmAlpha;
})(window.FunkinChart = window.FunkinChart || {});
