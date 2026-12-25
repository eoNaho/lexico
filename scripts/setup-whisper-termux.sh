#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export LEXICO_WHISPER_SIZE="${1:-base}"
exec bash lexico setup whisper
