package com.arcadia.dungeon.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import com.arcadia.dungeon.server.EntityMarks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.List;
import java.util.UUID;

/** Crée les mobs d'une partie : persistants, marqués, et dont l'arrivée dans le monde est vérifiée. */
public final class MobSpawner {

    /** Ancienne clé des données persistantes (avant les pièces jointes), relue au chargement : {@link EntityMarks}. */
    public static final String TAG = EntityMarks.LEGACY_RUN;

    private MobSpawner() {}

    /**
     * Prépare un mob sans l'ajouter au monde.
     *
     * @param entityId clé d'ennemi ({@link com.arcadia.dungeon.entity.enemy.EnemyKey}) : id d'entité, ou
     *                 {@code custom:<id>} pour un ennemi générique (sa définition est posée avant sa préparation)
     * @return {@code null} si le type est inconnu ou n'est pas un mob
     */
    static Mob create(ServerLevel level, String entityId, BlockPos at, UUID token) {
        Entity entity = com.arcadia.dungeon.entity.enemy.EnemyKey.create(level, entityId, token);
        if (!(entity instanceof Mob mob)) {
            if (entity != null) {
                entity.discard();
            }
            return null;
        }
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        // Marqué avant sa préparation : un ennemi du mod y lit les réglages figés de sa partie.
        mark(mob, token);
        // Préparation directe, sans FinalizeSpawnEvent : les mods d'affixes ou d'échelle ne touchent pas aux mobs des
        // parties (vie, dégâts et équipement réglés par le donjon).
        finalizeSpawn(mob, level, at);
        // Pas de cavaliers ni de montures : ils ne seraient pas suivis.
        for (Entity passenger : List.copyOf(mob.getPassengers())) {
            passenger.stopRiding();
            passenger.discard();
        }
        if (mob.getVehicle() != null) {
            Entity vehicle = mob.getVehicle();
            mob.stopRiding();
            vehicle.discard();
        }
        mob.setPersistenceRequired();
        mark(mob, token);
        return mob;
    }

    /** Multiplie la vie et les dégâts de base, puis remet la vie au maximum. */
    static void scale(Mob mob, double health, double damage) {
        multiply(mob, Attributes.MAX_HEALTH, health);
        multiply(mob, Attributes.ATTACK_DAMAGE, damage);
        mob.setHealth(mob.getMaxHealth());
    }

    /** Fixe une valeur de base, si le mob a l'attribut. */
    static void set(Mob mob, Holder<Attribute> attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    /**
     * Ajoute le mob au monde.
     *
     * @return faux si le monde l'a refusé (UUID déjà pris, événement annulé…) : il ne doit pas être suivi
     */
    static boolean add(ServerLevel level, Mob mob) {
        if (level.addFreshEntity(mob)) {
            return true;
        }
        mob.discard();
        return false;
    }

    static void mark(Entity entity, UUID token) {
        EntityMarks.markRun(entity, token);
    }

    /** Renfort invoqué par un boss : suivi par la partie, mais sans butin (le combat peut durer). */
    static void markLootless(Entity entity) {
        EntityMarks.markLootless(entity);
    }

    public static boolean isLootless(Entity entity) {
        return EntityMarks.lootless(entity);
    }

    /**
     * Marque de la partie, ou {@code null} si l'entité n'appartient à aucune partie. Sans allocation : sûr dans les
     * écouteurs qui voient toutes les entités du serveur.
     */
    public static UUID tokenOf(Entity entity) {
        return EntityMarks.run(entity);
    }

    /** {@code Mob.finalizeSpawn} sans l'événement NeoForge (voir {@link #create}). */
    @SuppressWarnings("deprecation")
    public static void finalizeSpawn(Mob mob, ServerLevel level, BlockPos at) {
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
    }

    private static void multiply(Mob mob, Holder<Attribute> attribute, double factor) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(instance.getBaseValue() * factor);
        }
    }
}
