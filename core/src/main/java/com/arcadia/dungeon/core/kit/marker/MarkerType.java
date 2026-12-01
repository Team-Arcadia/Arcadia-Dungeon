package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.spawn.WavePlan;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapPool;
import com.arcadia.dungeon.core.trap.TrapTrigger;

import java.util.List;
import java.util.Locale;

import static com.arcadia.dungeon.core.kit.marker.ParamSpec.bool;
import static com.arcadia.dungeon.core.kit.marker.ParamSpec.choice;
import static com.arcadia.dungeon.core.kit.marker.ParamSpec.integer;
import static com.arcadia.dungeon.core.kit.marker.ParamSpec.items;
import static com.arcadia.dungeon.core.kit.marker.ParamSpec.number;
import static com.arcadia.dungeon.core.kit.marker.ParamSpec.seconds;
import static com.arcadia.dungeon.core.kit.marker.ParamSpec.spawns;

/** Types de marqueurs reconnus, avec leur forme, leur orientation et leurs paramètres. Voir docs/KITS.md. */
public enum MarkerType {
    /** Point d'apparition des mobs de la salle ; remplace {@code wave_spawns}. */
    MOB_SPAWN(false, FacingRule.NONE,
            ParamSpec.id("group"), integer("weight", 1, 100, 1)),
    /** Point d'apparition du boss ; remplace {@code boss_spawns}. */
    BOSS_SPAWN(false, FacingRule.NONE),
    /**
     * Coffre de donjon : {@code loot} table de butin du mod ({@code dungeon_chest_loot}, défaut
     * {@code arcadia_dungeon:default}), objets vanilla par une table vanilla ou une liste ; {@code style} : allure.
     */
    CHEST(false, FacingRule.HORIZONTAL,
            ParamSpec.id("loot_table"), items("items"),
            choice("style", "auto", "auto", "common", "rare", "epic", "legendary", "boss"),
            ParamSpec.id("loot")),
    /** Soigne les joueurs proches ; zone sûre : les mobs de partie en sont repoussés. */
    REST_POINT(false, FacingRule.NONE,
            number("radius", 1, 16, 4), number("heal", 0, 40, 2),
            seconds("interval_seconds", 0.25, ParamSpec.MAX_SECONDS, 2), bool("safe", true)),
    ARROW_TRAP(false, FacingRule.REQUIRED,
            choice("trigger", "cyclic", "cyclic", "linked"),
            seconds("interval_seconds", 0.25, ParamSpec.MAX_SECONDS, 2),
            number("damage", 0.5, 40, 4), number("speed", 0.5, 4, 1.6)),
    SPIKE_TRAP(true, FacingRule.NONE,
            choice("trigger", "step", "step", "cyclic", "linked"),
            number("damage", 0.5, 40, 6),
            seconds("delay_seconds", 0, 10, 0.5),
            seconds("interval_seconds", 0.25, ParamSpec.MAX_SECONDS, 3)),
    FIRE_JET(false, FacingRule.REQUIRED,
            choice("trigger", "cyclic", "cyclic", "linked"),
            seconds("duration_seconds", 0.25, 10, 1.5),
            seconds("interval_seconds", 0.25, ParamSpec.MAX_SECONDS, 4),
            integer("length", 1, 8, 3), number("damage", 0, 40, 2)),
    PIT(true, FacingRule.NONE,
            choice("trigger", "step", "step", "linked"),
            seconds("delay_seconds", 0, 10, 1),
            seconds("restore_seconds", 0, ParamSpec.MAX_SECONDS, 10)),
    HIDDEN_DOOR(true, FacingRule.NONE,
            seconds("layer_seconds", 0.05, 5, 0.25),
            seconds("close_after_seconds", 0, ParamSpec.MAX_SECONDS, 0),
            ParamSpec.id("sound")),
    LEVER(false, FacingRule.ANY),
    TRIGGER_ZONE(true, FacingRule.NONE,
            bool("once", true), seconds("cooldown_seconds", 0.25, ParamSpec.MAX_SECONDS, 2)),
    /**
     * Apparition d'ennemis (docs/EDITEUR.md) : une vague de {@code group} x {@code count} au déclenchement par défaut ;
     * entrées, vagues, flux continu, déclencheur, zone et échelle en paramètres facultatifs ({@link WavePlan}).
     */
    WAVE_TRIGGER(true, FacingRule.NONE,
            ParamSpec.id("group"), integer("count", 1, 20, 3),
            spawns("entries"),
            choice("mode", "immediate", WavePlan.Mode.ids()),
            choice("trigger", "linked", WavePlan.Start.ids()),
            integer("waves", 1, 10, 1),
            seconds("wave_delay_seconds", 0, 600, 0),
            integer("next_at_percent", 0, 100, 100),
            seconds("interval_seconds", 0.5, 60, 3),
            integer("max_alive", 1, 30, 6),
            seconds("duration_seconds", 0, ParamSpec.MAX_SECONDS, 0),
            integer("total", 0, 200, 0),
            number("radius", 0, 16, 0),
            number("per_player", 0, 1, 0),
            bool("depth_scaling", false)),
    /**
     * Piège magie et mécanique générique (docs/PIEGES.md) : type, déclencheur, télégraphe, recharge, liens vers
     * d'autres pièges ; un noyau qu'on peut frapper pour le désarmer.
     */
    TRAP(true, FacingRule.HORIZONTAL,
            choice("kind", "chain_snare", TrapKind.ids()),
            choice("trigger", "plate", TrapTrigger.ids()),
            seconds("telegraph_seconds", 0, 10, 0),
            seconds("arm_seconds", 0, 60, 0),
            seconds("cooldown_seconds", 0, ParamSpec.MAX_SECONDS, 0),
            bool("once", false),
            number("power", 0.25, 4, 1),
            integer("length", 1, 16, 4),
            number("radius", 1, 16, 4),
            seconds("offset_seconds", 0, 60, 0),
            seconds("chain_seconds", 0, 10, 0.5),
            bool("disarmable", true),
            choice("pool", "none", TrapPool.ids()),
            number("chance", 0.05, 1, 1)),
    /**
     * Fragment de récit à lire (stèle ou pupitre) : {@code fragment} nomme une entrée {@code dungeon_fragment} ; le
     * texte vient des données du serveur et n'est envoyé qu'au joueur qui l'a découvert (docs/CIMES.md).
     */
    FRAGMENT(false, FacingRule.HORIZONTAL,
            ParamSpec.id("fragment"), choice("style", "stele", "stele", "lectern")),
    /**
     * Décor rendu en volume par le client, sans bloc ni collision : grande chaîne et bannière pendues sous le point
     * ({@code length} blocs), braises et brume dans la zone, filon qui pulse sur la zone.
     */
    DECOR(true, FacingRule.HORIZONTAL,
            choice("kind", "chain", "chain", "banner", "embers", "mist", "vein"),
            integer("length", 1, 48, 6), number("scale", 0.5, 4, 1), integer("variant", 0, 7, 0)),
    /**
     * Éboulement de salle : annoncé (poussière, craquement, ombre au sol), des rochers tombent dans la zone puis des
     * gravats l'obstruent ; les joueurs les dégagent en les frappant et ils cèdent seuls après {@code clear_seconds}
     * (jamais de blocage définitif).
     */
    COLLAPSE(true, FacingRule.NONE,
            choice("trigger", "proximity", "proximity", "room", "linked", "cleared"),
            number("radius", 1, 16, 5),
            seconds("telegraph_seconds", 1.5, 10, 2.5),
            number("power", 0.25, 4, 1),
            integer("height", 1, 5, 3),
            integer("hits", 1, 20, 6),
            seconds("clear_seconds", 5, 120, 30),
            number("chance", 0.05, 1, 1));

