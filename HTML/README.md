# FUNKINCHART 2021 (HTML / GitHub Pages Studio)

Standalone HTML5, CSS3, and JavaScript web studio for Friday Night Funkin' chart editing, modchart authoring, custom Sparrow XML + PNG noteskins, and transparent overlay video exporting.

## Features

- **2021 FNF ChartingState UI**: 8-lane checkerboard grid (`0..3` Opponent, `4..7` Player), note type selector (`Normal`, `Alt Animation`, `Hurt Note`, `No Animation`, `GF Sing`), sustain editing, and section tools (`mustHitSection`, `altAnim`, `changeBPM`, copy/swap/clear).
- **All Major FNF Engines**: Auto-detect, import, edit, and export `.json` charts for:
  - Psych Engine
  - V-Slice (Base Game `-chart.json` + `-metadata.json` + multi-difficulty switcher)
  - P-Slice
  - Codename Engine (`strumLines`, `sLen`, `noteTypes`)
  - Kade Engine
  - Forever Engine
  - Nightmare Engine
- **Modchart Editor**: Arrow `offsetX`/`offsetY`, `waveAmpX`/`waveAmpY`, `waveSpeed`, `drunkAmp`, `angleDeg`, `scaleX`/`scaleY`, `alpha`, easing curves, step envelope behaviors, quick presets, and `.lua` modchart export.
- **Custom Noteskins**: Upload any `NOTE_assets.png` spritesheet + Sparrow v2 `.xml` with per-engine XML tag matcher presets, trimmed/rotated `SubTexture` support, hold pieces/caps, and sliced frame preview.
- **Transparent Video Export**: Export **WebM Alpha** (`video/webm` transparent canvas recording) and **RGBA PNG Frame Sequence ZIP** (zero-dependency pure-JS ZIP packager) at 720p, 1080p, or Strum Crop (24 / 30 / 60 FPS).

## Usage

Open `HTML/index.html` locally in a modern browser or enable **GitHub Pages** pointing to the `/HTML` folder.
