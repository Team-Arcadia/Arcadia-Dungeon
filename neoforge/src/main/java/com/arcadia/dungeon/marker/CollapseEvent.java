package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.RubbleEntity;
import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Éboulement de salle {@code collapse} : déclenché une fois ({@code trigger} proximity, room, linked ou cleared), il
 * gronde et annonce sa chute (poussière du plafond, ombres qui grandissent, au moins {@link #MIN_TELEGRAPH} ticks), fait
 * tomber des rochers sur la zone (dégâts bornés à qui s'y trouve sous un impact), puis la zone se couvre de gravats
 * ({@link RubblePile}). Les joueurs les dégagent en les frappant ({@link RubbleEntity}) : {@code hits} coups, un peu
 * plus à plusieurs ; les gravats cèdent seuls après {@code clear_seconds} quoi qu'il arrive. Jamais de blocage
 * définitif : minuteur serveur indépendant des joueurs, retrait complet à la fin de la partie ou sur erreur.
 */
public final class CollapseEvent extends Mechanism {

    public static final int IDLE = 0;
    public static final int TELEGRAPH = 1;
    public static final int FALLING = 2;
    public static final int BLOCKED = 3;
    public static final int CLEARING = 4;
    public static final int DONE = 5;

    /** Télégraphe minimal (ticks) : plus long que celui du piège {@code rockfall}. */
    public static final int MIN_TELEGRAPH = TrapKind.ROCKFALL.minTelegraph() + 10;
    /** Étalement des impacts (ticks) et délai entre la fin des impacts et les gravats. */
    static final int SPREAD = 16;
    static final int SETTLE = 6;
    /** Ticks entre deux couches qui cèdent. */
    public static final int LAYER_TICKS = 8;
    /** Écart minimal (ticks) entre deux coups comptés. */
    static final int HIT_GAP = 4;
    /** Joueurs en plus : chacun ajoute cette part des coups demandés. */
    static final double HITS_PER_PLAYER = 0.35;
    static final int CLEAR_SCANS = 4;

    private final String trigger;
    private final double radius;
    private final int telegraph;
    private final double power;
    private final int height;
    private final int hitsBase;
    private final int clearTicks;
    private final RockVolley volley = new RockVolley();
    private final RubblePile pile;
    private final AABB pileBox;
    private final List<Mob> enemies = new ArrayList<>(8);

    private int state = IDLE;
    private int timer;
    private int age;
    private int scans;
    private int hits;
    private int needed;
    private long lastHit = Long.MIN_VALUE / 2;
    private int hitsDealt;
    private boolean enemiesSeen;
    private RubbleEntity grip;
    private MarkerContext context;

    CollapseEvent(InstanceMarkers.Placed placed) {
        super(placed);
        MarkerParams params = placed.marker().params();
        this.trigger = params.text("trigger");
        this.radius = params.number("radius");
        this.telegraph = Math.max(MIN_TELEGRAPH, params.ticks("telegraph_seconds"));
        this.power = params.number("power");
        this.height = Math.max(1, Math.min(5, params.integer("height")));
        this.hitsBase = Math.max(1, params.integer("hits"));
        this.clearTicks = Math.max(20, params.ticks("clear_seconds"));
        int columns = (maxX - minX + 1) * (maxZ - minZ + 1);
        this.pile = new RubblePile(columns * height);
        this.pileBox = blocks(minX, minY - 3, minZ, maxX, minY + height + 1, maxZ);
    }

    // ---------------------------------------------------------------- lecture (tests, diagnostic)

    public int state() {
        return state;
    }

    public int telegraphTicks() {
        return telegraph;
    }

    /** Coups demandés pour dégager (selon les joueurs au moment de la chute). */
    public int needed() {
        return needed;
    }

    public int hits() {
        return hits;
    }

    public int hitsDealt() {
        return hitsDealt;
    }

    /** Cases de gravats posées et encore en place. */
    public int rubble() {
        return pile.placed();
    }

    public int plannedRubble() {
        return pile.planned();
    }

    /** Case prévue {@code i} (position compactée) et si elle porte un bloc de gravats. */
    public long rubbleCell(int i) {
        return pile.cell(i);
    }

    /** Salve de rochers (tests). */
    public RockVolley volley() {
        return volley;
    }

    public RubbleEntity grip() {
        return grip;
    }

    /** Ticks avant que les gravats cèdent seuls. */
    public int clearIn() {
        return state == BLOCKED ? timer : 0;
    }

    // ---------------------------------------------------------------- cycle

    @Override
    void start(MarkerContext context) {
        this.context = context;
    }

    @Override
    void scan(MarkerContext context) {
        scans++;
        switch (state) {
            case IDLE -> {
                boolean go = switch (trigger) {
                    case "room" -> inRoom(context);
                    case "cleared" -> scans % CLEAR_SCANS == 0 && cleared(context);
                    case "linked" -> false;
                    default -> near(context);
                };
                if (go) {
                    begin(context);
                }
            }
            case BLOCKED, CLEARING -> {
                pile.free(context.level(), context, pileBox);
                if (state == BLOCKED) {
                    pile.retry(context.level(), context, scans);
                }
            }
            default -> {
            }
        }
    }

    /** Lien (zone, levier) : part tout de suite, quel que soit {@code trigger}. */
    @Override
    void trigger(MarkerContext context) {
        if (state == IDLE) {
            begin(context);
        }
    }

    @Override
    void tick(MarkerContext context) {
        switch (state) {
            case TELEGRAPH -> {
                if (timer % 15 == 7) {
                    sound(context, ModSounds.PEAKS_DUST_FALL.get(), 0.8F, 0.7F + 0.05F * (timer % 3));
                }
                if (--timer <= 0) {
                    state = FALLING;
                    age = 0;
                }
            }
            case FALLING -> {
                List<ServerPlayer> struck = volley.strike(context, age);
                for (int i = 0; i < struck.size(); i++) {
                    damage(context, struck.get(i));
                }
                if (++age > volley.last() + SETTLE) {
                    settle(context);
                }
            }
            case BLOCKED -> {
                // Minuteur du serveur, indépendant des joueurs : les gravats cèdent seuls.
                if (--timer <= 0) {
                    clear(context);
                }
            }
            case CLEARING -> {
                if (pile.raising()) {
                    return;
                }
                if (--timer <= 0) {
                    int top = pile.top();
                    if (top < 0) {
                        finish(context);
                    } else {
                        pile.dropLayer(context.level(), top);
                        sound(context, ModSounds.PEAKS_RUBBLE_CLEAR.get(), 0.9F, 0.8F + 0.1F * top);
                        dust(context, minY + top + 0.5, 18);
                        timer = LAYER_TICKS;
                    }
                }
            }
            default -> {
            }
        }
    }

    /** Fin de partie ou erreur : gravats retirés tout de suite, prise retirée. */
    @Override
    void close(MarkerContext context) {
        pile.removeAll(context.level());
        if (grip != null) {
            grip.discard();
            grip = null;
        }
        volley.reset();
        if (state != IDLE) {
            state = DONE;
        }
    }

    // ---------------------------------------------------------------- étapes

    private void begin(MarkerContext context) {
        state = TELEGRAPH;
        timer = telegraph;
        long seed = context.seed() * 0x9E3779B97F4A7C15L + placed.id().hashCode() * 31L + placed.room() * 7919L;
        int area = (maxX - minX + 1) * (maxZ - minZ + 1);
        volley.plan(context.level(), seed, minX, minY, minZ, maxX, maxZ, Math.max(3, Math.min(RockVolley.MAX, area / 3)),
                SPREAD, 1.4F);
        volley.announce(context.level(), telegraph + 1, 1.5F);
        sound(context, ModSounds.PEAKS_COLLAPSE.get(), 1.2F, 0.8F);
        sound(context, ModSounds.PEAKS_ROCK_CRACK.get(), 1F, 0.6F);
        int players = 0;
        for (ServerPlayer player : context.players()) {
            if (counts(player, context)) {
                players++;
            }
        }
        needed = (int) Math.round(hitsBase * (1 + HITS_PER_PLAYER * Math.max(0, players - 1)));
    }

    private void settle(MarkerContext context) {
        volley.reset();
        if (context.preview()) {
            state = DONE;
            return;
        }
        ServerLevel level = context.level();
        pile.plan(level, context.seed() ^ placed.id().hashCode() * 0x5DEECE66DL, minX, minY, minZ, maxX, maxZ, height);
        pile.raise(level, context);
        state = BLOCKED;
        timer = clearTicks;
        dust(context, minY + 0.5, 30);
        RubbleEntity entity = ModEntities.RUBBLE.get().create(level);
        if (entity != null) {
            entity.setup(centerX(), minY, centerZ(), maxX - minX + 1, maxZ - minZ + 1, height, needed, this::struck);
            if (level.addFreshEntity(entity)) {
                grip = entity;
            } else {
                ArcadiaDungeon.LOGGER.warn("Éboulement {} : prise des gravats refusée par le niveau", placed.id());
            }
        }
    }

    private void clear(MarkerContext context) {
        if (state != BLOCKED) {
            return;
        }
        state = CLEARING;
        timer = 1;
        if (grip != null) {
            grip.progress(hits, RubbleEntity.CLEARING);
        }
        sound(context, ModSounds.PEAKS_RUBBLE_CLEAR.get(), 1.2F, 0.6F);
    }

    private void finish(MarkerContext context) {
        pile.removeAll(context.level());
        state = DONE;
        if (grip != null) {
            grip.discard();
            grip = null;
        }
    }

    /** Un joueur frappe les gravats. */
    void struck(ServerPlayer player) {
        MarkerContext context = this.context;
        if (context == null || state != BLOCKED || !context.players().contains(player) || !counts(player, context)) {
            return;
        }
        long now = context.level().getGameTime();
        if (now - lastHit < HIT_GAP) {
            return;
        }
        lastHit = now;
        hits++;
        if (grip != null) {
            grip.progress(hits, RubbleEntity.BLOCKED);
        }
        // Éclats au point du tas le plus proche du joueur.
        Vec3 eye = player.getEyePosition();
        Vec3 at = new Vec3(Math.max(minX, Math.min(maxX + 1, eye.x)), Math.max(minY, Math.min(minY + height, eye.y)),
                Math.max(minZ, Math.min(maxZ + 1, eye.z)));
        context.level().sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                RubblePile.block()), at.x, at.y, at.z, 8, 0.25, 0.25, 0.25, 0.12);
        context.level().playSound(null, at.x, at.y, at.z, ModSounds.PEAKS_RUBBLE_HIT.get(), SoundSource.BLOCKS, 0.8F,
                0.9F + 0.2F * hits / Math.max(1, needed));
        if (hits >= needed) {
            clear(context);
        }
    }

    private void damage(MarkerContext context, ServerPlayer player) {
        hitsDealt++;
        if (context.preview()) {
            return;
        }
        double amount = TrapKind.ROCKFALL.hit(power, context.rooms().damage(placed.room()), player.getMaxHealth());
        player.hurt(context.level().damageSources().magic(), (float) amount);
    }

    // ---------------------------------------------------------------- présence

    private boolean near(MarkerContext context) {
        double r2 = radius * radius;
        List<ServerPlayer> players = context.players();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (!counts(p, context) || p.getY() < minY - 3 || p.getY() > maxY + 3) {
                continue;
            }
            double dx = Math.max(Math.max(minX - p.getX(), 0), p.getX() - (maxX + 1));
            double dz = Math.max(Math.max(minZ - p.getZ(), 0), p.getZ() - (maxZ + 1));
            if (dx * dx + dz * dz <= r2) {
                return true;
            }
        }
        return false;
    }

    private boolean inRoom(MarkerContext context) {
        AABB room = context.rooms().box(placed.room());
        if (room == null) {
            return near(context);
        }
        List<ServerPlayer> players = context.players();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (counts(p, context) && room.contains(p.getX(), p.getY() + 0.1, p.getZ())) {
                return true;
            }
        }
        return false;
    }

    /** Ennemis vus dans la salle (ou autour de la zone) puis tous morts. */
    private boolean cleared(MarkerContext context) {
        AABB room = context.rooms().box(placed.room());
        AABB box = room != null ? room : pileBox.inflate(radius + 4, 3, radius + 4);
        enemies.clear();
        context.level().getEntities(EntityTypeTest.forClass(Mob.class), box,
                mob -> mob instanceof Enemy && mob.isAlive(), enemies, 1);
        boolean any = !enemies.isEmpty();
        enemies.clear();
        if (any) {
            enemiesSeen = true;
            return false;
        }
        return enemiesSeen;
    }

    // ---------------------------------------------------------------- effets

    private void sound(MarkerContext context, SoundEvent sound, float volume, float pitch) {
        context.level().playSound(null, centerX(), minY + 1, centerZ(), sound, SoundSource.BLOCKS, volume, pitch);
    }

    private void dust(MarkerContext context, double y, int count) {
        double sx = (maxX - minX + 1) / 3.0;
        double sz = (maxZ - minZ + 1) / 3.0;
        context.level().sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                RubblePile.block()), centerX(), y, centerZ(), count, sx, 0.5, sz, 0.08);
    }
}
