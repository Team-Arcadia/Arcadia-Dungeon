package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.spawn.WavePlan;
import com.arcadia.dungeon.server.EntityMarks;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Essais de vagues depuis l'éditeur de donjon (bouton Tester) : un petit {@link MarkerRuntime} des seules vagues et
 * points d'apparition de la pièce, en aperçu. Les mobs sont marqués : ils ne blessent personne, ne cassent rien, ne
 * lâchent rien, et sont retirés à la fin de l'essai (vagues finies, ou {@value #LIMIT} ticks), à la fermeture de la
 * session, à la déconnexion et à l'arrêt du serveur ; un mob marqué dont l'essai n'existe plus est retiré à son retour
 * dans le monde. Un essai par joueur, {@value #MAX} au plus.
 */
public final class SpawnPreviews {

    static final int MAX = 8;
    /** Durée maximale d'un essai (ticks) : un flux continu sans fin s'arrête là. */
    static final int LIMIT = 2400;
    /** Fin d'un essai après la dernière vague finie. */
    static final int LINGER = 40;
    /** Ancienne marque des mobs d'essai (données persistantes), relue au chargement : {@link EntityMarks}. */
    public static final String TAG = EntityMarks.LEGACY_PREVIEW;

    private static final class Preview {
        final UUID id = UUID.randomUUID();
        /** Tous les mobs de l'essai, ancien chemin compris (retirés à la fin). */
        final List<Mob> mobs = new ArrayList<>();
        MarkerRuntime runtime;
        List<WaveTrigger> waves = List.of();
        int age;
        int done = -1;
    }

    private static final Map<UUID, Preview> PREVIEWS = new HashMap<>();
    private static final List<Entity> LATER = new ArrayList<>();

    private SpawnPreviews() {}

    public static void register(IEventBus bus) {
        bus.addListener(ServerTickEvent.Post.class, Probe.timed(Probe.Site.SPAWN_PREVIEWS, event -> tick()));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> stop(event.getEntity().getUUID()));
        bus.addListener((ServerStoppedEvent event) -> clear());
        bus.addListener(LivingIncomingDamageEvent.class, Probe.timed(Probe.Site.SPAWN_PREVIEWS, event -> {
            if (marked(event.getSource().getEntity()) || marked(event.getSource().getDirectEntity())) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(LivingDropsEvent.class, Probe.timed(Probe.Site.SPAWN_PREVIEWS, event -> {
            if (marked(event.getEntity())) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(LivingExperienceDropEvent.class, Probe.timed(Probe.Site.SPAWN_PREVIEWS, event -> {
            if (marked(event.getEntity())) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(ExplosionEvent.Start.class, Probe.timed(Probe.Site.SPAWN_PREVIEWS, event -> {
            if (marked(event.getExplosion().getDirectSourceEntity()) || marked(event.getExplosion().getIndirectSourceEntity())) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(EntityMobGriefingEvent.class, Probe.timed(Probe.Site.SPAWN_PREVIEWS, event -> {
            if (marked(event.getEntity())) {
                event.setCanGrief(false);
            }
        }));
        bus.addListener(EntityJoinLevelEvent.class, Probe.timed(Probe.Site.SPAWN_PREVIEWS, event -> {
            Entity entity = event.getEntity();
            if (event.getLevel().isClientSide() || !marked(entity) || active(EntityMarks.preview(entity))) {
                return;
            }
            // Reste d'un essai fini (redémarrage, chunk rechargé) : retiré, jamais annulé au chargement (chunk corrompu).
            if (event.loadedFromDisk()) {
                LATER.add(entity);
            } else {
                event.setCanceled(true);
            }
        }));
    }

    /**
     * Lance l'essai de la vague {@code id} parmi {@code markers} (marqueurs du monde ; seuls les {@code wave_trigger}
     * et {@code mob_spawn} sont gardés, liens compris) : elle part tout de suite, quel que soit son déclencheur.
     *
     * @return faux si la vague n'existe pas ou si trop d'essais tournent
     */
    public static boolean start(ServerPlayer player, ServerLevel level, List<InstanceMarkers.Placed> markers, String id) {
        stop(player.getUUID());
        if (PREVIEWS.size() >= Math.min(MAX, com.arcadia.dungeon.server.ServerSettings.maxSpawnPreviews())) {
            return false;
        }
        List<InstanceMarkers.Placed> kept = new ArrayList<>();
        InstanceMarkers.Placed chosen = null;
        for (InstanceMarkers.Placed placed : markers) {
            if (placed.type() == MarkerType.WAVE_TRIGGER || placed.type() == MarkerType.MOB_SPAWN) {
                kept.add(placed);
                if (placed.type() == MarkerType.WAVE_TRIGGER && placed.id().equals(id)) {
                    chosen = placed;
                }
            }
        }
        if (chosen == null) {
            return false;
        }
        // Seules la vague essayée et celles qu'elle enchaîne (liens de vague en vague) jouent.
        java.util.Set<String> reach = new java.util.HashSet<>();
        List<String> todo = new ArrayList<>(List.of(chosen.id()));
        while (!todo.isEmpty()) {
            String next = todo.removeLast();
            if (reach.add(next)) {
                for (InstanceMarkers.Placed placed : kept) {
                    if (placed.id().equals(next)) {
                        todo.addAll(placed.marker().links());
                    }
                }
            }
        }
        kept.removeIf(placed -> placed.type() == MarkerType.WAVE_TRIGGER && !reach.contains(placed.id()));
        Preview preview = new Preview();
        List<ServerPlayer> viewers = new ArrayList<>(1);
        viewers.add(player);
        MarkerContext context = new MarkerContext(level, viewers, 0, sink(level, preview), MarkerContext.Rooms.NONE,
                true);
        preview.runtime = new MarkerRuntime(context, kept);
        preview.waves = preview.runtime.waves();
        PREVIEWS.put(player.getUUID(), preview);
        preview.runtime.start();
        preview.runtime.force(chosen.room(), chosen.id());
        return true;
    }

    /** Essais en cours (tests). */
    public static int active() {
        return PREVIEWS.size();
    }

    /** Vagues de l'essai en cours d'un joueur (tests, auto-test). */
    public static List<WaveTrigger> waves(UUID player) {
        Preview preview = PREVIEWS.get(player);
        return preview == null ? List.of() : preview.waves;
    }

    /** Vrai si l'entité est un mob d'essai ; sans allocation (pièce jointe), sûr pour toutes les entités. */
    public static boolean marked(Entity entity) {
        return EntityMarks.isPreview(entity);
    }

    static void tick() {
        if (!LATER.isEmpty()) {
            LATER.forEach(Entity::discard);
            LATER.clear();
        }
        if (PREVIEWS.isEmpty()) {
            return;
        }
        Iterator<Preview> it = PREVIEWS.values().iterator();
        while (it.hasNext()) {
            Preview preview = it.next();
            preview.runtime.tick();
            preview.age++;
            if (preview.done < 0 && allIdleOrDone(preview)) {
                preview.done = preview.age;
            }
            if (preview.age > LIMIT || preview.done >= 0 && preview.age - preview.done > LINGER) {
                close(preview);
                it.remove();
            }
        }
    }

    /** Plus aucune vague en cours ni aucun mob vivant. */
    private static boolean allIdleOrDone(Preview preview) {
        for (WaveTrigger wave : preview.waves) {
            if (wave.state() == WaveTrigger.RUNNING) {
                return false;
            }
        }
        for (int i = 0; i < preview.mobs.size(); i++) {
            Mob mob = preview.mobs.get(i);
            if (!mob.isRemoved() && mob.isAlive()) {
                return false;
            }
        }
        return true;
    }

    /** Mobs de l'essai en cours d'un joueur, morts compris (copie ; tests). */
    public static List<Mob> mobList(UUID player) {
        Preview preview = PREVIEWS.get(player);
        return preview == null ? List.of() : List.copyOf(preview.mobs);
    }

    /** Mobs d'essai encore dans le monde d'un joueur (tests, auto-test). */
    public static int mobs(UUID player) {
        Preview preview = PREVIEWS.get(player);
        int n = 0;
        for (int i = 0; preview != null && i < preview.mobs.size(); i++) {
            if (!preview.mobs.get(i).isRemoved()) {
                n++;
            }
        }
        return n;
    }

    public static void stop(UUID player) {
        Preview preview = PREVIEWS.remove(player);
        if (preview != null) {
            close(preview);
        }
    }

    /** Arrêt du serveur : mobs retirés. */
    public static void clear() {
        for (Preview preview : PREVIEWS.values()) {
            close(preview);
        }
        PREVIEWS.clear();
        LATER.clear();
    }

    private static void close(Preview preview) {
        try {
            preview.runtime.close();
            for (WaveTrigger wave : preview.waves) {
                wave.discardAll();
            }
            for (Mob mob : preview.mobs) {
                mob.discard();
            }
            preview.mobs.clear();
        } catch (RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("Essai de vague mal fermé", e);
        }
    }

    private static boolean active(UUID id) {
        for (Preview preview : PREVIEWS.values()) {
            if (preview.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** Mobs d'essai : créés comme en partie (sans marque de partie), marqués, au niveau de l'entrée. */
    private static MarkerContext.WaveSink sink(ServerLevel level, Preview preview) {
        return new MarkerContext.WaveSink() {
            @Override
            public int spawn(int room, String entity, List<BlockPos> at, int count) {
                int n = 0;
                for (int i = 0; i < count; i++) {
                    if (spawnOne(room, entity, at.get(i % at.size()), 1, false) != null) {
                        n++;
                    }
                }
                return n;
            }

            @Override
            public Mob spawnOne(int room, String entity, BlockPos at, int lvl, boolean depth) {
                // Sans partie, le type tiré pour la salle est inconnu : un soldat du mod le remplace.
                String id = entity != null ? entity : ArcadiaDungeon.MOD_ID + ":sanctum_soldier";
                Mob mob = create(level, id, at, lvl, preview.id);
                if (mob != null) {
                    preview.mobs.add(mob);
                }
                return mob;
            }
        };
    }

    private static Mob create(ServerLevel level, String id, BlockPos at, int lvl, UUID previewId) {
        if (!SpawnCatalog.allowed(id)) {
            return null;
        }
        Entity entity = EntityType.byString(id).map(type -> type.create(level)).orElse(null);
        if (!(entity instanceof Mob mob)) {
            if (entity != null) {
                entity.discard();
            }
            return null;
        }
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        com.arcadia.dungeon.combat.MobSpawner.finalizeSpawn(mob, level, at);
        for (Entity passenger : List.copyOf(mob.getPassengers())) {
            passenger.stopRiding();
            passenger.discard();
        }
        EntityMarks.markPreview(mob, previewId);
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() * WavePlan.levelHealth(lvl));
            mob.setHealth(mob.getMaxHealth());
        }
        if (!level.addFreshEntity(mob)) {
            mob.discard();
            return null;
        }
        return mob;
    }
}
