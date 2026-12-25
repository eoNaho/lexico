#!/usr/bin/env bash
# Run the official Linux ARM64 Python wheel in a dedicated Debian PRoot container.
set -euo pipefail
cd "$(dirname "$0")/.."; R="$PWD/.runtime"; umask 077
command -v pkg >/dev/null || { echo "Este perfil requer Termux."; exit 1; }
pkg install -y proot-distro curl python
if ! proot-distro login lexico-voice -- /bin/true >/dev/null 2>&1; then
  # Current proot-distro supports OCI images; older versions use distro aliases.
  if proot-distro install --help 2>&1 | grep -q -- '--name'; then
    proot-distro install --name lexico-voice debian:trixie
  else
    proot-distro install --override-alias lexico-voice debian
  fi
fi
proot-distro login lexico-voice -- /bin/sh -c 'set -e; apt-get update; DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends python3 python3-venv libsndfile1 ca-certificates; python3 -m venv /opt/lexico-tts; /opt/lexico-tts/bin/python -m pip install --only-binary=:all: sherpa-onnx==2.0.4 soundfile; /opt/lexico-tts/bin/python -c "import sherpa_onnx; assert hasattr(sherpa_onnx, \"OfflineTtsSupertonicModelConfig\")"'
bash scripts/setup-tts-model.sh
model="$R/models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
printf 'export LEXICO_TTS_PYTHON=%q\nexport LEXICO_TTS_MODEL=%q\nexport LEXICO_TTS_PROOT=1\n' "$PWD/scripts/tts-proot-worker.sh" "$model" > "$R/tts.env.part"
mv "$R/tts.env.part" "$R/tts.env"
echo "Voz neural multilíngue configurada em lexico-voice."
