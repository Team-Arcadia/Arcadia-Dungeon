"""Icônes 16 x 16 des outils de l'éditeur de salles (barre d'outils d'ArcadiaBuild).

    python tools/editor/make_icons.py

Écrit neoforge/src/main/resources/assets/arcadia_dungeon/textures/gui/sprites/tool/*.png.
"""
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "neoforge/src/main/resources/assets/arcadia_dungeon/textures/gui/sprites/tool"
INK = (24, 24, 34, 255)
COPPER = (214, 140, 72, 255)
LIGHT = (242, 242, 248, 255)
TEAL = (80, 200, 190, 255)
RED = (232, 64, 64, 255)

# Dessins en texte : '.' vide, 'o' contour, 'c' cuivre, 'l' clair, 't' turquoise, 'r' rouge.
PALETTE = {".": None, "o": INK, "c": COPPER, "l": LIGHT, "t": TEAL, "r": RED}

PIN = [
    "................",
    ".....oooooo.....",
    "....occcccco....",
    "...occcccccco...",
    "...occcllccco...",
    "...occllllcco...",
    "...occcllccco...",
    "...occcccccco...",
    "....occcccco....",
    ".....occcco.....",
    "......occo......",
    "......occo......",
    ".......oo.......",
    "....oooooooo....",
    "....otttttto....",
    "....oooooooo....",
]

LINK = [
    "................",
    ".oooooo.........",
    ".occcco.........",
    ".occcco.........",
    ".occccoo........",
    ".occcco.o.......",
    ".oooooo..o......",
    ".........lo.....",
    "..........lo....",
    "...........o....",
    ".........oooooo.",
    ".........otttto.",
    ".........otttto.",
    ".........otttto.",
    ".........otttto.",
    ".........oooooo.",
]

REMOVE = [
    "................",
    ".....oooooo.....",
    "....occcccco....",
    "...occcccccco...",
    "...occcllccco...",
    "...occllllcco...",
    "...occcllccco...",
    "...occcccccco...",
    "....occcccco....",
    ".....occcco.....",
    "......occooo...o",
    "......ocoorro.oro",
    ".......o.orrrorro",
    "..........orrrro.",
    ".........orrrro..",
    "........orro.oro.",
]

# Marqueur au centre, quatre flèches turquoise (comme l'outil Déplacer d'ArcadiaBuild).
MOVE = [
    ".......oo.......",
    "......otto......",
    ".....otttto.....",
    "....oooooooo....",
    "...o.occcco.o...",
    "..oto.occo.oto..",
    ".otto.ocll.otto.",
    "ottto.ocllcottto",
    "ottto.occccottto",
    ".otto..occ.otto.",
    "..oto...o..oto..",
    "...o........o...",
    "....oooooooo....",
    ".....otttto.....",
    "......otto......",
    ".......oo.......",
]


def draw(name, rows):
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row.ljust(16, ".")[:16]):
            color = PALETTE[ch]
            if color:
                image.putpixel((x, y), color)
    OUT.mkdir(parents=True, exist_ok=True)
    image.save(OUT / f"{name}.png")


if __name__ == "__main__":
    draw("dungeon_marker", PIN)
    draw("dungeon_link", LINK)
    draw("dungeon_remove", REMOVE)
    draw("dungeon_move", MOVE)
    print("icônes écrites dans", OUT)
