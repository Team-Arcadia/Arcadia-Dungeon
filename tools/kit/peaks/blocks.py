"""Palette et prédicats de blocs du kit « peaks » : constantes, états de blocs, propriétés (collision, lumière).

Réexporté par `lib` (une seule importation `from .lib import *` suffit dans un fichier d'acte)."""
NS = "arcadia_dungeon"
KIT = "peaks"
LOOT = f"{NS}:peaks"
CELL, FLOOR = 16, 4
DOOR = range(5, 11)
DOOR_HEIGHT = 5
MIN_LIGHT = 8
SIDES = ("north", "east", "south", "west")
N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))
N6 = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
TOWARD = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east"}
RIGHT = {"north": "east", "east": "south", "south": "west", "west": "north"}
FACING_OF = {v: k for k, v in TOWARD.items()}
ENEMIES = {k: f"{NS}:peaks_{k}" for k in ("squire", "bulwark", "pikeman", "hound", "golem", "captain")}


# ---------------------------------------------------------------- blocs
def mc(name, **props):
    """État de bloc vanilla `minecraft:name[k=v,...]` (propriétés triées)."""
    if not props:
        return f"minecraft:{name}"
    return f"minecraft:{name}[" + ",".join(f"{k}={v}" for k, v in sorted(props.items())) + "]"


def stairs(material, facing, half="bottom", shape="straight"):
    """Marche `material_stairs` ; `facing` = côté du dossier (la montée va vers facing)."""
    return mc(f"{material}_stairs", facing=facing, half=half, shape=shape, waterlogged="false")


def slab(material, kind="bottom"):
    """Dalle `material_slab` (`bottom`, `top`, `double`)."""
    return mc(f"{material}_slab", type=kind, waterlogged="false")


def wall(material):
    """Muret (ses liaisons sont calculées par `finish`)."""
    return mc(f"{material}_wall")


def log(wood="spruce", axis="y", stripped=True):
    """Bûche d'étai : `stripped_spruce_log` par défaut."""
    return mc(f"{'stripped_' if stripped else ''}{wood}_log", axis=axis)


def lantern(hanging=True):
    return mc("lantern", hanging=str(hanging).lower(), waterlogged="false")


def campfire(facing="north", lit=True):
    """Brasero (feu de camp allumé) : à poser hors du passage, sur un socle."""
    return mc("campfire", facing=facing, lit=str(lit).lower(), signal_fire="false", waterlogged="false")


def chain(axis="y"):
    return mc("chain", axis=axis, waterlogged="false")


def lever(facing, face="wall"):
    return mc("lever", face=face, facing=facing, powered="false")


def bulb(stage="", lit=True):
    """Ampoule de cuivre cirée ; `stage` : '', 'exposed', 'weathered', 'oxidized' (lumière 15, 12, 8, 4)."""
    return mc(f"waxed_{stage + '_' if stage else ''}copper_bulb", lit=str(lit).lower(), powered="false")


def rail(shape="north_south"):
    return mc("rail", shape=shape, waterlogged="false")


def anvil_block(facing="north", wear=""):
    return mc(f"{wear + '_' if wear else ''}anvil", facing=facing)


def trapdoor(wood, facing, half="top", open_=False):
    return mc(f"{wood}_trapdoor", facing=facing, half=half, open=str(open_).lower(), powered="false",
              waterlogged="false")


AIR = mc("air")
BARRIER = mc("barrier")
# Roche sombre.
DEEPSLATE = mc("deepslate", axis="y")
COBBLED = mc("cobbled_deepslate")
BASALT = mc("basalt", axis="y")
BASALT_POL = mc("polished_basalt", axis="y")
BASALT_SMOOTH = mc("smooth_basalt")
TUFF = mc("tuff")
TUFF_POL = mc("polished_tuff")
TUFF_BRICKS = mc("tuff_bricks")
TUFF_CHISELED = mc("chiseled_tuff")
TUFF_BRICKS_CHISELED = mc("chiseled_tuff_bricks")
DEEP_TILES = mc("deepslate_tiles")
DEEP_TILES_CRACKED = mc("cracked_deepslate_tiles")
BLACKSTONE = mc("polished_blackstone")  # avec parcimonie
# Cuivre : bronze (ciré) puis oxydation.
BRONZE = mc("waxed_cut_copper")
BRONZE_BLOCK = mc("waxed_copper_block")
BRONZE_CHISELED = mc("waxed_chiseled_copper")
CU_EXPOSED = mc("waxed_exposed_cut_copper")
CU_WEATHERED = mc("waxed_weathered_cut_copper")
CU_OXIDIZED = mc("waxed_oxidized_cut_copper")
CU_CHISELED_OX = mc("waxed_oxidized_chiseled_copper")
CU_CHISELED_WEA = mc("waxed_weathered_chiseled_copper")
GRATE = mc("waxed_copper_grate")
GRATE_OX = mc("waxed_oxidized_copper_grate")
# Lumière ambrée : filons du mod (roche sombre fendue de cristal), jamais de cube lumineux vanilla ni de verre.
AMBER = f"{NS}:amber_vein"              # lumière 12 : le corps des veines
AMBER_DENSE = f"{NS}:amber_vein_dense"  # lumière 14 : nœuds des veines, lampes encastrées
RAW_COPPER = mc("raw_copper_block")
LANTERN = lantern(True)
LANTERN_STAND = lantern(False)
CHAIN = chain()
LAVA = mc("lava", level="0")
WATER = mc("water", level="0")
LAVA_CAULDRON = mc("lava_cauldron")
IRON_BARS = mc("iron_bars")
SNOW_LAYER = mc("snow", layers="1")
SNOW_BLOCK = mc("snow_block")
POWDER_FREE_ICE = mc("packed_ice")
SPRUCE_PLANKS = mc("spruce_planks")
DARK_PLANKS = mc("dark_oak_planks")
ANVIL = anvil_block()
BARREL = mc("barrel", facing="up", open="false")
BLAST_FURNACE = mc("blast_furnace", facing="south", lit="true")
SMITHING = mc("smithing_table")
GRINDSTONE = mc("grindstone", face="floor", facing="north")


