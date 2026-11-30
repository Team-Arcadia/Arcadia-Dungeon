package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.SanctuaryFx;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.client.shop.MerchantScreen;
import com.arcadia.dungeon.core.economy.Wallet;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.GearSpecial;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.sanctuary.SanctuaryLayout;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.net.ShopAction;
import com.arcadia.dungeon.net.ShopState;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sanctuary.SanctuaryStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Lieu central en captures : salle vue de l'entrée et d'en haut, chacun des trois personnages de face (nom, modèle,
 * lueurs), le salut (effet {@code npc_greet}), puis les écrans ouverts par les personnages : onglet Donjons, onglet
 * Classes, boutique du marchand (vitrine, pièce choisie, achat payé par le vrai réseau, vente). La bourse, le sac et le
 * lieu sont rendus tels qu'ils étaient. Filtre : {@code -Pselftest=sanctuary}.
 */
final class SanctuaryScenario {

    private static final int FEET_X = -80;
    private static final int FEET_Z = -40;
    private static final int COINS = 420;

    private static BlockPos origin;
    private static SanctuaryLayout layout;
    private static Wallet savedWallet;
    private static final Set<Integer> SAVED_PIECES = new HashSet<>();
    private static int balanceBeforeBuy;

    private SanctuaryScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("sanctuary");
        s.act("lieu central posé, de jour, bourse garnie, spectateur", () -> {
                    Scenarios.cmd("time set 6000");
                    Scenarios.cmd("weather clear");
                    onPlayer(SanctuaryScenario::prepare);
                })
                .check("lieu posé", () -> origin != null ? null : "pose refusée")
                .act("à l'entrée, interface masquée", () -> {
                    Scenarios.mc().options.hideGui = true;
                    SanctuaryLayout.Point a = layout.arrival();
                    at(a.x(), a.y() + 0.1, a.z() - 0.5, 180, 4);
                })
                .waitTicks(80)
                .check("personnages chargés côté client", () -> {
                    int n = Scenarios.mc().level.getEntitiesOfClass(SanctuaryNpc.class, around()).size();
                    return n == NpcRole.values().length ? null : "personnages vus : " + n;
                })
                .shot("lieu-entree")
                .act("vue haute au-dessus de l'entrée", () -> look(origin.getX() + 16.5, origin.getY() + 6.0,
                        origin.getZ() + 25.5, origin.getX() + 16.5, origin.getY() + 1.0, origin.getZ() + 6.5))
                .waitTicks(20)
                .shot("lieu-vue")
                .act("interface rendue (noms)", () -> Scenarios.mc().options.hideGui = false)
                .then(sc -> face(sc, NpcRole.DUNGEON_MASTER, "lieu-maitre-donjons"))
                .act("salut du maître des donjons", () -> greet(NpcRole.DUNGEON_MASTER, 9))
                .waitTicks(1)
                .check("salut actif", () -> FxEngine.activeCount() >= 1 ? null : "aucun effet")
                .shot("lieu-salut")
                .then(sc -> face(sc, NpcRole.CLASS_MASTER, "lieu-maitre-classes"))
                .act("salut du maître des classes", () -> greet(NpcRole.CLASS_MASTER, 10))
                .waitTicks(1)
                .shot("lieu-salut-classes")
                .then(sc -> face(sc, NpcRole.MERCHANT, "lieu-marchand"))
                // Les écrans : ouverts par le serveur, comme au clic baissé sur le personnage (dialogues : DialogueScenario).
                .act("parler au maître des donjons", () -> interact(NpcRole.DUNGEON_MASTER))
                .until("onglet Donjons ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.DUNGEONS)
                .waitTicks(20)
                .shot("lieu-ecran-donjons")
                .act("fermer", () -> Scenarios.mc().setScreen(null))
                .waitTicks(12)
                .act("parler au maître des classes", () -> interact(NpcRole.CLASS_MASTER))
                .until("onglet Classes ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.CLASSES)
                .waitTicks(20)
                .shot("lieu-ecran-classes")
                .act("fermer", () -> Scenarios.mc().setScreen(null))
                .waitTicks(12)
                .act("parler au marchand", () -> interact(NpcRole.MERCHANT))
                .until("boutique ouverte", 100, () -> Scenarios.mc().screen instanceof MerchantScreen
                        && ClientState.INSTANCE.shop() != null && ClientState.INSTANCE.gear() != null)
                .waitTicks(30)
                .check("vitrine et bourse", () -> {
                    ShopState shop = ClientState.INSTANCE.shop();
                    return shop.trading() && shop.balance() >= COINS && shop.offers().size() >= 4 ? null
                            : "commerce " + shop.trading() + ", rouages " + shop.balance() + ", offres "
                            + shop.offers().size();
                })
                .shot("lieu-boutique")
                .act("offre rare choisie", () -> merchant(m -> m.selectOffer(5)))
                .waitTicks(10)
                .shot("lieu-boutique-offre")
                .act("achat par le réseau", () -> {
                    ShopState shop = ClientState.INSTANCE.shop();
                    balanceBeforeBuy = shop.balance();
                    PacketDistributor.sendToServer(new ShopAction(ShopAction.BUY, 5, shop.stamp()));
                })
                .until("achat payé", 100, () -> ClientState.INSTANCE.shop().balance() < balanceBeforeBuy)
                .waitTicks(15)
                .shot("lieu-boutique-achat")
                .act("pièce du sac choisie pour la vente", () -> merchant(m -> {
                    GearPiece piece = ClientState.INSTANCE.gear().pieces().stream()
                            .filter(p -> !ClientState.INSTANCE.gear().isWorn(p.id()))
                            .max(java.util.Comparator.comparingInt(p -> p.rarity().ordinal())).orElse(null);
                    if (piece != null) {
                        m.selectPiece(piece.id());
                    }
                }))
                .waitTicks(10)
                .shot("lieu-boutique-vente")
                .act("effets d'échange (achat, vente) hors écran", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.hideGui = true;
                    var p = Scenarios.mc().player;
                    var level = Scenarios.mc().level;
                    double fx = p.getX() + -Mth.sin(p.getYRot() * Mth.DEG_TO_RAD) * 2.2;
                    double fz = p.getZ() + Mth.cos(p.getYRot() * Mth.DEG_TO_RAD) * 2.2;
                    FxEngine.receive(new SkillFx(SanctuaryFx.TRADE, 0, fx - 0.8, p.getY() - 1.5, fz, 0, 5L, null,
                            level.getGameTime() - 6));
                    FxEngine.receive(new SkillFx(SanctuaryFx.TRADE, 1, fx + 0.8, p.getY() - 1.5, fz, 0, 6L, null,
                            level.getGameTime() - 4));
                })
                .waitTicks(1)
                .shot("lieu-echange")
                .act("retour : bourse, sac et lieu rendus, créatif, interface", () -> {
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.mc().setScreen(null);
                    onPlayer(SanctuaryScenario::restore);
                }).always();
        return s;
    }