    /** Ce que le champ {@code facing} accepte. */
    public enum FacingRule { NONE, HORIZONTAL, ANY, REQUIRED }

    /** Volume au-delà duquel une porte ou une fosse est une erreur de saisie. */
    public static final int MAX_MOVING_BLOCKS = 1024;

    private final boolean allowsBox;
    private final FacingRule facing;
    private final List<ParamSpec> params;

    MarkerType(boolean allowsBox, FacingRule facing, ParamSpec... params) {
        this.allowsBox = allowsBox;
        this.facing = facing;
        this.params = List.of(params);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Vrai si le marqueur peut couvrir une zone ({@code box}) en plus d'un point ({@code pos}). */
    public boolean allowsBox() {
        return allowsBox;
    }

    public FacingRule facing() {
        return facing;
    }

    public List<ParamSpec> params() {
        return params;
    }

    public ParamSpec param(String name) {
        for (ParamSpec spec : params) {
            if (spec.name().equals(name)) {
                return spec;
            }
        }
        return null;
    }

    public boolean isTrap() {
        return this == ARROW_TRAP || this == SPIKE_TRAP || this == FIRE_JET || this == PIT || this == TRAP;
    }

    /** Ce marqueur fait bouger des blocs : son volume est borné. */
    public boolean movesBlocks() {
        return this == HIDDEN_DOOR || this == PIT || this == COLLAPSE;
    }

    /** Les liens que ce type peut porter. */
    public boolean canLink(MarkerType target) {
        return switch (this) {
            case LEVER -> target == HIDDEN_DOOR || target == TRAP || target == WAVE_TRIGGER || target == COLLAPSE;
            case TRIGGER_ZONE -> target == HIDDEN_DOOR || target == WAVE_TRIGGER || target == COLLAPSE || target.isTrap();
            // Chaînage : un piège qui part déclenche ses liens (autres pièges, porte, vague).
            case TRAP -> target == TRAP || target == HIDDEN_DOOR || target == WAVE_TRIGGER;
            // Points d'apparition ; une autre vague : lancée quand tous les mobs de celle-ci sont morts.
            case WAVE_TRIGGER -> target == MOB_SPAWN || target == WAVE_TRIGGER;
            default -> false;
        };
    }

    /** Un levier ou une zone sans lien ne servirait à rien. */
    public boolean needsLinks() {
        return this == LEVER || this == TRIGGER_ZONE;
    }

    /** @return {@code null} si le nom est inconnu */
    static MarkerType parse(String value) {
        for (MarkerType type : values()) {
            if (type.id().equals(value)) {
                return type;
            }
        }
        return null;
    }
}
