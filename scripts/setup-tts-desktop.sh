#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."; R="$PWD/.runtime"; umask 077
PYTHON="$(command -v python || command -v python3)"
bash scripts/setup-tts-model.sh
model="$R/models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
"$PYTHON" -m venv "$R/tts-venv"
"$R/tts-venv/bin/python" -m pip install 'sherpa-onnx==2.0.4' soundfile
"$R/tts-venv/bin/python" -c 'import sherpa_onnx; assert hasattr(sherpa_onnx,"OfflineTtsSupertonicModelConfig")'
printf 'export LEXICO_TTS_PYTHON=%q\nexport LEXICO_TTS_MODEL=%q\nexport LEXICO_TTS_PROOT=0\n' "$R/tts-venv/bin/python" "$model" > "$R/tts.env.part"
mv "$R/tts.env.part" "$R/tts.env"
