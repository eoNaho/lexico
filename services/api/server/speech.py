"""Optional local whisper.cpp subprocess bridge. Disabled unless explicitly configured.
Only accepts explicitly submitted local WAV recordings, never URLs. Temp files
are removed after inference, including errors. No recording or text logging.
"""
from __future__ import annotations
import array
import io
import os
import subprocess
import sys
import tempfile
import threading
import wave
from pathlib import Path
from .learning import Invalid, require_lang

MAX_WAV=1_040_000
MAX_SECONDS=30
_LOCK=threading.Lock()

def configuration():
    binary=os.environ.get("LEXICO_WHISPER_BIN")
    model=os.environ.get("LEXICO_WHISPER_MODEL")
    if not binary or not model:return None
    b=Path(binary).expanduser();m=Path(model).expanduser()
    if not b.is_file() or not os.access(b,os.X_OK) or not m.is_file():return None
    return b.resolve(),m.resolve()

def status():
    return {"provider":"whisper.cpp","available":configuration() is not None,"max_seconds":MAX_SECONDS,
            "format":"WAV PCM mono 16 kHz 16-bit","note":"Transcrição local opcional. Não avalia pronúncia, não conversa nem gera voz."}

def validate_wav(raw):
    if not 44<=len(raw)<=MAX_WAV:raise Invalid("Gravação WAV inválida ou muito longa.")
    try:
        with wave.open(io.BytesIO(raw),"rb") as f:
            frames=f.getnframes()
            if f.getnchannels()!=1 or f.getsampwidth()!=2 or f.getframerate()!=16000 or f.getcomptype()!="NONE":
                raise Invalid("Use WAV PCM mono 16 kHz, 16 bits.")
            if not 1<=frames<=16000*MAX_SECONDS:raise Invalid("Grave de 1 amostra a 30 segundos.")
            data=f.readframes(frames)
            if len(data)!=frames*2:raise Invalid("WAV truncado.")
    except (wave.Error,EOFError) as e:raise Invalid("WAV inválido.") from e
    samples=array.array("h");samples.frombytes(data)
    if sys.byteorder!="little":samples.byteswap()
    # Obvious digital silence only. Not voice activity detection or a pronunciation score.
    if max(abs(x) for x in samples)<40:raise Invalid("A gravação parece silenciosa. Grave uma resposta audível.")
    return frames/16000

def transcribe(raw,lang):
    require_lang(lang)
    config=configuration()
    if not config:raise Invalid("Whisper não configurado. Use o reconhecimento Android ou configure o Termux.")
    duration=validate_wav(raw)
    if not _LOCK.acquire(blocking=False):raise Invalid("Whisper está ocupado. Aguarde a transcrição anterior.")
    try:
        binary,model=config
        with tempfile.TemporaryDirectory(prefix="lexico-speech-") as tmp:
            directory=Path(tmp);wav=directory/"input.wav";out=directory/"result"
            wav.write_bytes(raw)
            try:
                subprocess.run([str(binary),"-m",str(model),"-f",str(wav),"-l",lang,"-t","2","-otxt","-of",str(out),"-nt","-nf"],
                               cwd=directory,stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,
                               timeout=180,check=True,shell=False)
            except subprocess.TimeoutExpired as e:raise Invalid("A transcrição excedeu 180 segundos.") from e
            except (subprocess.CalledProcessError,OSError) as e:raise Invalid("O Whisper não executou corretamente; verifique o binário e o modelo no Termux.") from e
            result=out.with_suffix(".txt")
            if not result.is_file():raise Invalid("Whisper não retornou transcrição.")
            text=result.read_text(encoding="utf-8",errors="replace").strip()[:600]
            if not text or text in ("[BLANK_AUDIO]","[silence]","[ Silence ]"):raise Invalid("Nenhuma fala foi transcrita. Tente novamente.")
            return {"text":text,"language":lang,"duration_seconds":round(duration,2),"provider":"whisper.cpp"}
    finally:_LOCK.release()
