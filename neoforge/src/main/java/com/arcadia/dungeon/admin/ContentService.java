package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService.Answer;
import com.arcadia.dungeon.admin.AdminService.Result;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.admin.ContentOverrides.Kind;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonParser;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyParser;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.data.GameContent;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.RateLimiter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Sections Ennemis et Donjons du menu d'administration (opérateurs, permission revérifiée à chaque demande) : un
 * ennemi ou un donjon du datapack réglé en jeu, rendu à son origine, un ennemi posé pour l'essayer. Chaque réglage
 * arrive entier, au format du datapack, et passe par la même lecture stricte (bornes, minimums de sécurité des
 * attaques), puis par les registres du jeu ; il est écrit dans la configuration du monde ({@link ContentStore}) et
 * appliqué sans recharger les datapacks. Une partie déjà créée garde ses réglages : seules les suivantes changent.
 */
public final class ContentService {

    private final AdminService admin;
    private final DataRegistry<EnemyDefinition> enemies;
    private final DataRegistry<DungeonDefinition> dungeons;
    private final KitRegistry kits;
    private final ContentStore store = new ContentStore();
    private final com.arcadia.dungeon.net.PacketGuard guard = new com.arcadia.dungeon.net.PacketGuard("content",
            AdminService.ACTION_INTERVAL);
    private final TestEnemies tests = new TestEnemies();
    private BiConsumer<ServerPlayer, CustomPacketPayload> send = (player, payload) -> {};

