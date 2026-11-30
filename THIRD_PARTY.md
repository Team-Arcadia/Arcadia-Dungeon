# Code tiers

## God Wand (code Java, licence MIT)

Le moteur d'effets client (`neoforge/src/main/java/com/arcadia/dungeon/client/fx` : shader core chargé avec repli sur le
shader vanilla, chaîne de post-effets qui ne tourne que pendant un effet et s'éteint proprement si elle ne compile pas,
préchauffage à l'entrée en donjon, tremblement « trauma² », impact frames réservées au lanceur, flashs réduits)
s'inspire du code Java de God Wand et en adapte certains principes. Aucune texture, aucun son, aucun shader ni aucun
autre asset de God Wand n'est repris : les shaders et l'atlas d'Arcadia Dungeon sont écrits ou générés par nos soins
(`tools/fx/generate_fx_atlas.py`).

```
MIT License (Applies to Java source and its Java compatibility adapters)

Copyright (c) 2026 HyIsNoob (God Wand contributors)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

La licence MIT de God Wand ne couvre que son code Java ; elle n'accorde aucun droit sur son nom, ses logos ni ses assets.

## Sons et musiques

Les bruitages (`neoforge/src/main/resources/assets/arcadia_dungeon/sounds/sfx`) et les musiques (`sounds/music`) ont été générés avec ElevenLabs.

Les sons et la musique de la salle au-dessus de la brume (`sounds/mist/*.ogg`, 12 fichiers, sources `art/audio/raw/mist/*.mp3`) ont été générés avec ElevenLabs, puis convertis en Vorbis.

Les voix des personnages (`sounds/voice/*.ogg`, 16 fichiers : `boss`, `mentor`, `merchant`, `sage`, variantes 1 à 4) sont des extraits courts, découpés et convertis en Vorbis, de sons générés avec ElevenLabs (sources `art/audio/raw/voice/*.mp3`, dont le manifeste C2PA désigne ElevenLabs comme générateur, action `c2pa.created`, média `trainedAlgorithmicMedia`).
