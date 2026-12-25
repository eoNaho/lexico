"""Invoked only when the learner explicitly requests a local TTS playback."""
import json
import sys
from pathlib import Path
import sherpa_onnx
import soundfile

root=Path(sys.argv[1])
data=json.load(sys.stdin)
model=sherpa_onnx.OfflineTtsSupertonicModelConfig(
    duration_predictor=str(root/"duration_predictor.int8.onnx"),
    text_encoder=str(root/"text_encoder.int8.onnx"),
    vector_estimator=str(root/"vector_estimator.int8.onnx"),
    vocoder=str(root/"vocoder.int8.onnx"),
    tts_json=str(root/"tts.json"),unicode_indexer=str(root/"unicode_indexer.bin"),voice_style=str(root/"voice.bin"))
engine=sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(supertonic=model,num_threads=2,provider="cpu",debug=False)))
gen=sherpa_onnx.GenerationConfig()
gen.sid=0;gen.num_steps=8;gen.speed=float(data["rate"]);gen.extra["lang"]=data["language"]
audio=engine.generate(data["text"],gen)
if len(audio.samples)==0:raise RuntimeError("Empty audio")
soundfile.write(sys.argv[2],audio.samples,audio.sample_rate,subtype="PCM_16")
