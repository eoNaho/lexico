#!/usr/bin/env bash
# Optional explicit setup; does not run as part of the regular Léxico start.
set -euo pipefail
cd "$(dirname "$0")/.."
PROJECT="$PWD"
MODEL="${1:-tiny}"
case "$MODEL" in tiny|base) ;; *) echo "Uso: bash scripts/setup-whisper-termux.sh [tiny|base]";exit 1;;esac
if ! command -v pkg >/dev/null; then echo "Execute este script no Termux. Em computador, configure os caminhos manualmente.";exit 1;fi
printf '%s\n' "Instalação opcional: baixa whisper.cpp oficial e modelo multilíngue $MODEL." "Requer internet, espaço e tempo de compilação. Use CPU e duas threads por padrão."
pkg install git cmake clang make curl
SRC="${HOME}/lexico-whisper/whisper.cpp"
mkdir -p "$(dirname "$SRC")"
if [ ! -d "$SRC/.git" ]; then
  if [ -e "$SRC" ]; then echo "Destino já existe sem repositório Git. Não será sobrescrito.";exit 1;fi
  git clone --depth 1 https://github.com/ggml-org/whisper.cpp.git "$SRC"
fi
cd "$SRC"
cmake -S . -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build --config Release -j 2
if [ ! -s "models/ggml-$MODEL.bin" ]; then
  sh ./models/download-ggml-model.sh "$MODEL"
fi
BIN="$SRC/build/bin/whisper-cli"
WEIGHTS="$SRC/models/ggml-$MODEL.bin"
test -x "$BIN"
test -s "$WEIGHTS"
# Never source a downloaded file. This private config contains only quoted local paths.
umask 077
printf 'export LEXICO_WHISPER_BIN=%q\nexport LEXICO_WHISPER_MODEL=%q\n' "$BIN" "$WEIGHTS" > "$PROJECT/.env.whisper"
printf 'Configuração gravada. Execute:\ncd %q\nbash start-with-whisper.sh\n' "$PROJECT"