    public ContentService(AdminService admin, DataRegistry<EnemyDefinition> enemies,
                          DataRegistry<DungeonDefinition> dungeons, KitRegistry kits) {
        this.admin = admin;
        this.enemies = enemies;
        this.dungeons = dungeons;
        this.kits = kits;
        enemies.useOverlay(store::enemies);
        dungeons.useOverlay(store::dungeons);
    }

    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> sender) {
        this.send = sender;
    }

    public ContentStore store() {
        return store;
    }

    DataRegistry<EnemyDefinition> enemies() {
        return enemies;
    }

    DataRegistry<DungeonDefinition> dungeons() {
        return dungeons;
    }

    KitRegistry kits() {
        return kits;
    }

    int tests(UUID op) {
        return tests.count(op);
    }

    // ---------------------------------------------------------------- cycle

    /** Démarrage du serveur : relit la configuration du monde ; un réglage refusé par les registres est écarté. */
    public List<String> start(MinecraftServer server) {
        List<String> problems = new ArrayList<>(store.load(server));
        ContentOverrides loaded = store.current();
        for (EnemyDefinition enemy : List.copyOf(loaded.enemies().values())) {
            List<String> found = check(enemy);
            if (!found.isEmpty()) {
                loaded.setAside(Kind.ENEMY, enemy.id());
                problems.add(enemy.id() + " : " + String.join(" ; ", found));
            }
        }
        for (DungeonDefinition dungeon : List.copyOf(loaded.dungeons().values())) {
            List<String> found = check(dungeon);
            if (!found.isEmpty()) {
                loaded.setAside(Kind.DUNGEON, dungeon.id());
                problems.add(dungeon.id() + " : " + String.join(" ; ", found));
            }
        }
        for (String problem : problems) {
            ArcadiaDungeon.LOGGER.error("{} : {}", ContentStore.FILE, problem);
        }
        apply();
        ArcadiaDungeon.LOGGER.info("admin event=content_loaded enemies={} dungeons={}", loaded.enemies().size(),
                loaded.dungeons().size());
        return problems;
    }

    public void stop(MinecraftServer server) {
        tests.clearAll(server);
        store.clear();
        apply();
        guard.clear();
    }

    public void forget(MinecraftServer server, UUID player) {
        guard.forget(player);
        tests.clear(server, player);
    }

    public void tick(MinecraftServer server) {
        tests.tick(server);
    }

    private void apply() {
        enemies.merge();
        dungeons.merge();
    }

    // ---------------------------------------------------------------- réseau

    /**
     * Demande du client : fréquence, permission, puis action. Limitée ou refusée : rien n'est renvoyé ni journalisé
     * par paquet ; un refus de l'action renvoie une réponse courte, une réussite l'état complet.
     */
    public Answer onAction(ServerPlayer player, ContentAction action) {
        switch (guard.check(player, admin::mayAdmin)) {
            case LIMITED -> {
                return Answer.LIMITED;
            }
            case DENIED -> {
                return Answer.DENIED;
            }
            case PASS -> { }
        }
        MinecraftServer server = player.server;
        String by = player.getGameProfile().getName();
        Result result = switch (action.action()) {
            case ContentAction.REQUEST -> Result.OK;
            case ContentAction.SAVE_ENEMY -> saveEnemy(server, action.id(), action.json(), by);
            case ContentAction.RESTORE_ENEMY -> restore(server, Kind.ENEMY, action.id(), by);
            case ContentAction.SAVE_DUNGEON -> saveDungeon(server, action.id(), action.json(), by);
            case ContentAction.RESTORE_DUNGEON -> restore(server, Kind.DUNGEON, action.id(), by);
            case ContentAction.SAVE_NPC -> npc(com.arcadia.dungeon.sanctuary.NpcLooks.save(action.id(),
                    action.json(), by));
            case ContentAction.RESTORE_NPC -> npc(com.arcadia.dungeon.sanctuary.NpcLooks.restore(action.id(), by));
            case ContentAction.SPAWN_TEST -> spawnTest(player, action.id());
            case ContentAction.CLEAR_TESTS -> {
                tests.clear(server, player.getUUID());
                yield Result.OK;
            }
            default -> Result.invalid(Problem.of("admin_action_unknown"));
        };
        int answer = switch (result.answer()) {
            case OK -> action.action() == ContentAction.REQUEST ? AdminState.NONE
                    : action.action() == ContentAction.SPAWN_TEST || action.action() == ContentAction.CLEAR_TESTS
                    ? AdminState.APPLIED : AdminState.SAVED;
            case FULL -> AdminState.FULL;
            case FAILED -> AdminState.FAILED;
            default -> AdminState.REFUSED;
        };
        send.accept(player, result.ok() ? ContentStates.build(this, player, answer, result.message())
                : com.arcadia.dungeon.net.AdminReply.of(com.arcadia.dungeon.net.StatePart.CONTENT, answer,
                result.message()));
        return result.answer();
    }

    private static Result npc(String problem) {
        return problem.isEmpty() ? Result.OK : Result.invalid(problem);
    }

    // ---------------------------------------------------------------- ennemis

    /** Règle un ennemi du datapack : lecture stricte du JSON, mêmes attaques, registres. */
    public Result saveEnemy(MinecraftServer server, String id, String json, String by) {
        EnemyDefinition base = enemies.base(id).orElse(null);
        if (base == null) {
            return Result.invalid(Problem.of("content_enemy_unknown", id));
        }
        if (json.length() > ContentAction.MAX_JSON) {
            return Result.invalid(Problem.of("content_setting_too_long"));
        }
        EnemyDefinition enemy;
        try {
            enemy = EnemyParser.parse(base.id(), json);
        } catch (DataException e) {
            return Result.invalid(e.getMessage());
        }
        List<String> problems = check(enemy);
        if (!problems.isEmpty()) {
            return Result.invalid(String.join(" ; ", problems));
        }
        if (com.arcadia.dungeon.core.model.ModelLimits.custom(enemy.model())
                && com.arcadia.dungeon.model.ModelStore.get(enemy.model()) == null) {
            return Result.invalid(Problem.of("content_model_missing", enemy.model()));
        }
        return change(server, next -> next.put(enemy) ? Result.OK : full(), "enemy_save", enemy.id(), by);
    }

    /** Registres du jeu, et les attaques que l'entité connaît (celles de son datapack). */
    List<String> check(EnemyDefinition enemy) {
        List<String> problems = new ArrayList<>(GameContent.enemyProblems(enemy));
        EnemyDefinition base = enemies.base(enemy.id()).orElse(null);
        if (base == null) {
            problems.add(Problem.of("content_enemy_not_in_pack"));
            return problems;
        }
        if (!names(enemy).equals(names(base))) {
            problems.add(Problem.of("content_attacks_expected", String.join(", ", names(base))));
        }
        return problems;
    }

    private static Set<String> names(EnemyDefinition enemy) {
        Set<String> names = new TreeSet<>();
        for (EnemyAttack attack : enemy.attacks()) {
            names.add(attack.id());
        }
        return names;
    }

    /** Pose l'ennemi près de l'opérateur, avec les réglages en vigueur. */
    private Result spawnTest(ServerPlayer player, String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        EntityType<?> type = location == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(location).orElse(null);
        if (type == null || !ModEnemies.enemies().contains(type)) {
            return Result.invalid(Problem.of("content_enemy_unknown", id));
        }
        String refused = tests.spawn(player, type);
        if (!refused.isEmpty()) {
            return Result.invalid(refused);
        }
        ArcadiaDungeon.LOGGER.info("admin event=enemy_test by={} enemy={}", player.getGameProfile().getName(), id);
        return Result.OK;
    }

    /** Vrai si l'entité est un ennemi d'essai suivi (tests). */
    public boolean isTest(UUID entity) {
        return tests.isTest(entity);
    }

    // ---------------------------------------------------------------- donjons

    /** Règle un donjon du datapack : lecture stricte, registres, kit connu, salles que le kit sait produire. */
    public Result saveDungeon(MinecraftServer server, String id, String json, String by) {
        DungeonDefinition base = dungeons.base(id).orElse(null);
        if (base == null) {
            return Result.invalid(Problem.of("admin_dungeon_unknown", id));
        }
        if (json.length() > ContentAction.MAX_JSON) {
            return Result.invalid(Problem.of("content_setting_too_long"));
        }
        DungeonDefinition dungeon;
        try {
            dungeon = DungeonParser.parse(base.id(), json);
        } catch (DataException e) {
            return Result.invalid(e.getMessage());
        }
        List<String> problems = check(dungeon);
        if (!problems.isEmpty()) {
            return Result.invalid(String.join(" ; ", problems));
        }
        return change(server, next -> next.put(dungeon) ? Result.OK : full(), "dungeon_save", dungeon.id(), by);
    }

    List<String> check(DungeonDefinition dungeon) {
        List<String> problems = new ArrayList<>(GameContent.dungeonProblems(dungeon));
        ResourceLocation kitId = ResourceLocation.tryParse(dungeon.kit());
        Kit kit = kitId == null ? null : kits.get(kitId).orElse(null);
        if (kit == null) {
            problems.add(Problem.of("content_kit_unknown", dungeon.kit()));
        } else if (!dungeon.rooms().isKit()) {
            // Trois seeds : le kit doit savoir produire ce nombre de salles.
            Kit sized = kit.with(dungeon.rooms().apply(kit.settings()), kit.pieces());
            for (long seed = 1; seed <= 3; seed++) {
                try {
                    DungeonAssembler.assemble(sized, seed);
                } catch (GenerationException | IllegalStateException | IllegalArgumentException e) {
                    problems.add(Problem.of("content_kit_rooms"));
                    problems.add(e.getMessage());
                    break;
                }
            }
        }
        return problems;
    }

    // ---------------------------------------------------------------- écriture

    /** Oublie le réglage du monde : l'élément du datapack revient (pour les parties suivantes). */
    public Result restore(MinecraftServer server, Kind kind, String id, String by) {
        if (!store.current().has(kind, id)) {
            return Result.invalid(Problem.of("admin_nothing_to_restore"));
        }
        return change(server, next -> next.restore(kind, id) ? Result.OK : Result.invalid(Problem.of("admin_nothing_to_restore")),
                kind == Kind.ENEMY ? "enemy_restore" : "dungeon_restore", id, by);
    }

    private static Result full() {
        return new Result(Answer.FULL, Problem.of("content_entries_full", ContentOverrides.MAX_ENTRIES));
    }

    /** Modifie une copie, l'écrit dans le monde, puis l'applique ; rien ne change si l'écriture échoue. */
    private Result change(MinecraftServer server, Function<ContentOverrides, Result> edit, String event, String target,
                          String by) {
        ContentOverrides next = store.copy();
        Result result = edit.apply(next);
        if (!result.ok()) {
            return result;
        }
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(
                event.startsWith("enemy") ? com.arcadia.dungeon.archive.ChangeLog.ENEMY
                        : com.arcadia.dungeon.archive.ChangeLog.DUNGEON, target);
        try {
            store.save(server, next);
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("admin event=save_failed file={} : {}", ContentStore.path(server),
                    e.getMessage());
            return new Result(Answer.FAILED, e.getMessage() == null ? Problem.of("admin_write_failed") : e.getMessage());
        }
        apply();
        pending.done(server, by, event.substring(event.indexOf('_') + 1));
        ArcadiaDungeon.LOGGER.info("admin event={} by={} target={}", event, by, target);
        return result;
    }
}
