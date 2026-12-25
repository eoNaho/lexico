#!/usr/bin/env bash
# Download the one multilingual model shared by desktop and optional mobile Debian.
set -euo pipefail
cd "$(dirname "$0")/.."; R="$PWD/.runtime"
PYTHON="$(command -v python || command -v python3)"
name=sherpa-onnx-supertonic-3-tts-int8-2026-05-11
archive="$R/downloads/$name.tar.bz2"; model="$R/models/$name"
mkdir -p "$R/downloads" "$R/models"
valid(){ for f in duration_predictor.int8.onnx text_encoder.int8.onnx vector_estimator.int8.onnx vocoder.int8.onnx unicode_indexer.bin voice.bin tts.json; do test -s "$model/$f" || return 1; done; }
if ! valid; then
  if [[ ! -s "$archive" ]]; then curl --fail --location --proto '=https' --retry 3 -o "$archive.part" "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$name.tar.bz2"; mv "$archive.part" "$archive"; fi
  "$PYTHON" - "$archive" "$R/models" <<'PY'
import sys,tarfile
from pathlib import Path
root=Path(sys.argv[2]).resolve()
with tarfile.open(sys.argv[1]) as t:
    for m in t.getmembers():
        if not (m.isfile() or m.isdir()) or not (root/m.name).resolve().is_relative_to(root):raise ValueError("Arquivo inválido")
    t.extractall(root)
PY
  valid
fi
