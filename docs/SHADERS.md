# Packs de shaders

*English version below.*

Ce que donne le mod avec Sodium + Iris et un pack de shaders, vu en captures par l'auto-test le 04/12/2026, jamais
joué par une personne. Rien n'est promis pour un pack absent du tableau, ni pour Oculus (même API lue, jamais essayé).

## Versions essayées

Minecraft 1.21.1, NeoForge 21.1.250, Sodium 0.8.13, Iris 1.8.14-beta.1, carte NVIDIA RTX 4070 Ti SUPER, 1280 × 720,
réglages par défaut de chaque pack. Scènes : `-Pselftest=fx` (effets du monde : cercles, particules, images,
traînées, formes 3D, zones annoncées, déformation ; Atelier en mode Effets), `hall` (lieu central et son décor client),
`vitrine` (modèles dans l'interface), `peaks` (ennemis et boss animés, attaques annoncées au sol, intro du champion).

| Pack | Version | Avant correction | Après correction |
|---|---|---|---|
| Complementary Reimagined | r5.10.1 | calques au sol invisibles, pas de lueurs ni de déformation | effets comme sans pack ; décor et modèles éclairés par le pack, ombres portées |
| Complementary Unbound | r5.10.1 | idem | idem |
| BSL | 10.1.8 | idem | effets comme sans pack ; décor et modèles bons |
| Photon | 1.4 | idem | idem |
| MakeUp Ultra Fast | 9.6b | idem | idem |
| Solas | 3.9 | idem | idem |
| Iris sans pack | | identique au jeu sans Iris | inchangé |

Partout : décor du lieu central, ennemis, boss, coffres, pièges et interface (hub, vitrine, Atelier) rendus
correctement dès le départ ; aucun shader du pack en échec de compilation au journal (seulement des avertissements
d'Iris sur des uniformes inconnus des deux Complementary : `inPaleGarden`, `inSulfurCaves`, `inIceCaves`,
`endFlashFactor0`). Auto-test `fx,peaks` vert sous les six packs après correction.

Limites connues, non corrigées :

- les effets sont posés par-dessus l'image finale du pack : ni éclairés, ni brouillés, ni reflétés par lui ; un effet
  blanc additif se voit un peu moins sur un ciel très clair ;
- une ligne `GL_INVALID_OPERATION ... not a valid texture name` au journal quand un modèle ou un effet publié est
  retiré sous un pack (rien de visible) ;
- pas de scène dédiée « effet derrière un mur » : vu seulement des piliers et ennemis devant les zones au sol ;
- non essayés : Oculus, autres packs, autres cartes graphiques (AMD, Intel), réglages des packs autres que par défaut.

![Cercle magique : sans pack, pack avant, pack après](images/fx/shaders-cercle.png)

## Ce que fait le mod

- **Détection** : `client/fx/FxCompat` lit l'API publique d'Iris (`net.irisshaders.iris.api.v0.IrisApi`, aussi
  exposée par Oculus) par réflexion, relue chaque seconde ; aucune dépendance au build ni dans le jar.
- **Effets du monde** (`FxEngine`, `FxMotifPass`) : dessinés à `AFTER_LEVEL`, qui sous Iris arrive après l'image finale
  du pack, contre la profondeur de la scène écrite par le pack. Les calques posés à plat sur le sol (anneaux, étoiles,
  runes, cercles et ondes au sol) y perdaient le test de profondeur et disparaissaient. Sous un pack, les lots
  transparents des effets sont avancés en profondeur (`glPolygonOffset`, rien n'est déplacé) ; sans pack, rendu
  inchangé.
- **Passes d'écran** (`FxPost` : lueurs, déformation, images d'impact) : elles tournent sur l'image finale et ne lisent
  pas la profondeur ; gardées sous un pack reconnu (avant : coupées). Coupées si le mod de shaders est là mais que son
  API ne répond pas (prudence), ou par l'option « Effets d'écran » du hub.
- **Décor et modèles** : types de rendu vanilla dans le rendu du monde, traités par le pack comme le reste.

## Refaire l'essai

Les jars de Sodium, d'Iris et les packs ne vont ni dans le dépôt ni dans le jar du mod : les poser dans
`_temp/shaders-test/` (ignoré par git), puis

```bash
./gradlew :neoforge:runSelfTest -Pselftest=fx,peaks -PshaderPack=photon_v1.4.zip --offline
./gradlew :neoforge:runSelfTest -Pselftest=fx -PshaderPack=none --offline                          # Iris sans pack
./gradlew :neoforge:runSelfTest -Pselftest=fx -PshaderPack=BSL_v10.1.8.zip -PnoShaderFallback --offline  # rendu d'avant
```

`-PshaderPack` lance l'auto-test dans `run/selftest-shaders` (Sodium, Iris, ArcadiaBuild et le pack copiés, Iris
configuré par `config/iris.properties`) ; `-PshaderMods=<dossier>` change le dossier des jars ; `-PnoShaderFallback`
coupe les replis (profondeur et passes d'écran comme avant). Sans ces propriétés, l'auto-test et le build ne changent
pas. Captures : `run/selftest-shaders/selftest-shots`.

---

# Shader packs

What the mod looks like with Sodium + Iris and a shader pack, seen in self-test screenshots on 2026-12-04, never played
by a person. Nothing is promised for a pack missing from the table, nor for Oculus (same API read, never tried).

Tested: Minecraft 1.21.1, NeoForge 21.1.250, Sodium 0.8.13, Iris 1.8.14-beta.1, NVIDIA RTX 4070 Ti SUPER, default pack
settings; Complementary Reimagined r5.10.1, Complementary Unbound r5.10.1, BSL 10.1.8, Photon 1.4, MakeUp Ultra Fast
9.6b, Solas 3.9. Before the fix, under all six: flat ground layers of effects (rings, stars, runes) vanished and glow
and distortion were off. After: effects look as without a pack, glow and distortion on; decor, enemies, bosses, chests,
traps and interface were fine from the start. Self-test `fx,peaks` green under all six.

Known limits: effects are drawn over the pack's final image (not lit, fogged or reflected by it; plain white additive
effects show a little less on very bright skies); a harmless `GL_INVALID_OPERATION` log line when a published model or
effect is removed under a pack; no dedicated "effect behind a wall" scene; Oculus, other packs, other GPUs and
non-default pack settings not tried.

The mod reads Iris's public API by reflection (`FxCompat`, no build dependency). Under a pack, effect batches get a
small depth bias (nothing moves); screen passes run on the final image and stay on, unless the shader mod's API does
not answer. Without a pack nothing changes. Re-run: put the jars in `_temp/shaders-test/`, then
`./gradlew :neoforge:runSelfTest -Pselftest=fx,peaks -PshaderPack=<zip> --offline` (`none` = Iris without a pack,
`-PnoShaderFallback` = previous rendering).
