package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.client.decor.DecorClient;
import com.arcadia.dungeon.core.fx.FxBinding;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Auras et moments des liaisons qui ne passent pas par un effet codé : entités (aura, chute), pièges (aura tant
 * qu'armé, annonce, déclenchement, désarmement) et décors (aura). Un passage tous les {@value #PERIOD} ticks, à moins
 * de {@link FxBinds#AURA_RANGE} blocs de la caméra, {@value #MAX_AURAS} sources d'aura au plus en même temps (les
 * effets des compétences gardent leurs cases). Sans liaison de ces sortes, rien n'est fait. Thread client.
 */
final class FxBindWatch {

    static final int PERIOD = 4;
    static final int MAX_AURAS = 12;

    /** Suivi d'une source : fin de l'aura de chaque liaison, état de piège, chute vue. */
    private static final class Seen {
        final long[] until = new long[FxBindings.MAX_PER_HOOK];
        int trapState = -1;
        boolean down;

        boolean lit(long now) {
            for (long u : until) {
                if (u > now) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final Map<Entity, Seen> ENTITIES = new WeakHashMap<>();
    private static final Map<Long, Seen> DECORS = new HashMap<>();
    /**
     * Crochets d'aura et de chute par sorte d'entité (bornés par le registre), ou par définition d'ennemi générique
     * (clé {@code custom:<id>}, bornées par les définitions du serveur).
     */
    private static final Map<Object, String[]> HOOKS = new HashMap<>();
    /** Crochet d'aura par sorte de décor (bornées par {@code DecorState.KINDS}). */
    private static final Map<String, String> DECOR_HOOKS = new HashMap<>();
    private static int lit;
    private static long now;

    private FxBindWatch() {}

    static void clear() {
        ENTITIES.clear();
        DECORS.clear();
    }

    static void tick() {
        FxBindings table = FxBinds.current();
        Minecraft mc = Minecraft.getInstance();
        boolean entities = table.uses(FxBindings.ENTITY) || table.uses(FxBindings.TRAP)
                || table.uses(FxBindings.BOSS);
        boolean decors = table.uses(FxBindings.DECOR);
        if (mc.level == null || mc.isPaused() || !entities && !decors || mc.level.getGameTime() % PERIOD != 0) {
            return;
        }
        now = mc.level.getGameTime();
        lit = 0;
        for (Seen seen : ENTITIES.values()) {
            lit += seen.lit(now) ? 1 : 0;
        }
        for (Seen seen : DECORS.values()) {
            lit += seen.lit(now) ? 1 : 0;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        double r = FxBinds.AURA_RANGE;
        if (entities) {
            for (Entity entity : mc.level.getEntities((Entity) null, new AABB(cam.x - r, cam.y - r, cam.z - r,
                    cam.x + r, cam.y + r, cam.z + r), e -> !e.isRemoved())) {
                entity(table, entity);
            }
        }
        if (decors) {
            if (DECORS.size() > 512) {
                DECORS.clear();
            }
            DecorClient.near(cam.x, cam.y, cam.z, r, FxBindWatch::decor);
        }
    }

    private static void entity(FxBindings table, Entity entity) {
        if (entity instanceof TrapCoreEntity trap) {
            trap(table, trap, ENTITIES.computeIfAbsent(entity, key -> new Seen()));
            return;
        }
        // Crochets de la sorte, faits une fois : une entité sans liaison ne coûte ni texte ni suivi.
        Object sort = entity instanceof com.arcadia.dungeon.entity.enemy.CustomEnemyEntity custom
                && !custom.definitionId().isEmpty() ? custom.definitionId() : entity.getType();
        String[] hooks = HOOKS.computeIfAbsent(sort, t -> {
            String type = com.arcadia.dungeon.entity.enemy.EnemyKey.of(entity);
            return new String[] {FxBindings.hook(FxBindings.ENTITY, type, FxBindings.AURA),
                    FxBindings.hook(FxBindings.ENTITY, type, "death"), FxBindings.bossHook(type, FxBindings.AURA)};
        });
        List<FxBinding> aura = table.forHook(hooks[0]);
        List<FxBinding> bossAura = table.forHook(hooks[2]);
        if (!bossAura.isEmpty()) {
            // Aura d'un boss précis ({@code boss:<type>}) : s'ajoute à celle de la sorte d'entité.
            List<FxBinding> both = new java.util.ArrayList<>(aura);
            both.addAll(bossAura);
            aura = both;
        }
        if (aura.isEmpty() && table.forHook(hooks[1]).isEmpty()) {
            return;
        }
        Seen seen = ENTITIES.computeIfAbsent(entity, key -> new Seen());
        boolean down = entity instanceof LivingEntity living && living.isDeadOrDying();
        if (down && !seen.down) {
            FxBinds.fire(hooks[1], entity, entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(),
                    entity.getId());
        }
        seen.down = down;
        if (!down) {
            aura(aura, seen, entity, entity.getX(), entity.getY(), entity.getZ());
        }
    }

    private static void trap(FxBindings table, TrapCoreEntity trap, Seen seen) {
        String kind = trap.kind().name().toLowerCase(Locale.ROOT);
        int state = trap.state();
        if (seen.trapState >= 0 && state != seen.trapState) {
            String event = switch (state) {
                case TrapCoreEntity.TELEGRAPH -> "telegraph";
                case TrapCoreEntity.ACTIVE -> "active";
                case TrapCoreEntity.DISARMED -> "disarmed";
                default -> "";
            };
            if (!event.isEmpty()) {
                FxBinds.fire(FxBindings.hook(FxBindings.TRAP, kind, event), trap, trap.getX(), trap.getY(),
                        trap.getZ(), trap.getYRot(), trap.getId());
            }
        }
        seen.trapState = state;
        if (state != TrapCoreEntity.SPENT && state != TrapCoreEntity.DISARMED) {
            aura(table.forHook(FxBindings.hook(FxBindings.TRAP, kind, FxBindings.AURA)), seen, trap, trap.getX(),
                    trap.getY(), trap.getZ());
        }
    }

    private static void decor(String kind, double x, double y, double z, long key) {
        String hook = DECOR_HOOKS.computeIfAbsent(kind, k -> FxBindings.hook(FxBindings.DECOR, k, FxBindings.AURA));
        List<FxBinding> aura = FxBinds.current().forHook(hook);
        if (!aura.isEmpty()) {
            aura(aura, DECORS.computeIfAbsent(key, k -> new Seen()), null, x, y, z);
        }
    }

    /** Relance chaque effet d'aura arrivé au bout de sa vie, tant que le plafond de sources le permet. */
    private static void aura(List<FxBinding> aura, Seen seen, Entity owner, double x, double y, double z) {
        if (aura.isEmpty()) {
            return;
        }
        boolean was = seen.lit(now);
        if (!was && lit >= MAX_AURAS) {
            return;
        }
        for (int i = 0; i < aura.size() && i < seen.until.length; i++) {
            // Horloge repartie en arrière (autre monde) : on relance.
            if (now >= seen.until[i] || now < seen.until[i] - 600) {
                FxBinding binding = aura.get(i);
                seen.until[i] = now + FxBinds.life(binding);
                FxBinds.play(binding, owner, x, y, z, owner == null ? 0 : owner.getYRot(),
                        (owner == null ? Double.doubleToLongBits(x * 31 + z) : owner.getId()) + i, now);
            }
        }
        if (!was) {
            lit++;
        }
    }
}