# ---------------------------------------------------------------- propriétés des blocs (contrôles et outils)
def base(state):
    """Nom sans espace de noms ni propriétés ; None pour None."""
    return None if state is None else state.split("[", 1)[0].split(":", 1)[1]


def props(state):
    if state is None or "[" not in state:
        return {}
    return dict(item.split("=") for item in state[:-1].split("[", 1)[1].split(","))


NO_COLLISION = {"air", "cave_air", "water", "lava", "lever", "cobweb", "light", "glow_lichen", "vine",
                "redstone_wire", "rail", "snow"}


def no_collision(state):
    """Vide pour le passage (tapis, plaque, rail, couche de neige comprises)."""
    if state is None:
        return True
    name = base(state)
    return (name in NO_COLLISION or name.endswith("_carpet") or name.endswith("pressure_plate")
            or name.endswith("torch") or name.endswith("_button"))


def is_fluid(state):
    return base(state) in ("water", "lava")


THIN = ("_wall", "_fence", "_pane", "iron_bars", "chain", "candle", "_bud", "amethyst_cluster", "end_rod",
        "lightning_rod", "trapdoor", "_door", "flower_pot", "potted_", "heavy_core", "campfire", "lectern",
        "grindstone", "decorated_pot", "bell", "lava_cauldron", "barrier")


def is_lantern(name):
    return name in ("lantern", "soul_lantern")


def is_floor(state):
    """Bloc sur lequel on se tient sans risque (ni muret, ni décor fin, ni fluide, ni barrière)."""
    if state is None or no_collision(state):
        return False
    name = base(state)
    return not is_lantern(name) and not any(t in name for t in THIN) and name != "magma_block"


def is_wall_like(name):
    return name is not None and name.endswith("_wall") and not name.endswith("wall_torch")


TRANSPARENT = ("glass", "_pane", "iron_bars", "chain", "lantern", "torch", "candle", "_bud", "cluster", "lever",
               "_button", "pressure_plate", "_carpet", "_fence", "end_rod", "lightning_rod", "chest", "trapdoor",
               "_door", "heavy_core", "campfire", "cobweb", "copper_grate", "lectern", "grindstone", "potted_",
               "flower_pot", "vine", "glow_lichen", "barrier", "anvil", "cauldron")


def opaque(state):
    """Arrête la lumière (prudent : marches et dalles comptent comme pleines)."""
    if state is None or no_collision(state):
        return False
    name = base(state)
    if is_wall_like(name):
        return False
    return not any(t in name for t in TRANSPARENT)


def full_cube(state):
    """Cube plein qui cache ce qu'il y a derrière (sert à l'élagage du remplissage)."""
    if not opaque(state):
        return False
    name = base(state)
    return not any(t in name for t in ("_stairs", "_slab", "_wall", "anvil", "barrel_", "smithing", "furnace"))


def emission(state):
    """Lumière de bloc émise (valeurs vanilla 1.21.1 des blocs utilisés)."""
    if state is None:
        return 0
    name, p = base(state), props(state)
    if name in ("amber_vein", "amber_vein_dense"):
        return 14 if name == "amber_vein_dense" else 12
    if name in ("lantern", "sea_lantern", "glowstone", "shroomlight", "lava", "jack_o_lantern", "beacon",
                "lava_cauldron"):
        return 15
    if name.endswith("copper_bulb"):
        if p.get("lit") != "true":
            return 0
        for stage, level in (("oxidized", 4), ("weathered", 8), ("exposed", 12)):
            if stage in name:
                return level
        return 15
    if name in ("soul_lantern", "crying_obsidian"):
        return 10
    if name == "campfire":
        return 15 if p.get("lit") == "true" else 0
    if name == "blast_furnace":
        return 13 if p.get("lit") == "true" else 0
    if name.endswith("candle"):
        return 3 * int(p.get("candles", "1")) if p.get("lit") == "true" else 0
    if name == "magma_block":
        return 3
    return 0
