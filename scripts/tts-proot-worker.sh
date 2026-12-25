#!/usr/bin/env bash
set -euo pipefail
# The API supplies the worker, model and a new temporary output directory.
# Only these are mounted, not the study database.
test "$#" -eq 3
exec proot-distro login --isolated --bind "$1:/tmp/lexico-worker.py" --bind "$2:/opt/lexico-model" --bind "$(dirname "$3"):/tmp/lexico-output" lexico-voice -- /opt/lexico-tts/bin/python /tmp/lexico-worker.py /opt/lexico-model "/tmp/lexico-output/$(basename "$3")"
