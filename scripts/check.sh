#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python -m unittest discover -s tests -v
if command -v node >/dev/null; then
  find web/dist -name '*.js' -type f -print0 | xargs -0 -n1 node --check
else
  echo "Node.js não instalado; verificação sintática JS não executada."
fi
