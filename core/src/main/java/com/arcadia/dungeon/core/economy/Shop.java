package com.arcadia.dungeon.core.economy;

import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.generation.SeededRandom;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Pièces du marchand, tirées comme le butin mais d'une graine propre au joueur et à son nombre d'achats : ce que montre
 * l'écran est exactement ce que l'achat donne, et la vitrine change après chaque achat.
 */
public final class Shop {

    private Shop() {}

    public static long seed(UUID player, int purchases, int offer) {
        long who = player.getMostSignificantBits() * 31 + player.getLeastSignificantBits();
        return SeededRandom.stream(who ^ ((long) purchases << 20), "shop", offer).nextLong();
    }

    /**
     * La pièce de l'offre pour ce joueur, ou rien si l'offre ou son modèle est inconnu.
     *
     * @param classLevel niveau de la classe choisie (niveau d'objet)
     */
    public static Optional<GearPiece> piece(Economy economy, int offer, Function<String, Optional<GearBase>> bases,
                                            UUID player, int purchases, String classId, int classLevel) {
        ShopOffer entry = economy.offer(offer);
        if (entry == null) {
            return Optional.empty();
        }
        List<GearPiece> rolled = GearRoller.roll(Economy.table(entry), bases, seed(player, purchases, offer),
                classId, classLevel);
        return rolled.isEmpty() ? Optional.empty() : Optional.of(rolled.getFirst());
    }
}