    /** Pose le lieu sur le sol à l'écart des autres scénarios ; bourse et sac gardés pour les rendre. */
    private static void prepare(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        layout = ArcadiaDungeon.sanctuary().layout().orElseThrow();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FEET_X, FEET_Z);
        BlockPos at = ArcadiaDungeon.sanctuary().originFor(new BlockPos(FEET_X, y, FEET_Z)).orElseThrow();
        origin = ArcadiaDungeon.sanctuary().place(level, at).ok() ? at : null;
        WalletStore wallets = WalletStore.get(player.server);
        savedWallet = wallets.wallet(player.getUUID());
        wallets.put(player.getUUID(), new Wallet(COINS, savedWallet.purchases()));
        GearStore gear = GearStore.get(player.server);
        SAVED_PIECES.clear();
        gear.bag(player.getUUID()).pieces().forEach(p -> SAVED_PIECES.add(p.id()));
        // De quoi vendre : deux pièces neuves.
        gear.change(player.getUUID(), bag -> {
            bag.add(new GearPiece(0, "arcadia_dungeon:cog_talisman", "arcadia_dungeon.gear.cog_talisman",
                    GearSlot.CHARM, "", Rarity.EPIC, 9, List.of(new StatRoll(GearStat.COOLDOWN, 9),
                    new StatRoll(GearStat.ENERGY, 12), new StatRoll(GearStat.HEALTH, 8)), GearSpecial.values()[0],
                    GearSpecial.values()[0].value(Rarity.EPIC), true));
            bag.add(new GearPiece(0, "arcadia_dungeon:focus_ring", "arcadia_dungeon.gear.focus_ring", GearSlot.RING,
                    "", Rarity.UNCOMMON, 6, List.of(new StatRoll(GearStat.CRIT, 4), new StatRoll(GearStat.ENERGY, 7)),
                    null, 0, true));
            return null;
        });
        player.setGameMode(GameType.SPECTATOR);
    }

    private static void restore(ServerPlayer player) {
        WalletStore.get(player.server).put(player.getUUID(), savedWallet == null ? Wallet.EMPTY : savedWallet);
        GearStore gear = GearStore.get(player.server);
        for (GearPiece piece : List.copyOf(gear.bag(player.getUUID()).pieces())) {
            if (!SAVED_PIECES.contains(piece.id())) {
                gear.change(player.getUUID(), bag -> bag.discard(piece.id()));
            }
        }
        SanctuaryStore.Site site = SanctuaryStore.get(player.server).site();
        if (site != null) {
            player.serverLevel().getEntitiesOfClass(SanctuaryNpc.class, AABB.of(site.bounds()).inflate(2))
                    .forEach(SanctuaryNpc::discard);
            SanctuaryStore.get(player.server).set(null);
        }
        ArcadiaDungeon.net().sendGear(player);
        player.setGameMode(GameType.CREATIVE);
        BlockPos spawn = player.serverLevel().getSharedSpawnPos();
        player.teleportTo(player.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
    }

    /** Caméra à trois blocs devant le personnage, à hauteur des yeux, tournée vers lui. */
    private static void face(Scenario s, NpcRole role, String shot) {
        s.act("face à " + role.id(), () -> {
                    SanctuaryLayout.Point p = point(role);
                    double fx = -Mth.sin(p.yaw() * Mth.DEG_TO_RAD);
                    double fz = Mth.cos(p.yaw() * Mth.DEG_TO_RAD);
                    double x = origin.getX() + p.x();
                    double y = origin.getY() + p.y();
                    double z = origin.getZ() + p.z();
                    look(x + fx * 3.4 + fz * 0.6, y + 0.3, z + fz * 3.4 - fx * 0.6, x, y + 1.3, z);
                })
                .waitTicks(25)
                .shot(shot);
    }

    private static SanctuaryLayout.Point point(NpcRole role) {
        return layout.npcs().stream().filter(n -> n.role() == role).findFirst().orElseThrow().at();
    }

    private static void greet(NpcRole role, long seed) {
        SanctuaryLayout.Point p = point(role);
        var level = Scenarios.mc().level;
        FxEngine.receive(new SkillFx(SanctuaryFx.GREET, role.ordinal(), origin.getX() + p.x(), origin.getY() + p.y(),
                origin.getZ() + p.z(), p.yaw(), seed, null, level.getGameTime() - 9));
        for (SanctuaryNpc npc : level.getEntitiesOfClass(SanctuaryNpc.class, around())) {
            if (npc.role() == role) {
                npc.handleEntityEvent(SanctuaryNpc.GREET);
            }
        }
    }

    private static void interact(NpcRole role) {
        onPlayer(player -> player.serverLevel().getEntitiesOfClass(SanctuaryNpc.class,
                        AABB.of(SanctuaryStore.get(player.server).site().bounds()))
                .stream().filter(npc -> npc.role() == role).findFirst()
                .ifPresent(npc -> ArcadiaDungeon.sanctuary().interact(player, npc, true)));
    }

    private static void merchant(Consumer<MerchantScreen> action) {
        if (Scenarios.mc().screen instanceof MerchantScreen screen) {
            action.accept(screen);
        }
    }

    private static AABB around() {
        int[] size = layout.size();
        return new AABB(origin.getX(), origin.getY(), origin.getZ(), origin.getX() + size[0],
                origin.getY() + size[1], origin.getZ() + size[2]);
    }

    private static void at(double x, double y, double z, float yaw, float pitch) {
        onPlayer(p -> p.teleportTo(p.serverLevel(), origin.getX() + x, origin.getY() + y, origin.getZ() + z, yaw,
                pitch));
    }

    /** Joueur (spectateur) à l'œil en (x, y, z), tourné vers la cible. */
    private static void look(double x, double y, double z, double tx, double ty, double tz) {
        double eye = 1.62;
        double dx = tx - x;
        double dy = ty - (y + eye);
        double dz = tz - z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        onPlayer(p -> p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch));
    }

    private static void onPlayer(Consumer<ServerPlayer> action) {
        var id = Scenarios.mc().player.getUUID();
        Scenarios.server(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
            return null;
        });
    }
}
