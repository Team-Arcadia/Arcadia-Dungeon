"""Crée le monde de développement « Test donjon » : un superflat créatif, en difficulté normale.
Avec une seed, un donjon nu est construit et le joueur y est téléporté à la première connexion.

    pip install nbtlib
    python tools/dev/make_test_world.py [seed]
    ./gradlew :neoforge:runClient -Pworld="Test donjon"

Remplace le monde existant du même nom.
"""
import json
import shutil
import sys
import time
from pathlib import Path

from nbtlib import Byte, Compound, File, Float, Int, List, Long, String

ROOT = Path(__file__).resolve().parents[2]
CLIENT = ROOT / "run" / "client"
NAME = "Test donjon"


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")


def datapack(root, seed):
    write(root / "pack.mcmeta", json.dumps({"pack": {"pack_format": 48, "description": "Monde de test"}}))
    if seed is None:
        return
    functions = root / "data" / "devworld" / "function"
    write(functions / "load.mcfunction", "scoreboard objectives add devworld dummy\n")
    write(functions / "tick.mcfunction",
          "execute unless score #done devworld matches 1 if entity @a run function devworld:enter\n")
    write(functions / "enter.mcfunction",
          "scoreboard players set #done devworld 1\n"
          f"execute as @r at @s run arcadia_dungeon generate {seed}\n")
    for tag in ("load", "tick"):
        write(root / "data" / "minecraft" / "tags" / "function" / f"{tag}.json",
              json.dumps({"values": [f"devworld:{tag}"]}))


def level_dat():
    layers = List[Compound]([
        Compound({"block": String("minecraft:bedrock"), "height": Int(1)}),
        Compound({"block": String("minecraft:grass_block"), "height": Int(3)}),
    ])
    flat = Compound({"type": String("minecraft:flat"), "settings": Compound({
        "biome": String("minecraft:plains"), "features": Byte(0), "lakes": Byte(0), "layers": layers})})
    dimensions = Compound({"minecraft:overworld": Compound(
        {"type": String("minecraft:overworld"), "generator": flat})})
    for name, preset in (("the_nether", "nether"), ("the_end", "end")):
        source = (Compound({"type": String("minecraft:multi_noise"), "preset": String("minecraft:nether")})
                  if preset == "nether" else Compound({"type": String("minecraft:the_end")}))
        dimensions[f"minecraft:{name}"] = Compound({"type": String(f"minecraft:{name}"), "generator": Compound(
            {"type": String("minecraft:noise"), "settings": String(f"minecraft:{preset}"), "biome_source": source})})
    return Compound({
        "DataVersion": Int(3955), "version": Int(19133),
        "Version": Compound({"Id": Int(3955), "Name": String("1.21.1"), "Series": String("main"),
                             "Snapshot": Byte(0)}),
        "LevelName": String(NAME), "GameType": Int(1), "Difficulty": Byte(2), "hardcore": Byte(0),
        "allowCommands": Byte(1), "initialized": Byte(1),
        # Évite l'écran d'avertissement des dimensions ajoutées.
        "confirmedExperimentalSettings": Byte(1),
        "SpawnX": Int(0), "SpawnY": Int(-60), "SpawnZ": Int(0), "SpawnAngle": Float(0),
        "Time": Long(0), "DayTime": Long(6000), "LastPlayed": Long(int(time.time() * 1000)),
        "DataPacks": Compound({"Enabled": List[String]([String("vanilla"), String("file/devworld")]),
                               "Disabled": List[String]([])}),
        "GameRules": Compound({"doDaylightCycle": String("false"), "doMobSpawning": String("false"),
                               "doWeatherCycle": String("false")}),
        "WorldGenSettings": Compound({"seed": Long(7), "generate_features": Byte(0), "bonus_chest": Byte(0),
                                      "dimensions": dimensions}),
    })


def main():
    seed = sys.argv[1] if len(sys.argv) > 1 else None
    if seed is not None and not seed.lstrip("-").isalnum():
        raise SystemExit("seed : lettres et chiffres seulement")
    world = CLIENT / "saves" / NAME
    if world.exists():
        shutil.rmtree(world)
    datapack(world / "datapacks" / "devworld", seed)
    File({"Data": level_dat()}).save(world / "level.dat", gzipped=True)
    options = CLIENT / "options.txt"
    if not options.exists():
        write(options, "lang:fr_fr\nonboardAccessibility:false\ntutorialStep:none\n"
                       "pauseOnLostFocus:false\nskipMultiplayerWarning:true\n")
    print(f"monde créé : {world}" + (f" (donjon nu, seed {seed})" if seed else ""))


if __name__ == "__main__":
    main()
