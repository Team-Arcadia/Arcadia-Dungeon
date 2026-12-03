package com.arcadia.dungeon.economy;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.economy.Shop;
import com.arcadia.dungeon.core.economy.ShopOffer;
import com.arcadia.dungeon.core.economy.Wallet;
import com.arcadia.dungeon.core.gear.GearBag;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.run.PlayerReward;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.net.ShopAction;
import com.arcadia.dungeon.net.ShopState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Économie du lieu central : rouages gagnés à la fin d'une partie (par joueur présent à la fin, selon l'issue et les
 * salles nettoyées), achat et vente auprès du marchand. Le serveur juge seul : distance au marchand, partie en cours,
 * offre et pièce, fonds, sac plein, vitrine à jour.
 */
public final class EconomyService implements RunListener {

    public static final ResourceLocation DEFAULT = ArcadiaDungeon.id("default");
    /** Distance au marchand pour commercer, en blocs. */
    public static final double MERCHANT_RANGE = 8;

    /** Réponse d'une demande ; {@link #message()} est traduit. */
    public enum Answer {
        OK, IN_RUN, TOO_FAR, FUNDS, FULL, UNKNOWN, WORN, NO_CLASS, STALE, INVALID;

        public boolean ok() {
            return this == OK;
        }

        public Component message() {
            return Component.translatable(ArcadiaDungeon.MOD_ID + ".shop.answer." + name().toLowerCase(Locale.ROOT));
        }
    }

    private final RunManager runs;
    private final DataRegistry<Economy> economies;
    private final DataRegistry<GearBase> bases;
    /** Rouages de la dernière partie, lus par l'écran de résultat. */
    private final Map<UUID, Integer> lastGain = new HashMap<>();

    public EconomyService(RunManager runs, DataRegistry<Economy> economies, DataRegistry<GearBase> bases) {
        this.runs = runs;
        this.economies = economies;
        this.bases = bases;
    }

    public Economy economy() {
        return economies.get(DEFAULT).orElse(Economy.NONE);
    }

    public DataRegistry<Economy> economies() {
        return economies;
    }

    // ---------------------------------------------------------------- gains

    @Override
    public void ended(RunInstance run, RunResult result) {
        MinecraftServer server = run.level().map(ServerLevel::getServer).orElseGet(ServerLifecycleHooks::getCurrentServer);
        if (server == null) {
            return;
        }
        int coins = economy().earned(result.outcome(), result.roomsCleared());
        WalletStore wallets = WalletStore.get(server);
        for (Map.Entry<UUID, PlayerReward> entry : result.rewards().entrySet()) {
            wallets.credit(entry.getKey(), coins);
            if (runs.player(entry.getKey()) != null) {
                // Absent : rien à afficher, l'écran de résultat ne lui sera pas envoyé.
                lastGain.put(entry.getKey(), coins);
            }
        }
        if (coins > 0) {
            ArcadiaDungeon.LOGGER.info("Rouages gagnés : donjon={} issue={} montant={} joueurs={}",
                    result.dungeonId(), result.outcome(), coins, result.rewards().size());
        }
    }

    /** Rouages gagnés à la dernière partie, puis oubliés. */
    public int takeGain(UUID player) {
        Integer gain = lastGain.remove(player);
        return gain == null ? 0 : gain;
    }

    public void forget(UUID player) {
        lastGain.remove(player);
    }

    public void clear() {
        lastGain.clear();
    }

    /** Gains de fin de partie pas encore montrés (diagnostic). */
    public int lastGainCount() {
        return lastGain.size();
    }

    // ---------------------------------------------------------------- boutique

    public ShopState state(ServerPlayer player, boolean open) {
        Wallet wallet = WalletStore.get(player.server).wallet(player.getUUID());
        Economy economy = economy();
        String classId = selectedClass(player);
        int level = level(player, classId);
        List<ShopState.Offer> offers = new ArrayList<>();
        for (int i = 0; i < economy.offers().size(); i++) {
            int index = i;
            piece(player, economy, index, wallet, classId, level)
                    .ifPresent(piece -> offers.add(new ShopState.Offer(index, piece, economy.offers().get(index).price())));
        }
        List<ShopState.Sale> sales = new ArrayList<>();
        GearStore.get(player.server).bag(player.getUUID()).pieces().stream().limit(GearBag.CAPACITY)
                .forEach(piece -> sales.add(new ShopState.Sale(piece.id(), economy.sellPrice(piece))));
        return new ShopState(wallet.balance(), wallet.purchases(), canTrade(player), open, offers, sales);
    }

