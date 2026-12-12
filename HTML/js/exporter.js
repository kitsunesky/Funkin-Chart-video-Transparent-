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

  // --- Pure-JS ISO BMFF / QuickTime Box Helpers for .mov & .mp4 ---
  function asciiBytes(str) {
    var out = new Uint8Array(str.length);
    for (var i = 0; i < str.length; i++) out[i] = str.charCodeAt(i) & 0xff;
    return out;
  }

  function concatUint8(chunks) {
    var total = 0;
    for (var i = 0; i < chunks.length; i++) total += chunks[i].length;
    var out = new Uint8Array(total);
    var pos = 0;
    for (var j = 0; j < chunks.length; j++) {
      out.set(chunks[j], pos);
      pos += chunks[j].length;
    }
    return out;
  }

  function u32be(v) {
    var b = new Uint8Array(4);
    new DataView(b.buffer).setUint32(0, v >>> 0, false);
    return b;
  }

  function u16be(v) {
    var b = new Uint8Array(2);
    new DataView(b.buffer).setUint16(0, v & 0xffff, false);
    return b;
  }

  function atomBox(type, payloadChunks) {
    var body = Array.isArray(payloadChunks) ? concatUint8(payloadChunks) : payloadChunks;
    return concatUint8([u32be(8 + body.length), asciiBytes(type), body]);
  }

  function unityMatrixBytes() {
    return concatUint8([
      u32be(0x00010000), u32be(0), u32be(0),
      u32be(0), u32be(0x00010000), u32be(0),
      u32be(0), u32be(0), u32be(0x40000000)
    ]);
  }

  function buildMvhdBox(timescale, duration) {
    return atomBox("mvhd", [
      u32be(0), u32be(0), u32be(0),
      u32be(timescale), u32be(duration),
      u32be(0x00010000), u16be(0x0100), new Uint8Array(10),
      unityMatrixBytes(),
      new Uint8Array(24),
      u32be(2)
    ]);
  }

  function buildTkhdBox(width, height, duration) {
    return atomBox("tkhd", [
      u32be(0x0000000f), u32be(0), u32be(0),
      u32be(1), u32be(0), u32be(duration),
      new Uint8Array(8),
      u16be(0), u16be(0), u16be(0), u16be(0),
      unityMatrixBytes(),
      u32be(width << 16), u32be(height << 16)
    ]);
  }

  function buildMdhdBox(timescale, duration) {
    return atomBox("mdhd", [
      u32be(0), u32be(0), u32be(0),
      u32be(timescale), u32be(duration),
      u16be(0x55c4), u16be(0)
    ]);
  }

  function buildHdlrBox(componentType, nameStr, isQuickTime) {
    var nameBytes = asciiBytes(nameStr);
    var tail = isQuickTime
      ? concatUint8([new Uint8Array([nameBytes.length]), nameBytes])
      : concatUint8([nameBytes, new Uint8Array([0])]);
    return atomBox("hdlr", [
      u32be(0),
      asciiBytes(componentType),
      asciiBytes("vide"),
      u32be(0), u32be(0), u32be(0),
      tail
    ]);
  }

  function buildDinfBox() {
    var urlBox = atomBox("url ", new Uint8Array([0, 0, 0, 1]));
    var drefBox = atomBox("dref", [u32be(0), u32be(1), urlBox]);
    return atomBox("dinf", [drefBox]);
  }

  function buildVmhdBox() {
    return atomBox("vmhd", [u32be(1), u16be(0), u16be(0), u16be(0), u16be(0)]);
  }

  function buildSampleTimingAndOffsetBoxes(frameSizes, chunkOffsets) {
    var stts = atomBox("stts", [u32be(0), u32be(1), u32be(frameSizes.length), u32be(1)]);
    var stsc = atomBox("stsc", [u32be(0), u32be(1), u32be(1), u32be(1), u32be(1)]);
    var stszParts = [u32be(0), u32be(0), u32be(frameSizes.length)];
    var stcoParts = [u32be(0), u32be(chunkOffsets.length)];
    for (var i = 0; i < frameSizes.length; i++) {
      stszParts.push(u32be(frameSizes[i]));
      stcoParts.push(u32be(chunkOffsets[i]));
    }
    return {
      stts: stts,
      stsc: stsc,
      stsz: atomBox("stsz", stszParts),
      stco: atomBox("stco", stcoParts)
    };
  }

  /**
   * Builds a spec-compliant QuickTime .mov containing 32-bit RGBA PNG frames
   * ('png ', depth=32) preserving full alpha transparency.
   */
  function buildPngMovParts(pngFrames, width, height, fps) {
    var ftyp = atomBox("ftyp", [asciiBytes("qt  "), u32be(0x00000200), asciiBytes("qt  ")]);
    var mdatHeaderSize = 8;
    var payloadSize = 0;
    var frameSizes = [];
    var chunkOffsets = [];
    var cursor = ftyp.length + mdatHeaderSize;

    for (var i = 0; i < pngFrames.length; i++) {
      var len = pngFrames[i].length;
      chunkOffsets.push(cursor);
      frameSizes.push(len);
      cursor += len;
      payloadSize += len;
    }

    var compName = new Uint8Array(32);
    compName[0] = 3;
    compName[1] = 80; // 'P'
    compName[2] = 78; // 'N'
    compName[3] = 71; // 'G'

    var pngEntry = atomBox("png ", [
      new Uint8Array(6), u16be(1),
      u16be(0), u16be(0), asciiBytes("appl"),
      u32be(0), u32be(0x00000200),
      u16be(width), u16be(height),
      u32be(0x00480000), u32be(0x00480000),
      u32be(0), u16be(1),
      compName,
      u16be(32), // 32-bit RGBA alpha depth
      u16be(0xffff)
    ]);
    var stsd = atomBox("stsd", [u32be(0), u32be(1), pngEntry]);
    var tbl = buildSampleTimingAndOffsetBoxes(frameSizes, chunkOffsets);
    var stbl = atomBox("stbl", [stsd, tbl.stts, tbl.stsc, tbl.stsz, tbl.stco]);
    var minf = atomBox("minf", [buildVmhdBox(), buildDinfBox(), stbl]);
    var mdia = atomBox("mdia", [buildMdhdBox(fps, pngFrames.length), buildHdlrBox("mhlr", "VideoHandler", true), minf]);
    var trak = atomBox("trak", [buildTkhdBox(width, height, pngFrames.length), mdia]);
    var moov = atomBox("moov", [buildMvhdBox(fps, pngFrames.length), trak]);

    var mdatHeader = concatUint8([u32be(mdatHeaderSize + payloadSize), asciiBytes("mdat")]);
    return [ftyp, mdatHeader].concat(pngFrames, [moov]);
  }

  function buildPngMovBytes(pngFrames, width, height, fps) {
    return concatUint8(buildPngMovParts(pngFrames, width, height, fps));
  }

  /**
   * Builds an ISO BMFF .mp4 with JPEG-in-MP4 ('mp4v' + esds objectTypeIndication=0x6C)
   * as a universal cross-browser fallback when MediaRecorder lacks video/mp4 support.
   */
  function buildMjpegMp4Parts(jpegFrames, width, height, fps) {
    var ftyp = atomBox("ftyp", [
      asciiBytes("isom"), u32be(0x00000200),
      asciiBytes("isom"), asciiBytes("iso2"), asciiBytes("mp41")
    ]);
    var mdatHeaderSize = 8;
    var payloadSize = 0;
    var frameSizes = [];
    var chunkOffsets = [];
    var cursor = ftyp.length + mdatHeaderSize;

    for (var i = 0; i < jpegFrames.length; i++) {
      var len = jpegFrames[i].length;
      chunkOffsets.push(cursor);
      frameSizes.push(len);
      cursor += len;
      payloadSize += len;
    }

    var esds = atomBox("esds", [
      u32be(0),
      new Uint8Array([
        0x03, 0x15, 0x00, 0x01, 0x00,
        0x04, 0x0d, 0x6c, 0x11, 0x00, 0x00, 0x00,
        0x00, 0x7a, 0x12, 0x00,
        0x00, 0x3d, 0x09, 0x00,
        0x06, 0x01, 0x02
      ])
    ]);

    var mp4vEntry = atomBox("mp4v", [
      new Uint8Array(6), u16be(1),
      new Uint8Array(16),
      u16be(width), u16be(height),
      u32be(0x00480000), u32be(0x00480000),
      u32be(0), u16be(1),
      new Uint8Array(32),
      u16be(24),
      u16be(0xffff),
      esds
    ]);
    var stsd = atomBox("stsd", [u32be(0), u32be(1), mp4vEntry]);
    var tbl = buildSampleTimingAndOffsetBoxes(frameSizes, chunkOffsets);
    var stbl = atomBox("stbl", [stsd, tbl.stts, tbl.stsc, tbl.stsz, tbl.stco]);
    var minf = atomBox("minf", [buildVmhdBox(), buildDinfBox(), stbl]);
    var mdia = atomBox("mdia", [buildMdhdBox(fps, jpegFrames.length), buildHdlrBox("\u0000\u0000\u0000\u0000", "VideoHandler", false), minf]);
    var trak = atomBox("trak", [buildTkhdBox(width, height, jpegFrames.length), mdia]);
    var moov = atomBox("moov", [buildMvhdBox(fps, jpegFrames.length), trak]);

    var mdatHeader = concatUint8([u32be(mdatHeaderSize + payloadSize), asciiBytes("mdat")]);
    return [ftyp, mdatHeader].concat(jpegFrames, [moov]);
  }

  function buildMjpegMp4Bytes(jpegFrames, width, height, fps) {
    return concatUint8(buildMjpegMp4Parts(jpegFrames, width, height, fps));
  }

  function canvasToBlobBytes(canvas, mime, quality) {
    return new Promise(function (resolve, reject) {
      canvas.toBlob(function (blob) {
        if (!blob) {
          reject(new Error("Canvas " + mime + " conversion failed"));
          return;
        }
        blob.arrayBuffer().then(function (buf) { resolve(new Uint8Array(buf)); }, reject);
      }, mime, quality);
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

  function renderOptsForTime(opts, timeMs) {
    return {
      chart: opts.chart,
      modchartEvents: opts.modchartEvents,
      timeMs: timeMs,
      downscroll: opts.downscroll,
      middlescroll: opts.middlescroll,
      showHealthBar: opts.showHealthBar,
      showSplashes: opts.showSplashes,
      showOpponent: opts.showOpponent,
      showPlayer: opts.showPlayer,
      noteskin: opts.noteskin,
      customSplash: opts.customSplash,
      customHud: opts.customHud,
      windowConfig: opts.windowConfig || null
    };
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
      FC.renderStageFrame(canvas, renderOptsForTime(opts, t));
      var pngBytes = await canvasToBlobBytes(canvas, "image/png");
      var num = String(i).padStart(5, "0");
      entries.push({ name: "frame_" + num + ".png", data: pngBytes });
      if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Packing PNG frame " + (i + 1) + "/" + totalFrames);
    }

    var zipBlob = buildZipBlob(entries);
    triggerDownload(zipBlob, opts.filename, "application/zip");
  }

  async function exportMovAlpha(opts) {
    var canvas = document.createElement("canvas");
    canvas.width = opts.width;
    canvas.height = opts.height;

    var frameStepMs = 1000 / opts.fps;
    var totalFrames = Math.max(1, Math.ceil((opts.endMs - opts.startMs) / frameStepMs));
    var pngFrames = [];

    for (var i = 0; i < totalFrames; i++) {
      if (opts.signal && opts.signal.cancelled) throw new Error("Export cancelled");
      var t = opts.startMs + i * frameStepMs;
      FC.renderStageFrame(canvas, renderOptsForTime(opts, t));
      var pngBytes = await canvasToBlobBytes(canvas, "image/png");
      pngFrames.push(pngBytes);
      if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Encoding MOV Alpha frame " + (i + 1) + "/" + totalFrames);
    }

    var parts = buildPngMovParts(pngFrames, opts.width, opts.height, opts.fps);
    var movBlob = new Blob(parts, { type: "video/quicktime" });
    triggerDownload(movBlob, opts.filename, "video/quicktime");
  }

  async function exportMp4Video(opts) {
    var stageCanvas = document.createElement("canvas");
    stageCanvas.width = opts.width;
    stageCanvas.height = opts.height;

    var outCanvas = document.createElement("canvas");
    outCanvas.width = opts.width;
    outCanvas.height = opts.height;
    var outCtx = outCanvas.getContext("2d", { alpha: false });

    var frameStepMs = 1000 / opts.fps;
    var totalFrames = Math.max(1, Math.ceil((opts.endMs - opts.startMs) / frameStepMs));

    var mp4Candidates = [
      "video/mp4;codecs=avc1.42E01E",
      "video/mp4;codecs=avc1.42001E",
      "video/mp4;codecs=h264",
      "video/mp4"
    ];
    var chosenMime = (typeof MediaRecorder !== "undefined")
      ? mp4Candidates.find(function (m) { return MediaRecorder.isTypeSupported(m); })
      : null;

    if (chosenMime) {
      var stream = outCanvas.captureStream(opts.fps);
      var chunks = [];
      var recorder = new MediaRecorder(stream, {
        mimeType: chosenMime,
        videoBitsPerSecond: opts.width >= 1920 ? 10000000 : 6000000
      });

      var stoppedPromise = new Promise(function (resolve, reject) {
        recorder.ondataavailable = function (e) {
          if (e.data && e.data.size > 0) chunks.push(e.data);
        };
        recorder.onerror = function (err) {
          reject(err.error || new Error("MP4 recording failed"));
        };
        recorder.onstop = function () {
          resolve(new Blob(chunks, { type: "video/mp4" }));
        };
      });

      recorder.start(200);
      var mp4Bg = opts.mp4BgColor || "#000000";
      for (var i = 0; i < totalFrames; i++) {
        if (opts.signal && opts.signal.cancelled) {
          recorder.stop();
          throw new Error("Export cancelled");
        }
        var t = opts.startMs + i * frameStepMs;
        FC.renderStageFrame(stageCanvas, renderOptsForTime(opts, t));
        outCtx.fillStyle = mp4Bg;
        outCtx.fillRect(0, 0, opts.width, opts.height);
        outCtx.drawImage(stageCanvas, 0, 0);
        if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Encoding MP4 (H.264) frame " + (i + 1) + "/" + totalFrames);
        await waitMs(frameStepMs);
      }
      recorder.stop();
      var mp4Blob = await stoppedPromise;
      triggerDownload(mp4Blob, opts.filename, "video/mp4");
      return;
    }

    // Pure-JS MP4 container fallback when browser MediaRecorder lacks video/mp4
    var jpegFrames = [];
    var mp4FallbackBg = opts.mp4BgColor || "#000000";
    for (var j = 0; j < totalFrames; j++) {
      if (opts.signal && opts.signal.cancelled) throw new Error("Export cancelled");
      var tj = opts.startMs + j * frameStepMs;
      FC.renderStageFrame(stageCanvas, renderOptsForTime(opts, tj));
      outCtx.fillStyle = mp4FallbackBg;
      outCtx.fillRect(0, 0, opts.width, opts.height);
      outCtx.drawImage(stageCanvas, 0, 0);
      var jpegBytes = await canvasToBlobBytes(outCanvas, "image/jpeg", 0.92);
      jpegFrames.push(jpegBytes);
      if (opts.onProgress) opts.onProgress(j + 1, totalFrames, "Muxing MP4 frame " + (j + 1) + "/" + totalFrames);
    }

    var mp4Parts = buildMjpegMp4Parts(jpegFrames, opts.width, opts.height, opts.fps);
    var fallbackBlob = new Blob(mp4Parts, { type: "video/mp4" });
    triggerDownload(fallbackBlob, opts.filename, "video/mp4");
  }

  async function exportWebmAlpha(opts) {
    if (typeof MediaRecorder === "undefined") {
      throw new Error("WebM MediaRecorder is not supported in this browser. Use MOV Alpha or PNG Sequence ZIP.");
    }
    var candidates = [
      "video/webm;codecs=vp9",
      "video/webm;codecs=vp8",
      "video/webm"
    ];
    var chosenMime = candidates.find(function (m) { return MediaRecorder.isTypeSupported(m); });
    if (!chosenMime) {
      throw new Error("No supported WebM encoder found. Use MOV Alpha or PNG Sequence ZIP.");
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
      FC.renderStageFrame(canvas, renderOptsForTime(opts, t));
      if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Encoding WebM alpha frame " + (i + 1) + "/" + totalFrames);
      await waitMs(frameStepMs);
    }

    recorder.stop();
    var webmBlob = await stoppedPromise;
    triggerDownload(webmBlob, opts.filename, "video/webm");
  }

  // --- Pure-JS Animated GIF89a with Alpha Transparency ---
  function buildGifPalette() {
    var gct = new Uint8Array(256 * 3);
    var idx = 0;
    for (var r = 0; r < 6; r++) {
      for (var g = 0; g < 7; g++) {
        for (var b = 0; b < 6; b++) {
          gct[idx * 3] = Math.round((r * 255) / 5);
          gct[idx * 3 + 1] = Math.round((g * 255) / 6);
          gct[idx * 3 + 2] = Math.round((b * 255) / 5);
          idx++;
        }
      }
    }
    return gct; // indices 252..255 stay 0; 255 is transparent index
  }

  function quantizeRgbaToGifIndices(rgba) {
    var count = rgba.length >>> 2;
    var out = new Uint8Array(count);
    for (var i = 0; i < count; i++) {
      var off = i * 4;
      if (rgba[off + 3] < 96) {
        out[i] = 255;
      } else {
        var ri = Math.round((rgba[off] * 5) / 255);
        var gi = Math.round((rgba[off + 1] * 6) / 255);
        var bi = Math.round((rgba[off + 2] * 5) / 255);
        out[i] = ri * 42 + gi * 6 + bi;
      }
    }
    return out;
  }

  function lzwCompressGifIndices(indices, minCodeSize) {
    var clearCode = 1 << minCodeSize;
    var eoiCode = clearCode + 1;
    var outBytes = [];
    var bitBuf = 0;
    var bitCount = 0;

    function writeBits(code, width) {
      bitBuf |= code << bitCount;
      bitCount += width;
      while (bitCount >= 8) {
        outBytes.push(bitBuf & 0xff);
        bitBuf >>>= 8;
        bitCount -= 8;
      }
    }

    var table = new Int32Array(4096 * 256);
    function resetDict() {
      table.fill(-1);
    }

    var codeWidth = minCodeSize + 1;
    var nextCode = eoiCode + 1;
    resetDict();
    writeBits(clearCode, codeWidth);

    if (indices.length > 0) {
      var prefix = indices[0];
      for (var i = 1; i < indices.length; i++) {
        var ch = indices[i];
        var key = prefix * 256 + ch;
        var found = table[key];
        if (found >= 0) {
          prefix = found;
        } else {
          writeBits(prefix, codeWidth);
          if (nextCode < 4096) {
            table[key] = nextCode++;
            if (nextCode > (1 << codeWidth) && codeWidth < 12) {
              codeWidth++;
            }
          } else {
            writeBits(clearCode, codeWidth);
            resetDict();
            codeWidth = minCodeSize + 1;
            nextCode = eoiCode + 1;
          }
          prefix = ch;
        }
      }
      writeBits(prefix, codeWidth);
    }
    writeBits(eoiCode, codeWidth);
    if (bitCount > 0) outBytes.push(bitBuf & 0xff);

    // Pack into GIF sub-blocks (max 255 bytes each) + terminator 0x00
    var blocks = [new Uint8Array([minCodeSize])];
    for (var pos = 0; pos < outBytes.length; pos += 255) {
      var len = Math.min(255, outBytes.length - pos);
      var sub = new Uint8Array(len + 1);
      sub[0] = len;
      for (var k = 0; k < len; k++) sub[k + 1] = outBytes[pos + k];
      blocks.push(sub);
    }
    blocks.push(new Uint8Array([0x00]));
    return concatUint8(blocks);
  }

  function u16le(v) {
    var b = new Uint8Array(2);
    new DataView(b.buffer).setUint16(0, v & 0xffff, true);
    return b;
  }

  function u24le(v) {
    return new Uint8Array([v & 0xff, (v >>> 8) & 0xff, (v >>> 16) & 0xff]);
  }

  function u32le(v) {
    var b = new Uint8Array(4);
    new DataView(b.buffer).setUint32(0, v >>> 0, true);
    return b;
  }

  function buildAnimatedGifBytes(rgbaFrames, width, height, fps) {
    var gct = buildGifPalette();
    var delayCs = Math.max(2, Math.round(100 / Math.max(1, fps)));
    var parts = [
      asciiBytes("GIF89a"),
      u16le(width),
      u16le(height),
      new Uint8Array([0xf7, 255, 0]), // GCT present=1, 8-bit color res, 256 colors (2^8)
      gct,
      // NETSCAPE2.0 infinite loop extension
      new Uint8Array([0x21, 0xff, 0x0b]),
      asciiBytes("NETSCAPE2.0"),
      new Uint8Array([0x03, 0x01, 0x00, 0x00, 0x00])
    ];

    for (var i = 0; i < rgbaFrames.length; i++) {
      // GCE: disposal=2 (restore bg = 0x08), transparent flag=1 (0x01) -> 0x09
      var gce = concatUint8([
        new Uint8Array([0x21, 0xf9, 0x04, 0x09]),
        u16le(delayCs),
        new Uint8Array([255, 0x00])
      ]);
      var imgDesc = concatUint8([
        new Uint8Array([0x2c]),
        u16le(0), u16le(0), u16le(width), u16le(height),
        new Uint8Array([0x00])
      ]);
      var indices = quantizeRgbaToGifIndices(rgbaFrames[i]);
      var lzwData = lzwCompressGifIndices(indices, 8);
      parts.push(gce, imgDesc, lzwData);
    }

    parts.push(new Uint8Array([0x3b]));
    return concatUint8(parts);
  }

  async function exportGifAlpha(opts) {
    var canvas = document.createElement("canvas");
    canvas.width = opts.width;
    canvas.height = opts.height;
    var ctx = canvas.getContext("2d", { alpha: true });

    var frameStepMs = 1000 / opts.fps;
    var totalFrames = Math.max(1, Math.ceil((opts.endMs - opts.startMs) / frameStepMs));
    var rgbaFrames = [];

    for (var i = 0; i < totalFrames; i++) {
      if (opts.signal && opts.signal.cancelled) throw new Error("Export cancelled");
      var t = opts.startMs + i * frameStepMs;
      FC.renderStageFrame(canvas, renderOptsForTime(opts, t));
      var imgData = ctx.getImageData(0, 0, opts.width, opts.height);
      rgbaFrames.push(new Uint8ClampedArray(imgData.data));
      if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Encoding GIF Alpha frame " + (i + 1) + "/" + totalFrames);
    }

    var gifBytes = buildAnimatedGifBytes(rgbaFrames, opts.width, opts.height, opts.fps);
    var gifBlob = new Blob([gifBytes], { type: "image/gif" });
    triggerDownload(gifBlob, opts.filename, "image/gif");
  }

  // --- Pure-JS Animated WebP with Alpha Transparency ---
  function extractWebpPayloadChunks(webpBytes) {
    if (webpBytes.length < 12) return null;
    if (String.fromCharCode(webpBytes[0], webpBytes[1], webpBytes[2], webpBytes[3]) !== "RIFF" ||
        String.fromCharCode(webpBytes[8], webpBytes[9], webpBytes[10], webpBytes[11]) !== "WEBP") {
      return null;
    }
    var out = [];
    var dv = new DataView(webpBytes.buffer, webpBytes.byteOffset, webpBytes.byteLength);
    var pos = 12;
    while (pos + 8 <= webpBytes.length) {
      var id = String.fromCharCode(webpBytes[pos], webpBytes[pos + 1], webpBytes[pos + 2], webpBytes[pos + 3]);
      var sz = dv.getUint32(pos + 4, true);
      var totalChunk = 8 + sz + (sz & 1);
      if (pos + 8 + sz > webpBytes.length) break;
      if (id === "ALPH" || id === "VP8 " || id === "VP8L") {
        var sliceEnd = Math.min(webpBytes.length, pos + totalChunk);
        var chunk = webpBytes.slice(pos, sliceEnd);
        if ((sz & 1) === 1 && chunk.length === 8 + sz) {
          chunk = concatUint8([chunk, new Uint8Array([0])]);
        }
        out.push(chunk);
      }
      pos += totalChunk;
    }
    return out.length ? concatUint8(out) : null;
  }

  function muxAnimatedWebpBytes(singleFrameWebpList, width, height, fps) {
    var durMs = Math.max(10, Math.round(1000 / Math.max(1, fps)));
    var chunks = [];

    // VP8X chunk: alpha (0x10) | animation (0x02) = 0x12
    var vp8xPayload = concatUint8([
      new Uint8Array([0x12, 0x00, 0x00, 0x00]),
      u24le(width - 1),
      u24le(height - 1)
    ]);
    chunks.push(asciiBytes("VP8X"), u32le(vp8xPayload.length), vp8xPayload);

    // ANIM chunk: bg color = 0 (transparent), loopCount = 0 (infinite)
    var animPayload = concatUint8([u32le(0), u16le(0)]);
    chunks.push(asciiBytes("ANIM"), u32le(animPayload.length), animPayload);

    for (var i = 0; i < singleFrameWebpList.length; i++) {
      var frameBitstream = extractWebpPayloadChunks(singleFrameWebpList[i]);
      if (!frameBitstream) continue;
      var anmfHeader = concatUint8([
        u24le(0), u24le(0),
        u24le(width - 1),
        u24le(height - 1),
        u24le(durMs),
        new Uint8Array([0x03]) // do-not-blend (bit1=1) + dispose-to-bg (bit0=1)
      ]);
      var anmfBody = concatUint8([anmfHeader, frameBitstream]);
      chunks.push(asciiBytes("ANMF"), u32le(anmfBody.length), anmfBody);
      if ((anmfBody.length & 1) === 1) chunks.push(new Uint8Array([0]));
    }

    var bodyBytes = concatUint8(chunks);
    return concatUint8([
      asciiBytes("RIFF"),
      u32le(4 + bodyBytes.length),
      asciiBytes("WEBP"),
      bodyBytes
    ]);
  }

  async function exportWebpAlpha(opts) {
    var canvas = document.createElement("canvas");
    canvas.width = opts.width;
    canvas.height = opts.height;

    var frameStepMs = 1000 / opts.fps;
    var totalFrames = Math.max(1, Math.ceil((opts.endMs - opts.startMs) / frameStepMs));
    var webpFrames = [];

    for (var i = 0; i < totalFrames; i++) {
      if (opts.signal && opts.signal.cancelled) throw new Error("Export cancelled");
      var t = opts.startMs + i * frameStepMs;
      FC.renderStageFrame(canvas, renderOptsForTime(opts, t));
      var wBytes = await canvasToBlobBytes(canvas, "image/webp", 0.92);
      if (i === 0 && !extractWebpPayloadChunks(wBytes)) {
        throw new Error("This browser does not support WebP canvas encoding. Use GIF Alpha, MOV Alpha, or WebM Alpha.");
      }
      webpFrames.push(wBytes);
      if (opts.onProgress) opts.onProgress(i + 1, totalFrames, "Encoding WebP Alpha frame " + (i + 1) + "/" + totalFrames);
    }

    var muxed = muxAnimatedWebpBytes(webpFrames, opts.width, opts.height, opts.fps);
    var webpBlob = new Blob([muxed], { type: "image/webp" });
    triggerDownload(webpBlob, opts.filename, "image/webp");
  }

  FC.buildZipBlob = buildZipBlob;
  FC.buildPngMovBytes = buildPngMovBytes;
  FC.buildMjpegMp4Bytes = buildMjpegMp4Bytes;
  FC.buildAnimatedGifBytes = buildAnimatedGifBytes;
  FC.muxAnimatedWebpBytes = muxAnimatedWebpBytes;
  FC.triggerDownload = triggerDownload;
  FC.exportPngSequenceZip = exportPngSequenceZip;
  FC.exportMovAlpha = exportMovAlpha;
  FC.exportGifAlpha = exportGifAlpha;
  FC.exportWebpAlpha = exportWebpAlpha;
  FC.exportMp4Video = exportMp4Video;
  FC.exportWebmAlpha = exportWebmAlpha;
})(window.FunkinChart = window.FunkinChart || {});
