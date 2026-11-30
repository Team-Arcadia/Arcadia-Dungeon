package com.arcadia.dungeon.gear;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.GearBag;
import com.arcadia.dungeon.core.gear.GearBonuses;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.net.GearAction;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Demandes du joueur sur son équipement de donjon (porter, retirer, jeter) et bonus portés. L'équipement ne change
 * pas en donjon : les bonus sont pris à l'entrée et retirés à la sortie.
 */
public final class GearService {

    /** Réponse d'une demande ; {@link #message()} est traduit. */
    public enum Answer {
        OK, UNKNOWN, WORN, FULL, IN_RUN, INVALID;

        public boolean ok() {
            return this == OK;
        }

        public Component message() {
            return Component.translatable(ArcadiaDungeon.MOD_ID + ".gear.answer."
                    + name().toLowerCase(java.util.Locale.ROOT));
        }

        static Answer of(GearBag.Answer answer) {
            return switch (answer) {
                case OK -> OK;
                case UNKNOWN -> UNKNOWN;
                case WORN -> WORN;
                case FULL -> FULL;
            };
        }
    }

    private final RunManager runs;

    public GearService(RunManager runs) {
        this.runs = runs;
    }

    /** Bonus des pièces portées qui servent à cette classe. */
    public GearBonuses bonuses(ServerPlayer player, String classId) {
        return GearStore.get(player.server).bag(player.getUUID()).bonuses(classId);
    }

    public GearState state(ServerPlayer player) {
        String classId = ProfileStore.get(player.server).get(player.getUUID()).selected().orElse("");
        return GearState.of(GearStore.get(player.server).bag(player.getUUID()), classId, !runs.isInside(player));
    }

    /** Applique une demande déjà limitée en fréquence ; {@link GearAction#REQUEST} n'est pas traitée ici. */
    public Answer act(ServerPlayer player, GearAction action) {
        GearStore store = GearStore.get(player.server);
        return switch (action.action()) {
            case GearAction.SEEN -> {
                if (store.bag(player.getUUID()).pieces().stream().anyMatch(piece -> piece.fresh())) {
                    store.change(player.getUUID(), GearBag::markSeen);
                }
                yield Answer.OK;
            }
            case GearAction.EQUIP, GearAction.UNEQUIP, GearAction.DISCARD -> {
                if (runs.isInside(player)) {
                    yield Answer.IN_RUN;
                }
                if (action.action() == GearAction.UNEQUIP) {
                    GearSlot slot = GearSlot.byOrdinal(action.slot());
                    yield slot == null ? Answer.INVALID
                            : Answer.of(store.change(player.getUUID(), bag -> bag.unequip(slot)));
                }
                if (store.bag(player.getUUID()).piece(action.piece()).isEmpty()) {
                    yield Answer.UNKNOWN;
                }
                yield Answer.of(store.change(player.getUUID(), bag -> action.action() == GearAction.EQUIP
                        ? bag.equip(action.piece()) : bag.discard(action.piece())));
            }
            default -> Answer.INVALID;
        };
    }
}
