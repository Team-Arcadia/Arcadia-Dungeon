package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.DungeonChestBlockEntity;
import com.arcadia.dungeon.block.ModBlocks;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapTrigger;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.ModelDummyEntity;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.TurretEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.model.ClipHost;
import com.arcadia.dungeon.model.ClipHosts;
import com.arcadia.dungeon.model.ModelDummies;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mannequins de l'Atelier de tous les types et état d'animation forcé ({@link ClipHost}) : pose de chaque type,
 * jamais sauvegardés, plafond, retrait, état joué par tous, inertes ; état synchronisé des entités réelles et du
 * coffre (paquet de mise à jour, pas la sauvegarde) ; modèle d'un ennemi relu de sa sauvegarde. Espace
 * {@code -Pgametests=models}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class DummyGameTests {

    private static final AtomicInteger NAMES = new AtomicInteger();

    private DummyGameTests() {}

    /** Un mannequin de chaque type se pose dans la bonne entité, n'est jamais sauvegardé, et le 5e est refusé. */
    @GameTest(template = "empty", batch = "models_dummy_kinds", timeoutTicks = 200)
    public static void everyKindSpawnsUnsavedAndCapped(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelDummies dummies = ModelSetup.dummies();
        ServerPlayer player = player(helper);
        UUID id = player.getUUID();
        spawn(helper, dummies, player, "sanctum_soldier", "", "");
        spawn(helper, dummies, player, "merchant", "", "");
        spawn(helper, dummies, player, "hunter_familiar", "", "");
        spawn(helper, dummies, player, "engineer_turret", "", "");
        List<Entity> first = dummies.entities(server, id);
        helper.assertTrue(first.size() == 4 && first.get(0) instanceof EnemyEntity
                && first.get(1) instanceof SanctuaryNpc npc && npc.role() == NpcRole.MERCHANT
                && first.get(2) instanceof FamiliarEntity && first.get(3) instanceof TurretEntity,
                "types posés : " + first);
        String fifth = dummies.spawn(player, "chest_rare", "");
        helper.assertTrue(fifth.equals(ModelDummies.CAP), "5e mannequin : code " + fifth);
        unsaved(helper, dummies, first);
        helper.assertTrue(dummies.clear(server, id) == 4 && first.stream().noneMatch(Entity::isAlive)
                && dummies.count(id) == 0, "retrait des quatre premiers");
        spawn(helper, dummies, player, "trap_pendulum", "", "");
        spawn(helper, dummies, player, "chest_rare", "", "");
        spawn(helper, dummies, player, "chest_boss", "", ModelDummies.CHEST);
        List<Entity> second = dummies.entities(server, id);
        helper.assertTrue(second.size() == 3 && second.get(0) instanceof TrapCoreEntity core
                && core.kind() == TrapKind.PENDULUM && second.get(1) instanceof ModelDummyEntity chest
                && chest.modelId().equals("chest_rare") && second.get(2) instanceof ModelDummyEntity boss
                && boss.modelId().equals("chest_boss"), "piège et coffres posés : " + second);
        // Un coffre mannequin n'est pas un bloc : rien n'est posé dans le monde.
        helper.assertTrue(!helper.getLevel().getBlockState(second.get(1).blockPosition())
                .is(ModBlocks.DUNGEON_CHEST.get()), "bloc de coffre posé par un mannequin");
        unsaved(helper, dummies, second);
        helper.assertTrue(dummies.clear(server, id) == 3 && second.stream().noneMatch(Entity::isAlive),
                "retrait du piège et des coffres");
        helper.succeed();
    }

    /** Codes de refus, et type demandé : un soldat ou un personnage habillé d'un autre modèle. */
    @GameTest(template = "empty", batch = "models_dummy_codes", timeoutTicks = 200)
    public static void refusalCodesAndAskedKind(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelDummies dummies = ModelSetup.dummies();
        ServerPlayer player = player(helper);
        code(helper, dummies.spawn(player, "Pas Bon", ""), ModelDummies.UNKNOWN_MODEL);
        code(helper, dummies.spawn(player, "gt_jamais_publie", ""), ModelDummies.UNKNOWN_MODEL);
        code(helper, dummies.spawn(player, "merchant", "Pas Un Etat"), ModelDummies.BAD_STATE);
        code(helper, dummies.spawn(player, "merchant", "", "dragon"), ModelDummies.BAD_KIND);
        code(helper, dummies.spawn(player, "merchant", "", ModelDummies.CHEST), ModelDummies.KIND_UNSUPPORTED);
        code(helper, dummies.spawn(player, "chest_rare", "", ModelDummies.TURRET), ModelDummies.KIND_UNSUPPORTED);
        code(helper, dummies.spawn(player, "trap_pendulum", "", ModelDummies.FAMILIAR),
                ModelDummies.KIND_UNSUPPORTED);
        helper.assertTrue(dummies.count(player.getUUID()) == 0, "un refus a posé un mannequin");
        helper.assertTrue(ModelDummies.KINDS.equals(List.of("enemy", "npc", "familiar", "turret", "trap", "chest")),
                "types : " + ModelDummies.KINDS);
        spawn(helper, dummies, player, "merchant", "", ModelDummies.ENEMY);
        spawn(helper, dummies, player, "sanctum_soldier", "", ModelDummies.NPC);
        List<Entity> found = dummies.entities(server, player.getUUID());
        helper.assertTrue(found.get(0) instanceof EnemyEntity enemy && enemy.modelId().equals("merchant"),
                "soldat pas habillé du modèle demandé");
        helper.assertTrue(found.get(1) instanceof SanctuaryNpc npc && npc.modelId().equals("sanctum_soldier"),
                "personnage pas habillé du modèle demandé");
        helper.runAfterDelay(25, () -> {
            // L'allure du rôle n'écrase pas le modèle d'un mannequin.
            helper.assertTrue(found.get(1) instanceof SanctuaryNpc npc && npc.modelId().equals("sanctum_soldier")
                    && npc.isAlive(), "modèle du personnage mannequin perdu");
            dummies.clear(server, player.getUUID());
            helper.succeed();
        });
    }

    /** {@code play} change l'état de chaque type ; un mannequin ne se blesse pas, ne vise et ne frappe personne. */
    @GameTest(template = "empty", batch = "models_dummy_play", timeoutTicks = 200)
    public static void playReachesEveryKindAndDummiesAreInert(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelDummies dummies = ModelSetup.dummies();
        ServerPlayer one = player(helper);
        ServerPlayer two = player(helper);
        spawn(helper, dummies, one, "peaks_hound", "", "");
        spawn(helper, dummies, one, "class_master", "", "");
        spawn(helper, dummies, one, "hunter_familiar", "", "");
        spawn(helper, dummies, one, "engineer_turret", "", "");
        spawn(helper, dummies, two, "trap_saw_rail", "depart", "");
        spawn(helper, dummies, two, "chest_epic", "depart", "");
        List<Entity> all = new java.util.ArrayList<>(dummies.entities(server, one.getUUID()));
        List<Entity> others = dummies.entities(server, two.getUUID());
        for (Entity entity : others) {
            helper.assertTrue(((ClipHost) entity).clipState().equals("depart"), "état de départ : " + entity);
        }
        helper.assertTrue(dummies.play(server, one.getUUID(), "salut") == 4
                && dummies.play(server, two.getUUID(), "salut") == 2, "mannequins joués");
        all.addAll(others);
        Vec3s places = new Vec3s(all);
        for (Entity entity : all) {
            helper.assertTrue(entity instanceof ClipHost host && host.clipState().equals("salut"),
                    "état pas joué : " + entity);
            helper.assertTrue(!entity.hurt(helper.getLevel().damageSources().generic(), 50F)
                    && !entity.hurt(helper.getLevel().damageSources().playerAttack(one), 50F) && entity.isAlive(),
                    "mannequin blessé : " + entity);
            helper.assertTrue(entity.isInvulnerable() && entity.isSilent(), "mannequin vulnérable : " + entity);
            if (entity instanceof LivingEntity living) {
                helper.assertTrue(living.getHealth() == living.getMaxHealth(), "vie entamée : " + entity);
            }
            if (entity instanceof Mob mob) {
                helper.assertTrue(mob.isNoAi(), "mannequin avec intelligence : " + entity);
            }
        }
        helper.runAfterDelay(30, () -> {
            for (int i = 0; i < all.size(); i++) {
                Entity entity = all.get(i);
                helper.assertTrue(entity.isAlive(), "mannequin disparu : " + entity);
                helper.assertTrue(places.same(i, entity), "mannequin qui a bougé : " + entity);
                if (entity instanceof Mob mob) {
                    helper.assertTrue(mob.getTarget() == null, "mannequin qui vise : " + entity);
                }
                if (entity instanceof EnemyEntity enemy) {
                    helper.assertTrue(enemy.move() == 0, "mannequin qui attaque");
                }
                if (entity instanceof TrapCoreEntity core) {
                    helper.assertTrue(core.state() == TrapCoreEntity.IDLE, "piège mannequin qui se déclenche");
                }
            }
            helper.assertTrue(dummies.play(server, one.getUUID(), "") == 4
                    && all.subList(0, 4).stream().allMatch(e -> ((ClipHost) e).clipState().isEmpty()),
                    "retour au repos");
            dummies.clear(server, one.getUUID());
            dummies.clear(server, two.getUUID());
            helper.assertTrue(all.stream().noneMatch(Entity::isAlive), "mannequins encore là");
            helper.succeed();
        });
    }

    /** Personnage, familier, tourelle et piège réels : {@code playState} change la donnée synchronisée. */
    @GameTest(template = "empty", batch = "models_dummy_hosts", timeoutTicks = 100)
    public static void realEntitiesSyncTheirForcedState(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        SanctuaryNpc npc = ModEntities.npc(NpcRole.DUNGEON_MASTER).create(level);
        FamiliarEntity familiar = ModEntities.FAMILIAR.get().create(level);
        TurretEntity turret = ModEntities.TURRET.get().create(level);
        TrapCoreEntity trap = ModEntities.TRAP_CORE.get().create(level);
        turret.setup(0, level.getGameTime(), 200);
        trap.setup(TrapKind.PENDULUM, TrapTrigger.LINKED, 0, 1, 1, 1, 2F, null);
        List<Entity> all = List.of(npc, familiar, turret, trap);
        for (Entity entity : all) {
            entity.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            helper.assertTrue(level.addFreshEntity(entity), "entité refusée : " + entity);
            ClipHost host = (ClipHost) entity;
            helper.assertTrue(host.clipState().isEmpty() && !synced(entity, "salut"), "état de départ : " + entity);
            host.playState("salut");
            helper.assertTrue(host.clipState().equals("salut") && synced(entity, "salut"),
                    "état pas synchronisé : " + entity);
            helper.assertTrue(entity.getEntityData().isDirty(), "donnée pas marquée à envoyer : " + entity);
        }
        // Un personnage réel reste gardé avec le monde ; familier, tourelle et piège ne le sont jamais.
        helper.assertTrue(npc.shouldBeSaved() && !familiar.shouldBeSaved() && !turret.shouldBeSaved()
                && !trap.shouldBeSaved(), "sauvegarde des entités réelles");
        // Le regard trouve le porteur visé.
        ServerPlayer player = player(helper);
        look(player, at.getX() + 0.5, at.getY(), at.getZ() - 1.0, 0);
        helper.assertTrue(ClipHosts.looked(player, 8) != null, "porteur visé introuvable");
        look(player, at.getX() + 0.5, at.getY(), at.getZ() - 1.0, 180);
        helper.assertTrue(ClipHosts.looked(player, 8) == null, "porteur trouvé dans le dos");
        helper.runAfterDelay(5, () -> {
            for (Entity entity : all) {
                ((ClipHost) entity).playState(null);
                helper.assertTrue(((ClipHost) entity).clipState().isEmpty(), "état pas vidé : " + entity);
                entity.discard();
            }
            helper.succeed();
        });
    }

    /** Coffre (bloc-entité) : l'état forcé part dans le paquet de mise à jour, jamais dans la sauvegarde. */
    @GameTest(template = "empty", batch = "models_dummy_chest", timeoutTicks = 100)
    public static void chestStateIsSentButNeverSaved(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos local = new BlockPos(1, 2, 1);
        helper.setBlock(local, ModBlocks.DUNGEON_CHEST.get());
        BlockPos at = helper.absolutePos(local);
        helper.assertTrue(level.getBlockEntity(at) instanceof DungeonChestBlockEntity, "bloc-entité absent");
        DungeonChestBlockEntity chest = (DungeonChestBlockEntity) level.getBlockEntity(at);
        helper.assertTrue(chest.clipState().isEmpty() && chest.getUpdateTag(level.registryAccess()).isEmpty(),
                "coffre neuf avec un état");
        chest.playState("salut");
        helper.assertTrue(chest.clipState().equals("salut"), "état pas gardé");
        CompoundTag packet = chest.getUpdatePacket().getTag();
        helper.assertTrue("salut".equals(packet.getString("clip")), "état absent du paquet : " + packet);
        helper.assertTrue("salut".equals(chest.getUpdateTag(level.registryAccess()).getString("clip")),
                "état absent de l'envoi du chunk");
        CompoundTag saved = chest.saveWithFullMetadata(level.registryAccess());
        helper.assertTrue(!saved.toString().contains("salut") && !saved.contains("clip"),
                "état écrit sur disque : " + saved);
        // Relu de sa sauvegarde, le coffre n'a plus d'état ; reçu par paquet, il l'a.
        DungeonChestBlockEntity reloaded = new DungeonChestBlockEntity(at, chest.getBlockState());
        reloaded.loadWithComponents(saved, level.registryAccess());
        helper.assertTrue(reloaded.clipState().isEmpty(), "état relu du disque");
        reloaded.handleUpdateTag(packet, level.registryAccess());
        helper.assertTrue(reloaded.clipState().equals("salut"), "état pas lu du paquet");
        // Le regard trouve le coffre.
        ServerPlayer player = player(helper);
        // D'en haut, le regard à la verticale (les bords de la structure sont murés).
        player.moveTo(at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 0, 90);
        player.setYHeadRot(0);
        helper.assertTrue(ClipHosts.looked(player, 8) == chest, "coffre visé introuvable");
        chest.playState("");
        helper.assertTrue(chest.getUpdatePacket().getTag().contains("clip")
                && chest.getUpdatePacket().getTag().getString("clip").isEmpty(), "retour à vide pas envoyé");
        helper.succeed();
    }

    /** Le modèle qui habille un ennemi est écrit dans sa sauvegarde et relu. */
    @GameTest(template = "empty", batch = "models_dummy_nbt", timeoutTicks = 100)
    public static void enemyModelSurvivesReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        EnemyEntity enemy = ModEnemies.SOLDIER.get().create(level);
        enemy.dress("merchant");
        CompoundTag saved = enemy.saveWithoutId(new CompoundTag());
        helper.assertTrue("merchant".equals(saved.getString("arcadia_model")), "modèle absent : " + saved);
        EnemyEntity loaded = ModEnemies.SOLDIER.get().create(level);
        loaded.load(saved);
        helper.assertTrue(loaded.modelId().equals("merchant"), "modèle pas relu : " + loaded.modelId());
        // L'état forcé et la marque de mannequin, eux, ne se gardent pas.
        enemy.playState("salut");
        enemy.dummy(true);
        helper.assertTrue(!enemy.shouldBeSaved(), "ennemi mannequin sauvegardé");
        EnemyEntity again = ModEnemies.SOLDIER.get().create(level);
        again.load(enemy.saveWithoutId(new CompoundTag()));
        helper.assertTrue(again.clipState().isEmpty() && !again.isDummy() && again.shouldBeSaved(),
                "état ou marque de mannequin relus");
        EnemyEntity plain = ModEnemies.SOLDIER.get().create(level);
        helper.assertTrue(!plain.saveWithoutId(new CompoundTag()).contains("arcadia_model"),
                "modèle écrit pour un ennemi sans habit");
        enemy.discard();
        loaded.discard();
        again.discard();
        plain.discard();
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    /** Positions de départ des mannequins. */
    private record Vec3s(double[] xyz) {
        Vec3s(List<Entity> entities) {
            this(new double[entities.size() * 3]);
            for (int i = 0; i < entities.size(); i++) {
                xyz[i * 3] = entities.get(i).getX();
                xyz[i * 3 + 1] = entities.get(i).getY();
                xyz[i * 3 + 2] = entities.get(i).getZ();
            }
        }

        boolean same(int i, Entity entity) {
            return Math.abs(xyz[i * 3] - entity.getX()) < 0.01 && Math.abs(xyz[i * 3 + 2] - entity.getZ()) < 0.01;
        }
    }

    /** En paisible un mannequin ennemi reste en place (lot L10, problème 17). */
    @GameTest(template = "empty", batch = "models_dummy_peaceful", timeoutTicks = 200)
    public static void enemyDummyStaysInPeaceful(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        net.minecraft.world.Difficulty before = server.getWorldData().getDifficulty();
        server.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
        ModelDummies dummies = ModelSetup.dummies();
        ServerPlayer player = player(helper);
        spawn(helper, dummies, player, "merchant", "", ModelDummies.ENEMY);
        spawn(helper, dummies, player, "sanctum_soldier", "", "");
        List<Entity> found = dummies.entities(server, player.getUUID());
        helper.assertTrue(found.size() == 2, "mannequins posés : " + found.size());
        helper.runAfterDelay(100, () -> {
            boolean alive = true;
            for (Entity entity : found) {
                alive &= entity.isAlive();
            }
            server.setDifficulty(before, true);
            dummies.clear(server, player.getUUID());
            helper.assertTrue(alive, "un mannequin a disparu en paisible");
            helper.succeed();
        });
    }

    /** L'échelle et la boîte données au mannequin habillé d'un modèle sont appliquées (ennemi et personnage). */
    @GameTest(template = "empty", batch = "models_dummy_shape", timeoutTicks = 200)
    public static void dummyTakesGivenScale(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelDummies dummies = ModelSetup.dummies();
        ServerPlayer player = player(helper);
        String first = dummies.spawn(player, "merchant", "", ModelDummies.ENEMY,
                new com.arcadia.dungeon.core.model.BodyShape(2.5, 3, 5));
        String second = dummies.spawn(player, "sanctum_soldier", "", ModelDummies.NPC,
                new com.arcadia.dungeon.core.model.BodyShape(2.5, 0, 0));
        helper.assertTrue(first.isEmpty() && second.isEmpty(), "refus : " + first + " / " + second);
        List<Entity> found = dummies.entities(server, player.getUUID());
        helper.assertTrue(found.get(0) instanceof EnemyEntity enemy && enemy.getScale() == 2.5F
                && enemy.boxWidth() == 3F && enemy.boxHeight() == 5F, "échelle de l'ennemi pas appliquée");
        helper.assertTrue(found.get(1) instanceof SanctuaryNpc npc && npc.getScale() == 2.5F,
                "échelle du personnage pas appliquée");
        dummies.clear(server, player.getUUID());
        helper.succeed();
    }

    /** Rejouer le même état relance le clip : le compteur synchronisé monte à chaque appel. */
    @GameTest(template = "empty", batch = "models_dummy_replay", timeoutTicks = 200)
    public static void samePlayedStateRestarts(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelDummies dummies = ModelSetup.dummies();
        ServerPlayer player = player(helper);
        spawn(helper, dummies, player, "merchant", "", ModelDummies.ENEMY);
        spawn(helper, dummies, player, "sanctum_soldier", "", ModelDummies.NPC);
        List<Entity> found = dummies.entities(server, player.getUUID());
        int[] seen = new int[found.size()];
        for (int i = 0; i < seen.length; i++) {
            seen[i] = ((ClipHost) found.get(i)).clipSeq();
        }
        helper.assertTrue(dummies.play(server, player.getUUID(), "salut") == 2, "premier jeu");
        helper.assertTrue(dummies.play(server, player.getUUID(), "salut") == 2, "second jeu");
        for (int i = 0; i < seen.length; i++) {
            ClipHost host = (ClipHost) found.get(i);
            helper.assertTrue(host.clipState().equals("salut") && host.clipSeq() == seen[i] + 2,
                    "compteur de relance : " + seen[i] + " -> " + host.clipSeq());
        }
        dummies.clear(server, player.getUUID());
        helper.succeed();
    }

    private static void spawn(GameTestHelper helper, ModelDummies dummies, ServerPlayer player, String id,
                              String state, String kind) {
        String problem = dummies.spawn(player, id, state, kind);
        helper.assertTrue(problem.isEmpty(), "mannequin " + id + " refusé : " + problem);
    }

    private static void code(GameTestHelper helper, String got, String wanted) {
        helper.assertTrue(wanted.equals(got), "code attendu " + wanted + ", reçu « " + got + " »");
    }

    private static void unsaved(GameTestHelper helper, ModelDummies dummies, List<Entity> entities) {
        for (Entity entity : entities) {
            helper.assertTrue(dummies.isDummy(entity.getUUID()) && entity.isAlive(), "mannequin pas suivi : " + entity);
            helper.assertTrue(!entity.shouldBeSaved(), "mannequin sauvegardé : " + entity);
        }
    }

    /** Vrai si une donnée synchronisée (non par défaut, donc envoyée aux clients) vaut ce texte. */
    private static boolean synced(Entity entity, String state) {
        List<SynchedEntityData.DataValue<?>> values = entity.getEntityData().getNonDefaultValues();
        if (values != null) {
            for (SynchedEntityData.DataValue<?> value : values) {
                if (state.equals(value.value())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Place le joueur et tourne son regard (la tête d'un faux joueur ne suit pas son corps). */
    private static void look(ServerPlayer player, double x, double y, double z, float yaw) {
        player.moveTo(x, y, z, yaw, 0);
        player.setYHeadRot(yaw);
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "dm_" + NAMES.incrementAndGet()));
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }
}
