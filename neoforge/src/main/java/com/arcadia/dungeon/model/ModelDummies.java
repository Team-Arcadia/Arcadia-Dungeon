package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.model.BodyShape;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapTrigger;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.ModelDummyEntity;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.TurretEntity;
import com.arcadia.dungeon.entity.enemy.EnemyBook;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mannequins de l'Atelier ({@code /arcadia_dungeon model spawn <id>}) : le modèle demandé posé devant le joueur pour
 * le voir en jeu, dans l'entité de son type : ennemi, personnage du lieu central, familier, tourelle, noyau de piège,
 * ou coffre (entité {@code model_dummy} : aucun bloc n'est posé). Un modèle personnalisé habille un soldat, ou un
 * personnage si on le demande. Tous sont inertes (sans intelligence, invulnérables, muets, hors des services de
 * partie qui mènent familiers, tourelles, pièges et coffres) et jamais sauvegardés. Retirés après {@value #LIFE}
 * ticks, à la demande, à la déconnexion de leur auteur et à l'arrêt du serveur.
 */
public final class ModelDummies {

    /** Durée de vie : cinq minutes. */
    public static final int LIFE = 6000;
    /** Mannequins au plus par joueur, tous types confondus. */
    public static final int MAX_PER_PLAYER = 4;
    private static final int CHECK = 20;

    public static final String ENEMY = "enemy";
    public static final String NPC = "npc";
    public static final String FAMILIAR = "familiar";
    public static final String TURRET = "turret";
    public static final String TRAP = "trap";
    public static final String CHEST = "chest";
    /** Types de mannequin qu'on peut demander (vide : déduit du modèle). */
    public static final List<String> KINDS = List.of(ENEMY, NPC, FAMILIAR, TURRET, TRAP, CHEST);

    /** Codes de refus de {@link #spawn} (vide : posé). */
    public static final String UNKNOWN_MODEL = "unknown_model";
    public static final String BAD_STATE = "bad_state";
    public static final String CAP = "cap";
    public static final String NO_ENTITY = "no_entity";
    public static final String WORLD_REFUSED = "world_refused";
    public static final String BAD_KIND = "bad_kind";
    public static final String KIND_UNSUPPORTED = "kind_unsupported";

    private static final String TRAP_PREFIX = "trap_";
    private static final String CHEST_PREFIX = "chest_";

    private record Dummy(UUID entity, ResourceKey<Level> level, long expires) {}

    private final Map<UUID, List<Dummy>> byPlayer = new ConcurrentHashMap<>();
    private final Set<UUID> alive = ConcurrentHashMap.newKeySet();
    /**
     * Mannequins à retirer mais introuvables à ce moment-là (chunk devenu inaccessible sans être déchargé : l'entité
     * existe encore et reviendrait hors plafond). Cherchés à chaque vérification jusqu'à {@code expires}, puis
     * oubliés : jamais sauvegardés, ils ont alors disparu avec leur chunk. Borné à {@value #MAX_LOST}.
     */
    private final List<Dummy> lost = new ArrayList<>();
    private static final int MAX_LOST = 64;

    ModelDummies() {
        EnemyBook.useDummies(alive::contains);
    }

    /**
     * Type naturel d'un modèle : celui de l'entité dont c'est le modèle par défaut ; un modèle personnalisé (ou
     * inconnu) est vu comme un ennemi.
     */
    public static String kindOf(String id) {
        if (id == null) {
            return ENEMY;
        }
        if (NpcRole.byId(id) != null) {
            return NPC;
        }
        if (id.equals("hunter_familiar")) {
            return FAMILIAR;
        }
        if (id.equals("engineer_turret")) {
            return TURRET;
        }
        if (id.startsWith(TRAP_PREFIX) && TrapKind.parse(id.substring(TRAP_PREFIX.length())) != null) {
            return TRAP;
        }
        if (id.startsWith(CHEST_PREFIX) && ChestStyle.byId(id.substring(CHEST_PREFIX.length())) != null) {
            return CHEST;
        }
        return ENEMY;
    }

    /** Comme {@link #spawn(ServerPlayer, String, String, String)}, type déduit du modèle. */
    public String spawn(ServerPlayer player, String id, String state) {
        return spawn(player, id, state, "");
    }

    /**
     * Pose un mannequin devant le joueur.
     *
     * @param kind type voulu parmi {@link #KINDS}, vide : déduit du modèle. Un autre type que le naturel n'est
     *             possible que là où l'entité sait porter un autre modèle (ennemi, personnage).
     * @return code de refus, vide si le mannequin est posé : {@code unknown_model}, {@code bad_state},
     *         {@code bad_kind}, {@code kind_unsupported}, {@code cap}, {@code no_entity},
     *         {@code world_refused}
     */
    public String spawn(ServerPlayer player, String id, String state, String kind) {
        return spawn(player, id, state, kind, null);
    }

    /**
     * Comme {@link #spawn(ServerPlayer, String, String, String)} avec un corps donné (échelle et boîte de collision)
     * pour l'ennemi ou le personnage habillé d'un modèle personnalisé ; {@code null} : le réglage de contenu qui
     * porte ce modèle s'il y en a un, sinon la taille du type.
     */
    public String spawn(ServerPlayer player, String id, String state, String kind, BodyShape body) {
        if (!ModelLimits.usable(id) || ModelLimits.custom(id) && ModelStore.get(id) == null) {
            return UNKNOWN_MODEL;
        }
        if (state == null || !state.isEmpty() && !AnimJson.validState(state)) {
            return BAD_STATE;
        }
        if (kind == null || !kind.isEmpty() && !KINDS.contains(kind)) {
            return BAD_KIND;
        }
        boolean custom = ModelLimits.custom(id);
        String natural = kindOf(id);
        String wanted = kind.isEmpty() ? natural : kind;
        // Le modèle de son propre type : l'entité de ce type. Sinon il faut une entité qui s'habille.
        boolean own = !custom && wanted.equals(natural);
        if (!own && !wanted.equals(ENEMY) && !wanted.equals(NPC)) {
            return KIND_UNSUPPORTED;
        }
        if (count(player.getUUID()) >= MAX_PER_PLAYER) {
            return CAP;
        }
        ServerLevel level = player.serverLevel();
        // En paisible, un mannequin ennemi reste : EnemyEntity.shouldDespawnInPeaceful l'épargne.
        float yaw = player.getYRot() + 180;
        Entity entity = switch (wanted) {
            case ENEMY -> enemy(level, id, own, body);
            case NPC -> npc(level, id, own, body);
            case FAMILIAR -> familiar(level);
            case TURRET -> turret(level, yaw);
            case TRAP -> trap(level, id, yaw);
            default -> chest(level, id);
        };
        if (entity == null) {
            return NO_ENTITY;
        }
        // Devant le joueur, à la première distance où le mannequin ne tombe pas dans un bloc (sinon il est posé
        // dans un mur et la vue reste vide).
        for (double far = 3; far >= 1; far -= 0.5) {
            Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(far));
            entity.moveTo(at.x, player.getY(), at.z, yaw, 0);
            if (level.noCollision(entity)) {
                break;
            }
        }
        entity.setYHeadRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        if (entity instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setPersistenceRequired();
        }
        if (entity instanceof TrapCoreEntity core) {
            // Après la pose : l'état porte l'heure du monde, la géométrie le lieu.
            core.state(TrapCoreEntity.IDLE, 0);
        }
        // Marque des entités d'essai : un mannequin resté malgré tout se retire au chargement.
        entity.getPersistentData().putBoolean(EnemyBook.TEST_TAG, true);
        ((ClipHost) entity).playState(state);
        alive.add(entity.getUUID());
        if (!level.addFreshEntity(entity)) {
            alive.remove(entity.getUUID());
            entity.discard();
            return WORLD_REFUSED;
        }
        byPlayer.computeIfAbsent(player.getUUID(), key -> new ArrayList<>())
                .add(new Dummy(entity.getUUID(), level.dimension(), level.getGameTime() + LIFE));
        return "";
    }

    /** Ennemi de son type, ou soldat habillé du modèle. */
    private static Entity enemy(ServerLevel level, String id, boolean own, BodyShape given) {
        EntityType<?> type = own ? BuiltInRegistries.ENTITY_TYPE.getOptional(
                ResourceLocation.fromNamespaceAndPath(ArcadiaDungeon.MOD_ID, id)).orElse(null) : null;
        boolean native_ = type != null && ModEnemies.enemies().contains(type);
        Entity entity = (native_ ? type : ModEnemies.SOLDIER.get()).create(level);
        if (!(entity instanceof EnemyEntity dummy)) {
            return drop(entity);
        }
        dummy.dummy(true);
        dummy.dress(native_ ? "" : id);
        BodyShape body = native_ ? null : given != null ? given : enemyBody(id);
        if (body != null && !body.isDefault()) {
            dummy.shape(body);
        }
        return dummy;
    }

    /** Personnage du rôle dont c'est le modèle, ou maître des donjons habillé du modèle. */
    private static Entity npc(ServerLevel level, String id, boolean own, BodyShape given) {
        NpcRole role = own ? NpcRole.byId(id) : NpcRole.DUNGEON_MASTER;
        SanctuaryNpc dummy = role == null ? null : ModEntities.npc(role).create(level);
        if (dummy == null) {
            return null;
        }
        dummy.dummy(true);
        dummy.dress(own ? "" : id);
        BodyShape body = own ? null : given != null ? given : npcBody(id);
        if (body != null && !body.isDefault()) {
            dummy.shape(body);
        }
        return dummy;
    }

    /** Corps du premier réglage d'ennemi qui porte ce modèle (échelle et boîte réglées pour lui), sinon aucun. */
    private static BodyShape enemyBody(String model) {
        for (var definition : ArcadiaDungeon.enemies().all()) {
            if (model.equals(definition.model()) && !definition.body().isDefault()) {
                return definition.body();
            }
        }
        return null;
    }

    /** Corps de l'allure d'un rôle qui porte ce modèle, sinon aucun. */
    private static BodyShape npcBody(String model) {
        for (NpcRole role : NpcRole.values()) {
            var look = com.arcadia.dungeon.sanctuary.NpcLooks.get(role);
            if (model.equals(look.model()) && !look.body().isDefault()) {
                return look.body();
            }
        }
        return null;
    }

    /** Familier sans maître : {@code skill.Familiars} ne le connaît pas, il ne suit ni ne mord. */
    private static Entity familiar(ServerLevel level) {
        FamiliarEntity dummy = ModEntities.FAMILIAR.get().create(level);
        return dummy;
    }

    /** Tourelle sans propriétaire : {@code skill.Turrets} ne la connaît pas, elle ne vise ni ne tire. */
    private static Entity turret(ServerLevel level, float yaw) {
        TurretEntity dummy = ModEntities.TURRET.get().create(level);
        if (dummy != null) {
            dummy.setup(yaw, level.getGameTime(), LIFE + 2 * CHECK);
        }
        return dummy;
    }

    /** Noyau de piège sans piège : aucun déclencheur, aucune zone jugée, frappé il ne prévient personne. */
    private static Entity trap(ServerLevel level, String id, float yaw) {
        TrapKind kind = TrapKind.parse(id.substring(TRAP_PREFIX.length()));
        TrapCoreEntity dummy = kind == null ? null : ModEntities.TRAP_CORE.get().create(level);
        if (dummy != null) {
            // Direction du mod : 0 nord, 1 est, 2 sud, 3 ouest.
            int facing = Direction.fromYRot(yaw).get2DDataValue() + 2 & 3;
            dummy.setup(kind, TrapTrigger.LINKED, facing, 1, 1, 1, 2F, null);
        }
        return dummy;
    }

    /** Coffre : une entité qui en porte le modèle, jamais un bloc (un bloc serait gardé avec le monde). */
    private static Entity chest(ServerLevel level, String id) {
        ModelDummyEntity dummy = ModEntities.MODEL_DUMMY.get().create(level);
        if (dummy != null) {
            dummy.setup(id, LIFE + 2 * CHECK);
        }
        return dummy;
    }

    private static Entity drop(Entity entity) {
        if (entity != null) {
            entity.discard();
        }
        return null;
    }

    /**
     * Fait jouer un état à tous les mannequins du joueur, quel que soit leur type (vide : retour au repos) ; rend
     * leur nombre.
     */
    public int play(MinecraftServer server, UUID player, String state) {
        List<Dummy> list = byPlayer.get(player);
        int played = 0;
        for (Dummy dummy : list == null ? List.<Dummy>of() : list) {
            ServerLevel level = server.getLevel(dummy.level());
            if (level != null && level.getEntity(dummy.entity()) instanceof ClipHost host) {
                host.playState(state);
                played++;
            }
        }
        return played;
    }

    /**
     * Modèle personnalisé porté par un mannequin du joueur qui n'a aucun clip publié pour {@code state} (un brouillon
     * de l'Atelier ne compte pas : il disparaît avec l'écran) ; vide si tout peut jouer ou si l'état est vide.
     */
    public String withoutClip(MinecraftServer server, UUID player, String state) {
        if (state.isEmpty()) {
            return "";
        }
        for (Entity entity : entities(server, player)) {
            String model = entity instanceof ClipHost host ? host.clipModel() : "";
            if (!model.isEmpty() && ModelLimits.custom(model) && AnimStore.get(model, state) == null) {
                return model;
            }
        }
        return "";
    }

    /** Entités des mannequins du joueur encore dans le monde (commandes, tests). */
    public List<Entity> entities(MinecraftServer server, UUID player) {
        List<Dummy> list = byPlayer.get(player);
        List<Entity> out = new ArrayList<>();
        for (Dummy dummy : list == null ? List.<Dummy>of() : list) {
            ServerLevel level = server.getLevel(dummy.level());
            Entity entity = level == null ? null : level.getEntity(dummy.entity());
            if (entity != null) {
                out.add(entity);
            }
        }
        return out;
    }

    public int count(UUID player) {
        List<Dummy> list = byPlayer.get(player);
        return list == null ? 0 : list.size();
    }

    /** Vrai si l'entité est un mannequin suivi (tests). */
    public boolean isDummy(UUID entity) {
        return alive.contains(entity);
    }

    /** Retire les mannequins du joueur ; rend leur nombre. */
    public int clear(MinecraftServer server, UUID player) {
        List<Dummy> list = byPlayer.remove(player);
        if (list == null) {
            return 0;
        }
        list.forEach(dummy -> discard(server, dummy));
        return list.size();
    }

    public void clearAll(MinecraftServer server) {
        for (UUID player : List.copyOf(byPlayer.keySet())) {
            clear(server, player);
        }
        lost.clear();
        alive.clear();
    }

    /** Retire les mannequins morts ou trop vieux (une fois par seconde, rien s'il n'y en a pas). */
    public void tick(MinecraftServer server) {
        if (byPlayer.isEmpty() && lost.isEmpty() || server.getTickCount() % CHECK != 0) {
            return;
        }
        byPlayer.forEach((player, list) -> list.removeIf(dummy -> {
            ServerLevel level = server.getLevel(dummy.level());
            if (level == null) {
                discard(server, dummy);
                return true;
            }
            Entity entity = find(server, dummy);
            if (level.getGameTime() < dummy.expires() && (entity == null || entity.isAlive())) {
                // Introuvable avant son échéance (chunk inaccessible) : toujours suivi et compté dans le plafond,
                // il sera retiré à son retour ou à l'échéance.
                return false;
            }
            discard(server, dummy);
            return true;
        }));
        byPlayer.values().removeIf(List::isEmpty);
        if (!lost.isEmpty()) {
            lost.removeIf(dummy -> {
                Entity entity = find(server, dummy);
                if (entity != null) {
                    entity.discard();
                    alive.remove(dummy.entity());
                    return true;
                }
                ServerLevel level = server.getLevel(dummy.level());
                if (level == null || level.getGameTime() >= dummy.expires()) {
                    alive.remove(dummy.entity());
                    return true;
                }
                return false;
            });
        }
    }

    /** L'entité du mannequin, dans son monde ou dans un autre (changement de dimension) ; {@code null} : introuvable. */
    private static Entity find(MinecraftServer server, Dummy dummy) {
        ServerLevel level = server.getLevel(dummy.level());
        Entity entity = level == null ? null : level.getEntity(dummy.entity());
        if (entity == null) {
            for (ServerLevel other : server.getAllLevels()) {
                entity = other.getEntity(dummy.entity());
                if (entity != null) {
                    break;
                }
            }
        }
        return entity;
    }

    private void discard(MinecraftServer server, Dummy dummy) {
        Entity entity = server == null ? null : find(server, dummy);
        if (entity != null) {
            entity.discard();
            alive.remove(dummy.entity());
            return;
        }
        ServerLevel level = server == null ? null : server.getLevel(dummy.level());
        if (level == null || lost.size() >= MAX_LOST) {
            alive.remove(dummy.entity());
            return;
        }
        // Introuvable : gardé à l'œil le temps d'une vie de mannequin, retiré dès qu'il reparaît. Il reste dans
        // {@code alive} : un mannequin qui se vérifie lui-même (personnage) ne se retire pas deux fois.
        lost.add(new Dummy(dummy.entity(), dummy.level(), level.getGameTime() + LIFE));
    }
}
