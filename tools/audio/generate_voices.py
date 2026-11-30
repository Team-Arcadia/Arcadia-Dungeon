"""Génère les « voix » des dialogues : un bip tonal court par personnage, joué toutes les deux ou trois lettres.

  sources  art/audio/voices/voice_<id>.wav
  sons     neoforge/src/main/resources/assets/arcadia_dungeon/sounds/sfx/voice_<id>.ogg (ffmpeg, Vorbis mono)

Synthèse additive (pas d'échantillon extérieur) : fondamentale, quelques harmoniques, enveloppe d'attaque courte et
de chute douce, léger vibrato. Chaque voix a son timbre : maître des donjons grave et doux (bois), maître des classes
franc (carré adouci), marchand aigu et nasillard, Gardien des rouages métallique (modulation en anneau). Le client
fait varier la hauteur à chaque bip. Déterministe.
Usage : python tools/audio/generate_voices.py
"""
import math
import shutil
import struct
import subprocess
import wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "art/audio/voices"
OUT = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon/sounds/sfx"
RATE = 22050

# fréquence, durée (s), harmoniques (rang, amplitude), anneau (Hz, part), souffle
VOICES = {
    "dungeon_master": (196.0, 0.075, [(1, 1.0), (2, 0.35), (3, 0.12)], (0, 0), 0.0),
    "class_master": (262.0, 0.060, [(1, 1.0), (3, 0.30), (5, 0.14), (7, 0.06)], (0, 0), 0.0),
    "merchant": (370.0, 0.055, [(1, 0.8), (2, 0.55), (3, 0.40), (4, 0.22)], (0, 0), 0.02),
    "regent": (110.0, 0.090, [(1, 1.0), (2, 0.5), (3, 0.3), (5, 0.2)], (173.0, 0.55), 0.0),
}


def synth(freq, length, partials, ring, breath):
    n = int(RATE * length)
    out = []
    seed = 12345
    for i in range(n):
        t = i / RATE
        attack = min(1.0, t / 0.006)
        decay = math.exp(-max(0.0, t - 0.006) / (length * 0.45))
        env = attack * decay
        f = freq * (1 + 0.012 * math.sin(2 * math.pi * 9 * t)) * (1 - 0.06 * t / length)
        v = sum(a * math.sin(2 * math.pi * f * k * t) for k, a in partials)
        if ring[0]:
            v = v * (1 - ring[1]) + v * ring[1] * math.sin(2 * math.pi * ring[0] * t)
        if breath:
            seed = (seed * 1103515245 + 12345) & 0x7FFFFFFF
            v += breath * (seed / 0x3FFFFFFF - 1) * 20
        out.append(v * env)
    peak = max(abs(v) for v in out) or 1
    return [v / peak * 0.8 for v in out]


def main():
    SRC.mkdir(parents=True, exist_ok=True)
    ffmpeg = shutil.which("ffmpeg")
    for name, spec in VOICES.items():
        samples = synth(*spec)
        wav = SRC / f"voice_{name}.wav"
        with wave.open(str(wav), "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(v * 32767)) for v in samples))
        if ffmpeg:
            subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", str(wav), "-ac", "1", "-c:a", "libvorbis",
                            "-q:a", "5", str(OUT / f"voice_{name}.ogg")], check=True)
        print("voix", name, "ogg" if ffmpeg else "(ffmpeg absent : wav seul)")


if __name__ == "__main__":
    main()
