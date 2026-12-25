#!/usr/bin/env bash
# Explicit user-triggered install. Model weights stay out of the repository.
set -euo pipefail
cd "$(dirname "$0")/.."; ROOT="$PWD"; R="$ROOT/.runtime"
profile="${1:-guided}"; mkdir -p "$R"/{src,models,downloads}; umask 077
case "$profile" in guided|mobile|desktop|whisper|voice-apk) ;; *) echo "Perfil desconhecido"; exit 2;; esac
if command -v pkg >/dev/null; then
  if [[ "$profile" == guided ]]; then pkg install -y python; exit 0; fi
  if [[ "$profile" == voice-apk ]]; then pkg install -y curl; else pkg install -y python git cmake clang make curl libandroid-spawn; fi
elif [[ "$profile" == guided ]]; then (command -v python || command -v python3) >/dev/null || { echo "Instale Python 3.10+"; exit 1; }; exit 0
elif [[ "$profile" != voice-apk ]]; then
  for c in git cmake curl; do command -v "$c" >/dev/null || { echo "Instale $c"; exit 1; }; done
fi
PYTHON="$(command -v python || command -v python3 || true)"
if [[ "$profile" != voice-apk ]]; then test -n "$PYTHON" || { echo "Instale Python 3.10+"; exit 1; }; fi
download(){
  local url="$1" dest="$2" sum="${3:-}" hash="${4:-sha256}"
  if [[ -s "$dest" && -n "$sum" ]] && printf '%s  %s\n' "$sum" "$dest" | "${hash}sum" --check --status; then return; fi
  if [[ -s "$dest" && -z "$sum" ]]; then echo "Já baixado: $dest"; return; fi
  echo "Baixando $(basename "$dest")"
  curl --fail --location --proto '=https' --retry 3 --connect-timeout 20 -o "$dest.part" "$url"
  if [[ -n "$sum" ]]; then printf '%s  %s\n' "$sum" "$dest.part" | "${hash}sum" --check; fi
  mv "$dest.part" "$dest"
}
voice_apk(){
  local lang="${2:-en}" code
  case "$lang" in fr) code=fra;; en) code=eng;; *) echo "Use fr ou en"; return 2;; esac
  local name="sherpa-onnx-2.0.4-arm64-v8a-$code-tts-engine-sherpa-onnx-supertonic-3-tts-int8-2026-05-11.apk"
  download "https://huggingface.co/csukuangfj2/sherpa-onnx-apk/resolve/main/tts-engine-new/2.0.4/$name" "$R/downloads/$name"
  echo "APK de voz: $R/downloads/$name"
  echo "Confira a origem e instale manualmente; selecione o motor de síntese nas configurações do Android. Nenhuma instalação silenciosa."
  printf "Para abrir o instalador: termux-open --view %q\n" "$R/downloads/$name"
}
if [[ "$profile" == voice-apk ]]; then voice_apk "$@"; exit 0; fi
threads="${LEXICO_BUILD_JOBS:-2}"
build(){
  local repo="$1" tag="$2" name="$3" target="$4"; shift 4
  local src="$R/src/$name-$tag"
  if [[ ! -d "$src/.git" ]]; then git clone --depth 1 --branch "$tag" "$repo" "$src"; fi
  [[ "$(git -C "$src" describe --tags --exact-match HEAD)" == "$tag" ]] || { echo "Versão do código divergente: $src"; exit 1; }
  cmake -S "$src" -B "$src/build" -DCMAKE_BUILD_TYPE=Release -DGGML_OPENMP=OFF "$@"
  cmake --build "$src/build" --target "$target" --parallel "$threads"
  test -x "$src/build/bin/$target"
}
whisper_tag=v1.8.2
build https://github.com/ggml-org/whisper.cpp.git "$whisper_tag" whisper whisper-cli
model="${LEXICO_WHISPER_SIZE:-base}"
if [[ "$profile" == desktop ]]; then model="${LEXICO_WHISPER_SIZE:-small}"; fi
case "$model" in tiny) sum=bd577a113a864445d4c299885e0cb97d4ba92b5f;; base) sum=465707469ff3a37a2b9b8d8f89f2f99de7299dac;; small) sum=55356645c2b361a969dfd0ef2c5a50d530afd8d5;; *) echo 'Use tiny, base ou small'; exit 2;; esac
weights="$R/models/ggml-$model.bin"
download "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-$model.bin" "$weights" "$sum" sha1
config="$R/voice.env"; tmp="$config.part"
printf 'export LEXICO_WHISPER_BIN=%q\nexport LEXICO_WHISPER_MODEL=%q\n' "$R/src/whisper-$whisper_tag/build/bin/whisper-cli" "$weights" > "$tmp"
if [[ "$profile" == whisper ]]; then mv "$tmp" "$config"; echo "Whisper pronto."; exit 0; fi
llama_tag=b9222; gpu=0; ctx=2048
if [[ "$profile" == desktop && "${LEXICO_CUDA:-0}" == 1 ]]; then command -v nvcc >/dev/null || { echo "CUDA toolkit ausente."; exit 1; }; gpu=99; fi
if [[ "$gpu" == 99 ]]; then cuda=ON; else cuda=OFF; fi
build https://github.com/ggml-org/llama.cpp.git "$llama_tag" "llama-$cuda" llama-server -DGGML_CUDA="$cuda" -DLLAMA_OPENSSL=OFF -DLLAMA_CURL=OFF
if [[ "$profile" == desktop ]]; then
  name=Qwen3-8B-Q4_K_M.gguf; url="https://huggingface.co/Qwen/Qwen3-8B-GGUF/resolve/main/$name"; sum=d98cdcbd03e17ce47681435b5150e34c1417f50b5c0019dd560e4882c5745785; ctx=4096
else
  name=Qwen3.5-2B-Q4_K_M.gguf; url="https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/f6d5376be1edb4d416d56da11e5397a961aca8ae/$name"; sum=aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223
fi
download "$url" "$R/models/$name" "$sum"
if [[ ! -s "$R/llama.key" ]]; then "$PYTHON" -c 'import secrets; print(secrets.token_urlsafe(32))' > "$R/llama.key"; fi
printf 'export LEXICO_LLAMA_BIN=%q\nexport LEXICO_LLAMA_MODEL=%q\nexport LEXICO_LLM_URL=%q\nexport LEXICO_LLM_API_KEY=%q\nexport LEXICO_GPU_LAYERS=%q\nexport LEXICO_CTX=%q\n' "$R/src/llama-$cuda-$llama_tag/build/bin/llama-server" "$R/models/$name" http://127.0.0.1:8766/v1 "$(cat "$R/llama.key")" "$gpu" "$ctx" >> "$tmp"
mv "$tmp" "$config"
if [[ "$profile" == mobile ]]; then
  if [[ "${LEXICO_NEURAL_TTS:-1}" == 1 ]]; then
    bash scripts/setup-tts-mobile.sh || echo 'Voz neural opcional falhou; use a voz Android ou repita bash lexico tts-mobile.'
  fi
else
  # This optional voice installation uses a separate venv, never global Python.
  if [[ "${LEXICO_NEURAL_TTS:-1}" == 1 ]]; then
    if bash scripts/setup-tts-desktop.sh; then :; else echo 'Voz neural opcional falhou; use voz offline do sistema.'; fi
  fi
fi
echo "Pronto. Execute bash lexico doctor e bash lexico start."
