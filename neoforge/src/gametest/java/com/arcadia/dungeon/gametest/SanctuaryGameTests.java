package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.economy.ShopOffer;
import com.arcadia.dungeon.core.economy.Wallet;
import com.arcadia.dungeon.core.gear.GearBag;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.economy.EconomyService;
import com.arcadia.dungeon.economy.EconomyService.Answer;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.NetServer;
import com.arcadia.dungeon.net.NetServer.NetAnswer;
import com.arcadia.dungeon.net.RunResultPayload;
import com.arcadia.dungeon.net.ShopAction;
import com.arcadia.dungeon.net.ShopState;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sanctuary.SanctuaryService;
import com.arcadia.dungeon.sanctuary.SanctuaryStore;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lieu central : structure et personnages posés, chaque personnage ouvre le bon écran (payload), personnages
 * invulnérables et immobiles, achat et vente jugés par le serveur (distance, partie, fonds, sac, vitrine à jour), rouages
 * gagnés en fin de partie et gardés avec le monde, retour au lieu central en fin de partie.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SanctuaryGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 280 * InstanceSlots.SPACING);
    private static final BlockPos HALL = new BlockPos(1_000_000, 90, -1_000_000);
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------- personnages

    /** Chaque personnage ouvre l'écran de son rôle chez le joueur ; un salut part aux joueurs proches. */
    @GameTest(template = "empty", batch = "sanctuary")
    public static void npcsOpenTheirScreen(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, true);
        SanctuaryNpc master = npc(helper, NpcRole.DUNGEON_MASTER, 2);
        SanctuaryNpc mentor = npc(helper, NpcRole.CLASS_MASTER, 3);
        SanctuaryNpc merchant = npc(helper, NpcRole.MERCHANT, 4);
        // Clic baissé : l'écran du rôle directement, sans dialogue (DialogueGameTests pour le dialogue).
        player.setShiftKeyDown(true);
        helper.startSequence()
                .thenExecute(() -> {
                    player.interactOn(master, InteractionHand.MAIN_HAND);
                    HubState hub = last(player, HubState.class);
                    helper.assertTrue(hub != null && hub.open() == HubState.OPEN_DUNGEONS,
                            "le maître des donjons n'ouvre pas l'onglet Donjons : " + (hub == null ? null : hub.open()));
                    SkillFx fx = last(player, SkillFx.class);
                    helper.assertTrue(fx != null && fx.effectId().equals(SanctuaryService.GREET_FX)
                            && fx.phase() == NpcRole.DUNGEON_MASTER.ordinal(), "salut absent");
                    // Deux clics dans la même fenêtre : le second est ignoré.
                    helper.assertFalse(ArcadiaDungeon.sanctuary().interact(player, master), "clics non limités");
                })
                .thenIdle(SanctuaryService.INTERACT_INTERVAL + 1)
                .thenExecute(() -> {
                    player.interactOn(mentor, InteractionHand.MAIN_HAND);
                    HubState hub = last(player, HubState.class);
                    helper.assertTrue(hub != null && hub.open() == HubState.OPEN_CLASSES,
                            "le maître des classes n'ouvre pas l'onglet Classes");
                })
                .thenIdle(SanctuaryService.INTERACT_INTERVAL + 1)
                .thenExecute(() -> {
                    SENT.remove(player.getUUID());
                    player.interactOn(merchant, InteractionHand.MAIN_HAND);
                    ShopState shop = last(player, ShopState.class);
                    helper.assertTrue(shop != null && shop.open() && shop.trading(), "le marchand n'ouvre pas sa boutique");
                    helper.assertTrue(shop.offers().size() == ArcadiaDungeon.economy().economy().offers().size(),
                            "vitrine incomplète : " + shop.offers().size());
                    helper.assertTrue(last(player, HubState.class) == null, "le marchand ouvre le hub");
                    helper.assertTrue(last(player, com.arcadia.dungeon.net.GearState.class) != null,
                            "sac non envoyé avec la boutique");
                })
                .thenSucceed();
    }

    /** Invulnérables (sauf /kill), immobiles, gardés avec le monde. */
    @GameTest(template = "empty", batch = "sanctuary")
    public static void npcsCannotBeHurtNorMoved(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, true);
        SanctuaryNpc npc = npc(helper, NpcRole.MERCHANT, 2);
        double x = npc.getX();
        double z = npc.getZ();
        helper.assertFalse(npc.hurt(npc.damageSources().playerAttack(player), 50), "blessé par un joueur");
        helper.assertFalse(npc.hurt(npc.damageSources().lava(), 50), "blessé par la lave");
        npc.push(player);
        npc.knockback(5, 1, 0);
        helper.assertTrue(npc.getHealth() == npc.getMaxHealth(), "vie perdue");
        helper.assertTrue(npc.isPersistenceRequired() && !npc.removeWhenFarAway(1000), "personnage non persistant");
        helper.assertFalse(npc.isPushable() || npc.canUsePortal(false), "poussable ou passe les portails");
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(Math.abs(npc.getX() - x) < 0.01 && Math.abs(npc.getZ() - z) < 0.01, "personnage déplacé");
            helper.assertTrue(npc.hurt(npc.damageSources().genericKill(), Float.MAX_VALUE) || npc.isDeadOrDying(),
                    "/kill sans effet");
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- marchand

    /** Achat : près du marchand, hors partie, vitrine à jour, fonds suffisants, sac non plein ; la pièce est celle vue. */
    @GameTest(template = "empty", batch = "sanctuary")
    public static void buyingIsJudgedByTheServer(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, true);
        npc(helper, NpcRole.MERCHANT, 2);
        EconomyService economy = ArcadiaDungeon.economy();
        Economy rules = economy.economy();
        int index = 1;
        ShopOffer offer = rules.offer(index);
        helper.assertTrue(offer != null, "offre 1 absente");
        WalletStore wallets = WalletStore.get(player.server);
        ShopState before = economy.state(player, false);
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.BUY, index, 0)) == Answer.FUNDS,
                "achat sans rouages");
        wallets.credit(player.getUUID(), offer.price() * 2 + 5);
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.BUY, index, 7)) == Answer.STALE,
                "vitrine périmée acceptée");
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.BUY, 99, 0)) == Answer.INVALID,
                "offre inconnue acceptée");
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.BUY, index, 0)) == Answer.OK, "achat refusé");
        GearBag bag = GearStore.get(player.server).bag(player.getUUID());
        GearPiece expected = before.offers().stream().filter(o -> o.index() == index).findFirst().orElseThrow().piece();
        helper.assertTrue(bag.pieces().size() == 1 && bag.pieces().getFirst().withId(0).equals(expected.withId(0)),
                "pièce achetée différente de la vitrine : " + bag.pieces());
        Wallet wallet = wallets.wallet(player.getUUID());
        helper.assertTrue(wallet.balance() == offer.price() + 5 && wallet.purchases() == 1, "paiement faux : " + wallet);
        ShopState after = economy.state(player, false);
        helper.assertTrue(after.stamp() == 1 && !after.offers().equals(before.offers()), "vitrine inchangée");
        // Loin du marchand : vers le haut, loin aussi des marchands des tests voisins du lot (posés au sol).
        player.moveTo(player.getX(), player.getY() + 40, player.getZ());
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.BUY, index, 1)) == Answer.TOO_FAR,
                "achat à distance");
        helper.assertFalse(economy.state(player, false).trading(), "commerce ouvert à distance");
        player.moveTo(player.getX(), player.getY() - 40, player.getZ());
        // Sac plein.
        GearStore.get(player.server).change(player.getUUID(), b -> {
            while (!b.isFull()) {
                b.add(ring());
            }
            return null;
        });
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.BUY, 2, 1)) == Answer.FULL, "sac plein ignoré");
        helper.assertTrue(wallets.wallet(player.getUUID()).balance() == offer.price() + 5, "payé sans pièce");
        // Arme de classe sans classe choisie.
        ServerPlayer classless = player(helper, runs, false);
        wallets.credit(classless.getUUID(), 1000);
        int weapon = weaponOffer(rules);
        helper.assertTrue(economy.act(classless, new ShopAction(ShopAction.BUY, weapon, 0)) == Answer.NO_CLASS,
                "arme de classe sans classe");
        helper.succeed();
    }

    /** Vente : la pièce sort du sac, le prix de rachat entre dans la bourse ; une pièce portée ne se vend pas. */
    @GameTest(template = "empty", batch = "sanctuary")
    public static void sellingIsJudgedByTheServer(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, true);
        npc(helper, NpcRole.MERCHANT, 2);
        EconomyService economy = ArcadiaDungeon.economy();
        GearStore gear = GearStore.get(player.server);
        GearPiece worn = gear.change(player.getUUID(), bag -> {
            GearPiece added = bag.add(ring()).orElseThrow();
            bag.equip(added.id());
            return added;
        });
        GearPiece spare = gear.change(player.getUUID(), bag -> bag.add(ring()).orElseThrow());
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.SELL, worn.id(), 0)) == Answer.WORN,
                "pièce portée vendue");
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.SELL, 4242, 0)) == Answer.UNKNOWN,
                "pièce inconnue vendue");
        int price = economy.economy().sellPrice(spare);
        helper.assertTrue(economy.state(player, false).sellPrice(spare.id()) == price, "prix de rachat absent");
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.SELL, spare.id(), 0)) == Answer.OK,
                "vente refusée");
        helper.assertTrue(gear.bag(player.getUUID()).piece(spare.id()).isEmpty(), "pièce vendue encore au sac");
        helper.assertTrue(WalletStore.get(player.server).wallet(player.getUUID()).balance() == price, "rachat non payé");
        helper.assertTrue(economy.act(player, new ShopAction(ShopAction.SELL, spare.id(), 0)) == Answer.UNKNOWN,
                "pièce vendue deux fois");
        helper.succeed();
    }

    /** Demandes au marchand sur le réseau : limitées, codes vérifiés, refusées en partie ; payloads bornés. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "sanctuary")
    public static void shopRequestsAreValidated(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, true);
        npc(helper, NpcRole.MERCHANT, 2);
        NetServer net = ArcadiaDungeon.net();
        WalletStore.get(player.server).credit(player.getUUID(), 500);
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(net.onShopAction(player, ShopAction.request()) == NetAnswer.ACCEPTED,
                            "demande d'état refusée");
                    helper.assertTrue(net.onShopAction(player, ShopAction.request()) == NetAnswer.RATE_LIMITED,
                            "limite ignorée");
                })
                .thenIdle(NetServer.SHOP_ACTION_INTERVAL + 1)
                .thenExecute(() -> helper.assertTrue(net.onShopAction(player, new ShopAction(42, 0, 0))
                        == NetAnswer.INVALID, "action inconnue acceptée"))
                .thenIdle(NetServer.SHOP_ACTION_INTERVAL + 1)
                .thenExecute(() -> {
                    helper.assertTrue(net.onShopAction(player, new ShopAction(ShopAction.BUY, 0, 0))
                            == NetAnswer.ACCEPTED, "achat valide refusé");
                    SkillFx fx = last(player, SkillFx.class);
                    helper.assertTrue(fx != null && fx.effectId().equals(NetServer.TRADE_FX), "effet d'achat absent");
                    helper.assertTrue(runs.create(player, DUNGEON, 3).ok() && runs.start(player).ok(), "lancement refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenIdle(NetServer.SHOP_ACTION_INTERVAL + 1)
                .thenExecute(() -> {
                    helper.assertTrue(ArcadiaDungeon.economy().act(player, new ShopAction(ShopAction.BUY, 0, 1))
                            == Answer.IN_RUN, "achat en partie");
                    SanctuaryNpc near = npc(helper, NpcRole.DUNGEON_MASTER, 3);
                    helper.assertFalse(ArcadiaDungeon.sanctuary().interact(player, near), "personnage actif en partie");
                    runs.stop(player.getUUID());
                    // Bornes au décodage.
                    helper.assertTrue(throwsOnDecode(() -> ShopState.CODEC.decode(buffer(Economy.MAX_BALANCE + 1))),
                            "bourse hors bornes acceptée");
                    ShopState state = ArcadiaDungeon.economy().state(player, true);
                    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                    ShopState.CODEC.encode(buf, state);
                    helper.assertTrue(ShopState.CODEC.decode(buf).equals(state), "aller-retour de la boutique");
                    helper.assertTrue(throwsOnConstruct(() -> new HubState("", List.of(), List.of(), List.of(), -1, 9, 0)),
                            "onglet inconnu accepté");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- rouages et retour

    /**
     * Partie lancée depuis le lieu central, gagnée : rouages crédités selon l'issue et les salles, montrés à l'écran
     * de résultat, gardés avec le monde ; le joueur revient à l'arrivée du lieu central.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "sanctuary")
    public static void victoryFromSanctuaryPaysAndReturnsThere(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs, true);
        ServerLevel level = helper.getLevel();
        SanctuaryService sanctuary = ArcadiaDungeon.sanctuary();
        // Le lieu est loin de tout joueur : ses tronçons sont gardés chargés pendant le test.
        forceChunks(level, true);
        helper.assertTrue(sanctuary.place(level, HALL).ok(), "pose refusée");
        helper.assertTrue(sanctuary.place(level, HALL).ok(), "seconde pose refusée");
        com.arcadia.dungeon.world.WorldWork.finishNowForTest();
        SanctuaryStore.Site site = SanctuaryStore.get(level.getServer()).site();
        helper.assertTrue(site != null && site.dimension() == level.dimension(), "lieu non enregistré");
        BlockPos arrival = BlockPos.containing(site.x(), site.y(), site.z());
        helper.assertTrue(level.getBlockState(arrival).isAir() && level.getBlockState(arrival.above()).isAir()
                && !level.getBlockState(arrival.below()).isAir(), "arrivée encombrée ou sans sol");
        // Hors du lieu : rien ne change ; dedans : l'arrivée.
        CompoundTag outside = snapshotAt(level, HALL.getX() - 50, HALL.getY(), HALL.getZ());
        SanctuaryStore.redirect(player, outside);
        helper.assertTrue(outside.getDouble("x") == HALL.getX() - 50, "position hors du lieu redirigée");
        WalletStore wallets = WalletStore.get(player.server);
        int balance = wallets.wallet(player.getUUID()).balance();
        AtomicReference<Integer> rooms = new AtomicReference<>();
        AtomicReference<List<SanctuaryNpc>> placed = new AtomicReference<>(List.of());
        helper.startSequence()
                // Les personnages de la première pose se retirent d'eux-mêmes : trois restent, un par rôle.
                // Chargement des entités des tronçons forcés, retrait des personnages de la première pose.
                .thenIdle(70)
                .thenExecute(() -> {
                    long stamp = SanctuaryStore.get(level.getServer()).stamp();
                    // Restes à la main d'anciens lancements des tests (monde de test gardé) : retirés.
                    level.getEntitiesOfClass(SanctuaryNpc.class, AABB.of(site.bounds()), n -> n.stamp() == 0)
                            .forEach(SanctuaryNpc::discard);
                    List<SanctuaryNpc> npcs = level.getEntitiesOfClass(SanctuaryNpc.class, AABB.of(site.bounds()),
                            n -> n.isAlive());
                    placed.set(npcs);
                    helper.assertTrue(npcs.size() == NpcRole.values().length
                            && npcs.stream().allMatch(n -> n.stamp() == stamp)
                            && npcs.stream().map(SanctuaryNpc::role).distinct().count() == NpcRole.values().length,
                            "personnages posés : " + npcs.size() + " poses " + npcs.stream().map(n -> n.stamp() + ":" + n.tickCount).toList() + " pose en cours " + stamp);
                })
                .thenIdle(25)
                .thenExecute(() -> {
                    List<SanctuaryNpc> npcs = placed.get();
                    helper.assertTrue(npcs.stream().allMatch(SanctuaryNpc::isAlive), "personnage retiré à tort");
                    // Le joueur se tient près du marchand, dans le lieu.
                    SanctuaryNpc merchant = npcs.stream().filter(n -> n.role() == NpcRole.MERCHANT).findFirst()
                            .orElseThrow();
                    player.moveTo(merchant.getX() + 2, merchant.getY(), merchant.getZ(), 0, 0);
                    helper.assertTrue(runs.create(player, DUNGEON, 11).ok() && runs.start(player).ok(),
                            "lancement refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    rooms.set(runs.runOf(player.getUUID()).orElseThrow().run().roomsCleared());
                    helper.assertTrue(runs.forceVictory(player.getUUID()), "victoire refusée");
                })
                .thenExecute(() -> {
                    int earned = ArcadiaDungeon.economy().economy().earned(Outcome.VICTORY, rooms.get());
                    helper.assertTrue(earned > 0, "aucun rouage prévu pour une victoire");
                    helper.assertTrue(wallets.wallet(player.getUUID()).balance() == balance + earned,
                            "rouages non crédités : " + wallets.wallet(player.getUUID()));
                    RunResultPayload result = last(player, RunResultPayload.class);
                    helper.assertTrue(result != null && result.coins() == earned, "rouages absents du résultat");
                    helper.assertTrue(player.distanceToSqr(site.x(), site.y(), site.z()) < 0.01,
                            "pas de retour à l'arrivée : " + player.position());
                    // Gardés avec le monde : aller-retour NBT de la bourse et du lieu.
                    CompoundTag saved = wallets.save(new CompoundTag(), level.registryAccess());
                    helper.assertTrue(WalletStore.load(saved, level.registryAccess()).wallet(player.getUUID())
                            .equals(wallets.wallet(player.getUUID())), "bourse perdue à la sauvegarde");
                    CompoundTag place = SanctuaryStore.get(level.getServer()).save(new CompoundTag(),
                            level.registryAccess());
                    helper.assertTrue(SanctuaryStore.load(place, level.registryAccess()).site().equals(site),
                            "lieu perdu à la sauvegarde");
                    helper.assertTrue(wallets.isDirty(), "bourse non marquée à sauvegarder");
                    placed.get().forEach(SanctuaryNpc::discard);
                    SanctuaryStore.get(level.getServer()).set(null);
                    forceChunks(level, false);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        return runs;
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs, boolean withClass) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_s" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        if (withClass) {
            helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
        }
        return player;
    }

    private static SanctuaryNpc npc(GameTestHelper helper, NpcRole role, int x) {
        SanctuaryNpc npc = ModEntities.npc(role).create(helper.getLevel());
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, 2));
        npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        helper.assertTrue(helper.getLevel().addFreshEntity(npc), "personnage refusé par le monde");
        return npc;
    }

    private static void forceChunks(ServerLevel level, boolean forced) {
        for (int cx = HALL.getX() >> 4; cx <= (HALL.getX() + 40) >> 4; cx++) {
            for (int cz = HALL.getZ() >> 4; cz <= (HALL.getZ() + 40) >> 4; cz++) {
                level.setChunkForced(cx, cz, forced);
            }
        }
    }

    private static GearPiece ring() {
        return new GearPiece(0, "arcadia_dungeon:focus_ring", "arcadia_dungeon.gear.focus_ring", GearSlot.RING, "",
                Rarity.UNCOMMON, 4, List.of(new StatRoll(GearStat.ENERGY, 6), new StatRoll(GearStat.CRIT, 3)), null, 0,
                false);
    }

    private static int weaponOffer(Economy rules) {
        for (int i = 0; i < rules.offers().size(); i++) {
            if (rules.offers().get(i).gear().equals("arcadia_dungeon:class_weapon")) {
                return i;
            }
        }
        throw new IllegalStateException("aucune arme de classe en vitrine");
    }

    private static CompoundTag snapshotAt(ServerLevel level, double x, double y, double z) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", level.dimension().location().toString());
        tag.putDouble("x", x);
        tag.putDouble("y", y);
        tag.putDouble("z", z);
        return tag;
    }

    private static FriendlyByteBuf buffer(int balance) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(balance);
        buf.writeVarInt(0);
        buf.writeBoolean(true);
        buf.writeBoolean(false);
        buf.writeVarInt(0);
        buf.writeVarInt(0);
        return buf;
    }

    private static <T> T last(ServerPlayer player, Class<T> type) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (type.isInstance(sent.get(i))) {
                return type.cast(sent.get(i));
            }
        }
        return null;
    }

    private static boolean throwsOnDecode(Runnable decode) {
        try {
            decode.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static boolean throwsOnConstruct(Runnable build) {
        return throwsOnDecode(build);
    }
}
