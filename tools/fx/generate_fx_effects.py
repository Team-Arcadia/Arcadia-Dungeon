"""Écrit les effets en données livrés avec le mod (assets/arcadia_dungeon/arcadia_fx/<id>.json).

Exemples du format décrit dans docs/EFFETS.md : un cercle magique assemblé (anneaux, runes, étoile, texte de glyphes,
motif peint), une explosion de runes (onde, sphère, colonne, éclair d'écran, secousse), un pilier d'orage (éclairs,
colonne électrique, arc) et une aura en boucle teintée par la classe. Le motif peint est dessiné ici (Pillow) et
embarqué en base64. Relancer après une modification : python tools/fx/generate_fx_effects.py
"""

import base64
import io
import json
import math
import pathlib

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon/arcadia_fx"


def sigil_png(side=64):
    """Sceau blanc sur fond transparent : cercle, triangle croisé et œil central (dessiné à 4x puis réduit)."""
    big = side * 4
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = big / 2
    w = big // 40
    d.ellipse([c - big * 0.46, c - big * 0.46, c + big * 0.46, c + big * 0.46], outline=(255, 255, 255, 255), width=w)
    for turn in (0, math.pi):
        pts = [(c + math.cos(turn + a) * big * 0.42, c + math.sin(turn + a) * big * 0.42)
               for a in (-math.pi / 2, math.pi / 6, 5 * math.pi / 6)]
        d.polygon(pts, outline=(255, 255, 255, 230), width=w)
    d.ellipse([c - big * 0.16, c - big * 0.09, c + big * 0.16, c + big * 0.09], outline=(255, 255, 255, 255), width=w)
    d.ellipse([c - big * 0.05, c - big * 0.05, c + big * 0.05, c + big * 0.05], fill=(255, 255, 255, 255))
    for i in range(12):
        a = i * math.pi / 6
        r0, r1 = big * 0.30, big * 0.36
        d.line([(c + math.cos(a) * r0, c + math.sin(a) * r0), (c + math.cos(a) * r1, c + math.sin(a) * r1)],
               fill=(255, 255, 255, 200), width=w)
    img = img.resize((side, side), Image.LANCZOS)
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return base64.b64encode(buf.getvalue()).decode("ascii")


def k(t, v, e=None):
    key = {"t": t, "v": v}
    if e:
        key["e"] = e
    return key


def fade(span, inside=6, outside=12, peak=1.0):
    """Opacité : monte en `inside` ticks, tient, retombe sur les `outside` derniers."""
    return [k(0, 0), k(inside, peak, "out"), k(max(inside + 1, span - outside), peak), k(span, 0, "in")]


def magic_circle():
    n = 80
    return {
        "schema_version": 1, "label": "Cercle magique", "length": n, "color": "caster",
        "motifs": [sigil_png()],
        "layers": [
            {"type": "ring", "name": "anneau extérieur", "segments": 72,
             "keys": {"size": [k(0, 1.2), k(14, 3.0, "out")], "width": [k(0, 0.16)],
                      "progress": [k(0, 0), k(16, 1, "smooth")], "rotation": [k(0, 0), k(n, 90)],
                      "opacity": fade(n), "color": [k(0, "#ffffffff")]}},
            {"type": "ring", "name": "anneau pointillé", "segments": 64, "dash": 0.45,
             "keys": {"size": [k(0, 2.55)], "width": [k(0, 0.08)], "rotation": [k(0, 0), k(n, -140)],
                      "progress": [k(4, 0), k(20, 1, "smooth")], "opacity": fade(n, 10)}},
            {"type": "runes", "name": "runes", "count": 18, "seed": 7,
             "keys": {"size": [k(0, 2.75)], "width": [k(0, 0.42)], "rotation": [k(0, 0), k(n, 60)],
                      "progress": [k(6, 0), k(26, 1)], "opacity": fade(n, 10)}},
            {"type": "polygon", "name": "étoile", "sides": 7, "step": 3,
             "keys": {"size": [k(0, 2.2)], "width": [k(0, 0.07)], "rotation": [k(0, 0), k(n, -45)],
                      "progress": [k(8, 0), k(30, 1, "smooth")], "opacity": fade(n, 8)}},
            {"type": "glyphs", "name": "inscription", "text": "ARCANA VIA LUX",
             "keys": {"size": [k(0, 1.55)], "width": [k(0, 0.26)], "rotation": [k(0, 0), k(n, 120)],
                      "progress": [k(14, 0), k(34, 1)], "opacity": fade(n, 10)}},
            {"type": "motif", "name": "sceau peint", "motif": 0, "tint": "fixed",
             "keys": {"size": [k(10, 0), k(24, 1.1, "back")], "rotation": [k(0, 0), k(n, -180)],
                      "opacity": fade(n, 14, 14, 0.9), "color": [k(0, "#ffe9f1ff")]}},
            {"type": "light", "name": "lueur", "keys": {"size": [k(0, 1), k(20, 3.2, "out")], "y": [k(0, 0.2)],
                                                       "opacity": fade(n, 12, 20, 0.55)}},
            {"type": "particles", "name": "étincelles", "kind": "glyph", "rate": 2, "life": 30, "speed": 0.05,
             "gravity": -0.004, "start": 12, "end": 66,
             "keys": {"size": [k(0, 2.8)], "width": [k(0, 0.18)]}},
            {"type": "sound", "sound": "arcadia_dungeon:mage_cast", "start": 2, "end": 3, "volume": 0.8,
             "pitch": 0.9},
        ],
    }


