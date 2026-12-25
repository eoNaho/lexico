#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."; R="$PWD/.runtime"; umask 077
PYTHON="$(command -v python || command -v python3)"
name=sherpa-onnx-supertonic-3-tts-int8-2026-05-11
archive="$R/downloads/$name.tar.bz2"
mkdir -p "$R/downloads" "$R/models"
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
model="$R/models/$name"
test -n "$model"
for f in duration_predictor.int8.onnx text_encoder.int8.onnx vector_estimator.int8.onnx vocoder.int8.onnx unicode_indexer.bin voice.bin; do test -s "$model/$f"; done
"$PYTHON" -m venv "$R/tts-venv"
"$R/tts-venv/bin/python" -m pip install sherpa-onnx soundfile
"$R/tts-venv/bin/python" -c 'import sherpa_onnx; assert hasattr(sherpa_onnx,"OfflineTtsSupertonicModelConfig")'
printf 'export LEXICO_TTS_PYTHON=%q\nexport LEXICO_TTS_MODEL=%q\n' "$R/tts-venv/bin/python" "$model" >> "$R/voice.env"
