package com.arcadia.dungeon.core.fx;

import java.util.List;
import java.util.Locale;

/**
 * Sortes de calques d'un effet. Les cinq premières composent un cercle magique (anneaux, runes, polygones et étoiles,
 * texte de glyphes, motif peint) ; viennent ensuite les formes du monde, puis les effets d'écran et le son. Le coût
 * est un nombre de quads dessinés par image et par exemplaire (voir {@link FxLayer#cost()}).
 */
public enum FxLayerType {
    RING(Kind.CIRCLE, 0, List.of()),
    RUNES(Kind.CIRCLE, 0, List.of()),
    POLYGON(Kind.CIRCLE, 0, List.of()),
    GLYPHS(Kind.CIRCLE, 0, List.of()),
    MOTIF(Kind.CIRCLE, 2, List.of()),
    /** Anneau d'onde au sol (onde de choc). */
    WAVE(Kind.WORLD, 32, List.of()),
    BEAM(Kind.WORLD, 2, List.of()),
    /** Sphère ; posée à hauteur 0, sa moitié haute fait un dôme. */
    SPHERE(Kind.WORLD, 96, List.of("volume", "shield", "hex", "shock")),
    COLUMN(Kind.WORLD, 2, List.of("flame", "beam", "electric")),
    /** Traînée lumineuse le long d'un arc de cercle. */
    ARC(Kind.WORLD, 0, List.of()),
    LIGHTNING(Kind.WORLD, 0, List.of()),
    PARTICLES(Kind.WORLD, 0, List.of()),
    /** Image peinte ou forme intégrée, planche d'images animée ({@link FxImage}). */
    IMAGE(Kind.WORLD, 1, List.of()),
    /** Ruban lumineux qui suit le calque (trajectoire, clés) ou un os du porteur ({@link FxTrail}). */
    TRAIL(Kind.WORLD, 0, List.of()),
    /** Forme en volume (cube, cristal, anneau 3D, cylindre, cône, tornade, plan croisé), voir {@link FxShape}. */
    SHAPE(Kind.WORLD, 0, List.of()),
    /** Modèle de l'Atelier affiché par son id (rien si le client ne le connaît pas), voir {@link FxShape}. */
    MODEL(Kind.WORLD, 0, List.of()),
    /** Annonce d'attaque au sol (cercle, cône, ligne) qui se remplit, aux dimensions exactes, voir {@link FxZone}. */
    ZONE(Kind.WORLD, 0, List.of()),
    /** Lance un autre effet en données au début ou à la fin de l'exemplaire, voir {@link FxSpawn}. */
    EFFECT(Kind.WORLD, 0, List.of()),
    /**
     * Déformation de l'image autour d'un point (lot FX3) : onde de choc qui s'élargit ({@code shock}, rayon = taille x
     * progression, épaisseur = largeur) ou air qui tremble ({@code heat}, disque de rayon = taille). Force = intensité
     * x opacité, {@link FxEffectLimits#MAX_DISTORT} au plus. Aucun quad : passe d'écran du client, coupée par son
     * option, par un pack de shaders ou si la passe échoue.
     */
    DISTORT(Kind.WORLD, 0, List.of("shock", "heat")),
    /** Lueur douce (halo). */
    LIGHT(Kind.WORLD, 3, List.of()),
    SHAKE(Kind.SCREEN, 0, List.of()),
    FLASH(Kind.SCREEN, 0, List.of()),
    SOUND(Kind.AUDIO, 0, List.of());

    /** Famille du calque : dessin du cercle, forme du monde, effet d'écran, son. */
    public enum Kind { CIRCLE, WORLD, SCREEN, AUDIO }

    /** Sortes de particules (celles du moteur d'effets). */
    public static final List<String> PARTICLE_KINDS = List.of("spark", "ember", "shard", "glyph", "hexbit", "puff");

    private static final FxLayerType[] VALUES = values();

    public final Kind kind;
    /** Coût fixe en quads (0 : il dépend des paramètres). */
    final int baseCost;
    /** Modes permis (le premier par défaut), vide si le calque n'en a pas. */
    public final List<String> modes;

    FxLayerType(Kind kind, int baseCost, List<String> modes) {
        this.kind = kind;
        this.baseCost = baseCost;
        this.modes = modes;
    }

    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static FxLayerType of(String name) {
        for (FxLayerType type : VALUES) {
            if (type.json().equals(name)) {
                return type;
            }
        }
        return null;
    }

    /** Noms JSON de toutes les sortes, dans l'ordre. */
    public static List<String> names() {
        return java.util.Arrays.stream(VALUES).map(FxLayerType::json).toList();
    }
}