    /** Applique une demande déjà limitée en fréquence ; {@link ShopAction#REQUEST} n'est pas traitée ici. */
    public Answer act(ServerPlayer player, ShopAction action) {
        return switch (action.action()) {
            case ShopAction.BUY -> buy(player, action.index(), action.stamp());
            case ShopAction.SELL -> sell(player, action.index());
            default -> Answer.INVALID;
        };
    }

    private Answer buy(ServerPlayer player, int index, int stamp) {
        Economy economy = economy();
        ShopOffer offer = economy.offer(index);
        if (offer == null) {
            return Answer.INVALID;
        }
        Answer place = where(player);
        if (place != Answer.OK) {
            return place;
        }
        WalletStore wallets = WalletStore.get(player.server);
        Wallet wallet = wallets.wallet(player.getUUID());
        if (wallet.purchases() != stamp) {
            return Answer.STALE;
        }
        String classId = selectedClass(player);
        Optional<GearPiece> piece = piece(player, economy, index, wallet, classId, level(player, classId));
        if (piece.isEmpty()) {
            return classId.isEmpty() ? Answer.NO_CLASS : Answer.UNKNOWN;
        }
        if (!wallet.canPay(offer.price())) {
            return Answer.FUNDS;
        }
        GearStore gear = GearStore.get(player.server);
        if (gear.bag(player.getUUID()).isFull()) {
            return Answer.FULL;
        }
        // Rien ne peut échouer entre l'ajout et le paiement : les deux arrivent dans le même tick.
        GearPiece added = gear.change(player.getUUID(), bag -> bag.add(piece.get())).orElseThrow();
        wallets.put(player.getUUID(), wallet.buy(offer.price()));
        ArcadiaDungeon.LOGGER.info("Achat : joueur={} offre={} pièce={} prix={}", player.getGameProfile().getName(),
                index, added.baseId(), offer.price());
        return Answer.OK;
    }

    private Answer sell(ServerPlayer player, int pieceId) {
        GearStore gear = GearStore.get(player.server);
        GearBag bag = gear.bag(player.getUUID());
        Optional<GearPiece> piece = bag.piece(pieceId);
        if (piece.isEmpty()) {
            return Answer.UNKNOWN;
        }
        Answer place = where(player);
        if (place != Answer.OK) {
            return place;
        }
        if (bag.isWorn(pieceId)) {
            return Answer.WORN;
        }
        int price = economy().sellPrice(piece.get());
        if (gear.change(player.getUUID(), b -> b.discard(pieceId)) != GearBag.Answer.OK) {
            return Answer.UNKNOWN;
        }
        WalletStore.get(player.server).credit(player.getUUID(), price);
        ArcadiaDungeon.LOGGER.info("Vente : joueur={} pièce={} prix={}", player.getGameProfile().getName(),
                piece.get().baseId(), price);
        return Answer.OK;
    }

    /** Hors partie et près d'un marchand. */
    private Answer where(ServerPlayer player) {
        if (runs.isInside(player)) {
            return Answer.IN_RUN;
        }
        return nearMerchant(player) ? Answer.OK : Answer.TOO_FAR;
    }

    public boolean canTrade(ServerPlayer player) {
        return where(player) == Answer.OK;
    }

    public static boolean nearMerchant(ServerPlayer player) {
        return !player.serverLevel().getEntitiesOfClass(SanctuaryNpc.class,
                player.getBoundingBox().inflate(MERCHANT_RANGE),
                npc -> npc.role() == NpcRole.MERCHANT && npc.isAlive() && !npc.isDummy()
                        && npc.distanceToSqr(player) <= MERCHANT_RANGE * MERCHANT_RANGE).isEmpty();
    }

    private Optional<GearPiece> piece(ServerPlayer player, Economy economy, int index, Wallet wallet, String classId,
                                      int level) {
        ShopOffer offer = economy.offer(index);
        boolean bound = offer != null && bases.get(offer.gear()).map(GearBase::classBound).orElse(false);
        if (bound && classId.isEmpty()) {
            return Optional.empty();
        }
        return Shop.piece(economy, index, bases::get, player.getUUID(), wallet.purchases(), classId, level);
    }

    private static String selectedClass(ServerPlayer player) {
        return ProfileStore.get(player.server).get(player.getUUID()).selected().orElse("");
    }

    private static int level(ServerPlayer player, String classId) {
        PlayerProgress progress = ProfileStore.get(player.server).get(player.getUUID());
        return classId.isEmpty() ? 1 : progress.level(classId);
    }
}
