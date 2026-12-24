#!/data/data/com.termux/files/usr/bin/bash
set -eu
cd "$(dirname "$0")"
if ! command -v python >/dev/null 2>&1; then
  printf '%s\n' "Instale o Python: pkg install python"
  exit 1
fi
exec python -m server.server "$@"