def rune_burst():
    n = 40
    return {
        "schema_version": 1, "label": "Explosion de runes", "length": n, "color": "caster",
        "layers": [
            {"type": "ring", "name": "anneau qui se resserre", "end": 14, "segments": 48,
             "keys": {"size": [k(0, 3.0), k(12, 0.4, "in")], "width": [k(0, 0.12)], "opacity": fade(14, 2, 4)}},
            {"type": "wave", "name": "onde", "start": 12, "repeat": 2, "every": 6,
             "keys": {"size": [k(0, 0.5), k(20, 6.5, "out")], "opacity": [k(0, 1), k(28, 0, "in")]}},
            {"type": "sphere", "name": "souffle", "mode": "shock", "start": 12, "end": 30,
             "keys": {"size": [k(0, 0.3), k(14, 3.2, "out")], "y": [k(0, 0.8)], "opacity": [k(0, 1), k(18, 0)]}},
            {"type": "column", "name": "flamme", "mode": "flame", "start": 12, "end": 34,
             "keys": {"width": [k(0, 1.6), k(22, 0.2)], "height": [k(0, 0.5), k(6, 5, "out"), k(22, 2)],
                      "opacity": [k(0, 1), k(22, 0, "in")]}},
            {"type": "particles", "name": "éclats", "kind": "shard", "rate": 10, "life": 24, "speed": 0.35,
             "gravity": 0.03, "start": 12, "end": 15,
             "keys": {"size": [k(0, 0.6)], "width": [k(0, 0.25)], "y": [k(0, 0.4)]}},
            {"type": "flash", "name": "éclair d'écran", "start": 12, "end": 13, "ticks": 6, "tint": "caster",
             "keys": {"intensity": [k(0, 0.35)]}},
            {"type": "shake", "name": "secousse", "start": 12, "end": 13, "keys": {"intensity": [k(0, 0.8)]}},
            {"type": "sound", "sound": "arcadia_dungeon:mage_impact", "start": 12, "end": 13},
        ],
    }


def storm_pillar():
    n = 60
    return {
        "schema_version": 1, "label": "Pilier d'orage", "length": n, "seed": 42,
        "layers": [
            {"type": "ring", "name": "cercle au sol", "segments": 48, "dash": 0.2,
             "keys": {"size": [k(0, 0.5), k(10, 2.2, "out")], "width": [k(0, 0.1)],
                      "rotation": [k(0, 0), k(n, 180)], "opacity": fade(n, 6, 14),
                      "color": [k(0, "#ff9fd0ff"), k(30, "#ffe0f4ff")]}},
            {"type": "column", "name": "colonne électrique", "mode": "electric", "start": 8, "end": 52,
             "keys": {"width": [k(0, 0.2), k(8, 1.1, "back")], "height": [k(0, 7)],
                      "opacity": fade(44, 4, 10), "color": [k(0, "#ff8fc4ff")]}},
            {"type": "lightning", "name": "éclairs", "start": 10, "end": 18, "repeat": 4, "every": 9,
             "segments": 14, "keys": {"height": [k(0, 8)], "x": [k(0, 0.4)], "width": [k(0, 0.12)],
                                      "color": [k(0, "#ffd6f0ff")]}},
            {"type": "arc", "name": "arc tournant", "start": 6, "end": 54, "segments": 24, "sweep": 300,
             "keys": {"size": [k(0, 1.6)], "y": [k(0, 0.6), k(48, 5.5, "smooth")], "width": [k(0, 0.35)],
                      "rotation": [k(0, 0), k(48, 540)], "progress": [k(0, 0.2), k(12, 1)],
                      "opacity": fade(48, 4, 12), "color": [k(0, "#ffb0e0ff")]}},
            {"type": "light", "name": "lueur haute", "start": 8, "end": 52,
             "keys": {"size": [k(0, 2.5)], "y": [k(0, 5)], "opacity": fade(44, 4, 10, 0.6),
                      "color": [k(0, "#ff9fd0ff")]}},
            {"type": "particles", "name": "étincelles", "kind": "spark", "rate": 3, "life": 16, "speed": 0.2,
             "gravity": 0.01, "start": 8, "end": 50, "keys": {"size": [k(0, 0.8)], "width": [k(0, 0.12)]}},
            {"type": "shake", "start": 10, "end": 11, "keys": {"intensity": [k(0, 0.4)]}},
        ],
    }


def class_aura():
    n = 40
    return {
        "schema_version": 1, "label": "Aura de classe", "length": n, "loop": True, "life": 200, "color": "caster",
        "layers": [
            {"type": "ring", "name": "anneau", "segments": 48,
             "keys": {"size": [k(0, 1.3)], "width": [k(0, 0.07)], "rotation": [k(0, 0), k(n, 90)],
                      "opacity": [k(0, 0.7), k(20, 0.4, "smooth"), k(40, 0.7, "smooth")]}},
            {"type": "arc", "name": "arc", "segments": 16, "sweep": 140,
             "keys": {"size": [k(0, 1.1)], "y": [k(0, 0.1), k(n, 2.0)], "width": [k(0, 0.18)],
                      "rotation": [k(0, 0), k(n, 360)], "opacity": [k(0, 0), k(6, 0.9), k(30, 0.9), k(40, 0)]}},
            {"type": "particles", "kind": "ember", "rate": 1, "life": 24, "speed": 0.03, "gravity": -0.003,
             "keys": {"size": [k(0, 1.0)], "width": [k(0, 0.12)]}},
        ],
    }


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, build in (("magic_circle", magic_circle), ("rune_burst", rune_burst), ("storm_pillar", storm_pillar),
                        ("class_aura", class_aura)):
        text = json.dumps(build(), ensure_ascii=False, indent=2) + "\n"
        (OUT / (name + ".json")).write_text(text, encoding="utf-8", newline="\n")
        print(name, len(text.encode("utf-8")), "octets")


if __name__ == "__main__":
    main()
