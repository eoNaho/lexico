#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
PYTHON="$(command -v python || command -v python3)"
PYTHONPATH=services/api "$PYTHON" -m unittest discover -s services/api/tests -v
for f in lexico scripts/*.sh start*.sh; do bash -n "$f"; done
if command -v node >/dev/null; then
  find apps/admin apps/study -name '*.js' -type f -print0 | xargs -0 -n1 node --check
else
  echo "Node.js não instalado; verificação sintática JS não executada."
fi
