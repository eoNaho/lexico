"""Optional local neural TTS; explicit offline model and isolated worker."""
import json
import os
import subprocess
import shutil
import tempfile
import threading
from pathlib import Path
from .learning import Invalid, require_lang

LOCK=threading.Lock()
FILES=("duration_predictor.int8.onnx","text_encoder.int8.onnx","vector_estimator.int8.onnx","vocoder.int8.onnx","tts.json","unicode_indexer.bin","voice.bin")
def config():
    py=os.getenv("LEXICO_TTS_PYTHON");model=os.getenv("LEXICO_TTS_MODEL")
    if not py or not model:return None
    p,m=Path(py),Path(model)
    if not p.is_file() or not all((m/f).is_file() for f in FILES):return None
    return p,m
def status():
    return {"provider":"sherpa-onnx / Supertonic","available":config() is not None,"note":"Voz neural opcional no PC ou Debian/Termux. Alternativa: voz do dispositivo offline."}
def synthesize(obj):
    lang=require_lang(obj.get("language"));text=obj.get("text");rate=obj.get("rate",1)
    if not isinstance(text,str) or not 1<=len(text.strip())<=550 or type(rate) not in (float,int) or not .5<=rate<=1.5:raise Invalid("Texto ou velocidade inválidos.")
    c=config()
    if c is None:raise Invalid("Voz neural não configurada.")
    if not LOCK.acquire(blocking=False):raise Invalid("Voz ocupada.")
    try:
        with tempfile.TemporaryDirectory(prefix="lexico-tts-") as temp:
            out=Path(temp)/"speech.wav"
            try:
                cmd=[str(c[0]),str(Path(__file__).with_name("tts_worker.py")),str(c[1]),str(out)]
                if os.getenv("LEXICO_TTS_PROOT")=="1":
                    bash=shutil.which("bash")
                    if not bash:raise ValueError("bash")
                    cmd.insert(0,bash)
                subprocess.run(cmd,input=json.dumps({"text":text,"language":lang,"rate":rate}).encode(),stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,check=True,timeout=90)
                if not out.is_file() or not 44<out.stat().st_size<10_000_000:raise ValueError("audio")
                data=out.read_bytes()
                if data[:4]!=b"RIFF" or data[8:12]!=b"WAVE":raise ValueError("audio")
                return data
            except (OSError,ValueError,subprocess.SubprocessError) as exc:raise Invalid("Falha na voz neural local. Confira a instalação.") from exc
    finally:LOCK.release()
