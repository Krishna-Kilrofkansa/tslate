import sounddevice as sd
from scipy.io.wavfile import write

duration = 5  # seconds
print("Recording... speak now!")
audio = sd.rec(int(duration * 16000), samplerate=16000, channels=1)
sd.wait()
write("test1.wav", 16000, audio)
print("Saved as test.wav")