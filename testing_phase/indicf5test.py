from transformers import AutoModel
import numpy as np
import soundfile as sf

print("Loading model...")

repo_id = "ai4bharat/IndicF5"

model = AutoModel.from_pretrained(
    repo_id,
    trust_remote_code=True
)

print("Generating speech...")

audio = model(
    "ನಮಸ್ಕಾರ",
    ref_audio_path="test.wav",
    ref_text="नमस्ते"
)

if audio.dtype == np.int16:
    audio = audio.astype(np.float32) / 32768.0

sf.write(
    "output.wav",
    np.array(audio, dtype=np.float32),
    samplerate=24000
)

print("Done! Saved as output.wav")