package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Phases 2 et 3 du champion, à part pour garder sa classe lisible.
 * <ul>
 *   <li>Piliers : des cercles fissurés marquent où la roche va surgir (3 piliers, un de plus par joueur présent,
 *   {@link PeaksPillars#MAX} au plus), autour du centre de l'arène ; à la fin de l'anticipation, qui s'y tient est
 *   repoussé, puis les blocs sont posés.</li>
 *   <li>Onde de choc : grand disque annoncé sur toute l'arène ; au coup, chaque joueur du disque est frappé sauf si
 *   un bloc le cache du boss (un pilier, donc). Les piliers éclatent {@value #SHATTER_AFTER} ticks après.</li>
 *   <li>Épée plantée : un rocher annoncé sous chaque joueur de l'arène et un disque autour du boss.</li>
 *   <li>Éboulement : le rayon sûr descend par paliers jusqu'au minimum ({@code collapse.range}) ; à chaque palier,
 *   une couronne de rochers annoncés tombe sur la bande qui se ferme, et entre deux paliers, une fois par seconde,
 *   un rocher annoncé vise chaque joueur resté dehors. Rien n'est jamais infligé sans disque au sol.</li>
 * </ul>
 * Une recherche de joueurs par geste ou par seconde, jamais par tick.
 */
final class PeaksChampionMoves {

    /** Demi-côté de l'arène hors partie. */
    static final int FALLBACK = 12;
    static final int SHATTER_AFTER = 8;
    static final int PILLAR_LIFE = 600;
    /** Éboulement : le rayon sûr perd {@value} blocs par palier. */
    static final float SHRINK = 1.5F;
    static final int RING_ROCKS = 10;
    private static final int MAX_PLAYERS = 4;
    private static final double PILLAR_RING = 5.5;

    private final PeaksChampionEntity boss;
    private final PeaksPillars pillars = new PeaksPillars();
    private BoundingBox box;
    private BlockPos home;
    private int pillarsRaisedAt;
    private boolean collapsing;
    private float safe;
    private int shrinkTimer;
    private int chaseTimer;

    PeaksChampionMoves(PeaksChampionEntity boss) {
        this.boss = boss;
    }

    // ---------------------------------------------------------------- arène

    void arena(BoundingBox box) {
        this.box = box;
    }

    void rememberHome() {
        if (this.home == null) {
            this.home = this.boss.blockPosition();
        }
    }

    private BoundingBox box() {
        if (this.box != null) {
            return this.box;
        }
        rememberHome();
        return new BoundingBox(this.home.getX() - FALLBACK, this.home.getY() - 4, this.home.getZ() - FALLBACK,
                this.home.getX() + FALLBACK, this.home.getY() + 8, this.home.getZ() + FALLBACK);
    }

    private double centerX() {
        BoundingBox b = box();
        return (b.minX() + b.maxX() + 1) / 2.0;
    }

    private double centerZ() {
        BoundingBox b = box();
        return (b.minZ() + b.maxZ() + 1) / 2.0;
    }

    private List<Player> players() {
        return this.boss.level().getEntitiesOfClass(Player.class, AABB.of(box()).inflate(1));
    }

    // ---------------------------------------------------------------- piliers

    boolean pillarsStanding() {
        return this.pillars.standing();
    }

    /** Piliers posés et complets : l'onde de choc n'est permise qu'alors (abri garanti). */
    boolean pillarsShelter() {
        return this.pillars.sheltering();
    }

    int pillarsAge() {
        return this.boss.tickCount - this.pillarsRaisedAt;
    }

    int pillarBlocks() {
        return this.pillars.placed();
    }

    long[] savePillars() {
        return this.pillars.save();
    }

    void loadPillars(long[] placed) {
        this.pillars.load(placed);
    }

    void pillarsWindup(EnemyAttack attack) {
        int fighters = 0;
        for (Player player : players()) {
            if (this.boss.canHit(player)) {
                fighters++;
            }
        }
        int wanted = Math.min(PeaksPillars.MAX, 3 + Math.min(3, fighters));
        this.pillars.clearPlan();
        double cx = centerX();
        double cz = centerZ();
        BoundingBox arena = box();
        float turn = this.boss.getRandom().nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < wanted + 3 && this.pillars.planned() < wanted; i++) {
            double a = turn + i * Mth.TWO_PI / wanted;
            double x = cx + Math.cos(a) * PILLAR_RING;
            double z = cz + Math.sin(a) * PILLAR_RING;
            double y = this.boss.floor(x, this.boss.getY(), z);
            BlockPos base = BlockPos.containing(x, Double.isNaN(y) ? 0 : y, z);
            // Jamais sous le boss, jamais hors de l'arène.
            if (Double.isNaN(y) || !arena.isInside(base) || this.boss.distanceToSqr(x, y, z) < 4) {
                continue;
            }
            if (this.pillars.plan(base)) {
                this.boss.hazard(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, HazardEntity.CIRCLE,
                        HazardEntity.RISE, (float) attack.radius(), 0, 0, attack.windupTicks(),
                        attack.windupTicks() + 6, 0, false);
            }
        }
        this.boss.sound(ModSounds.PEAKS_ROCK_CRACK.get(), 1.4F, 0.7F);
        this.boss.sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.2F, 0.9F);
    }

    void pillarsStrike(EnemyAttack attack) {
        ServerLevel level = this.boss.serverLevel();
        if (level == null || this.pillars.planned() == 0) {
            return;
        }
        for (int i = 0; i < this.pillars.planned(); i++) {
            BlockPos base = BlockPos.of(this.pillars.base(i));
            this.boss.hitCircle(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, attack.radius(),
                    this.boss.damage(attack), 1.2);
        }
        this.pillars.raise(level);
        this.pillarsRaisedAt = this.boss.tickCount;
        this.boss.cooldown(PeaksChampionEntity.SHOCKWAVE, 40);
        this.boss.sound(ModSounds.PEAKS_PILLAR_RISE.get(), 1.6F, 1.0F);
    }

    /** Des piliers jamais brisés par l'onde (attaque désactivée) finissent par tomber seuls. */
    void expirePillars() {
        if (this.pillars.standing() && pillarsAge() >= PILLAR_LIFE) {
            crumble();
        }
    }

    void crumble() {
        ServerLevel level = this.boss.serverLevel();
        if (level != null && this.pillars.standing()) {
            this.pillars.crumble(level);
            this.boss.sound(ModSounds.PEAKS_PILLAR_BREAK.get(), 1.4F, 1.0F);
        }
    }

    // ---------------------------------------------------------------- onde de choc

    void shockwaveWindup(EnemyAttack attack) {
        this.boss.warnCircle(this.boss.getX(), this.boss.getY(), this.boss.getZ(), attack.radius(),
                attack.windupTicks(), HazardEntity.DANGER);
        this.boss.sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.6F, 0.6F);
        this.boss.sound(ModSounds.PEAKS_ROCK_CRACK.get(), 1.4F, 0.5F);
    }

    void shockwaveStrike(EnemyAttack attack) {
        double r = attack.radius();
        Vec3 from = new Vec3(this.boss.getX(), this.boss.getY() + 1.0, this.boss.getZ());
        for (Player player : this.boss.level().getEntitiesOfClass(Player.class,
                this.boss.getBoundingBox().inflate(r, 2, r))) {
            double dx = player.getX() - from.x;
            double dz = player.getZ() - from.z;
            if (dx * dx + dz * dz > r * r || !this.boss.canHit(player) || sheltered(from, player)) {
                continue;
            }
            this.boss.hurt(player, this.boss.damage(attack), 1.6, dx, dz);
        }
        this.boss.sound(ModSounds.PEAKS_SHOCKWAVE.get(), 1.8F, 1.0F);
    }

    /** Vrai si un bloc cache le joueur du boss, à hauteur de poitrine. */
    private boolean sheltered(Vec3 from, Player player) {
        Vec3 to = new Vec3(player.getX(), player.getY() + 1.0, player.getZ());
        return this.boss.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                this.boss)).getType() != HitResult.Type.MISS;
    }

    // ---------------------------------------------------------------- épée plantée

    void plungeWindup(EnemyAttack attack) {
        float damage = this.boss.damage(attack);
        this.boss.hazard(this.boss.getX(), this.boss.getY(), this.boss.getZ(), HazardEntity.CIRCLE,
                HazardEntity.DANGER, (float) (attack.radius() * 1.6), 0, 0, attack.windupTicks(),
                attack.windupTicks() + 4, damage, false);
        int placed = 0;
        List<Player> players = players();
        for (int i = 0; i < players.size() && placed < MAX_PLAYERS; i++) {
            Player player = players.get(i);
            if (this.boss.canHit(player)) {
                this.boss.rockfall(player.getX(), player.getY(), player.getZ(), attack.radius(),
                        attack.windupTicks(), damage, 0);
                placed++;
            }
        }
        this.boss.sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.4F, 0.8F);
    }

    void plungeStrike(EnemyAttack attack) {
        this.boss.sound(ModSounds.PEAKS_CHAMPION_SWORD.get(), 1.4F, 0.6F);
        this.boss.sound(ModSounds.PEAKS_ROCK_IMPACT.get(), 1.4F, 0.7F);
    }

    // ---------------------------------------------------------------- éboulement

    void startCollapse(EnemyAttack collapse) {
        BoundingBox b = box();
        float reach = Math.min(16, Math.min(b.getXSpan(), b.getZSpan()) / 2F - 1);
        this.safe = Math.max((float) collapse.range(), reach);
        this.collapsing = true;
        this.shrinkTimer = 40;
        this.chaseTimer = 20;
        publish();
    }

    private void publish() {
        this.boss.safe(this.safe, BlockPos.containing(centerX(), this.boss.getY(), centerZ()));
    }

    void collapseTick(EnemyAttack collapse) {
        if (!this.collapsing) {
            startCollapse(collapse);
        }
        if (--this.shrinkTimer <= 0) {
            shrink(collapse);
        }
        if (--this.chaseTimer <= 0) {
            this.chaseTimer = 20;
            chase(collapse);
        }
    }

    void collapseNow(EnemyAttack collapse) {
        if (!this.collapsing) {
            startCollapse(collapse);
        }
        shrink(collapse);
        chase(collapse);
    }

    /** Un palier : le rayon sûr descend, une couronne de rochers tombe sur la bande qui vient de se fermer. */
    private void shrink(EnemyAttack collapse) {
        this.shrinkTimer = Math.max(40, collapse.cooldownTicks());
        float min = (float) collapse.range();
        if (this.safe <= min) {
            return;
        }
        this.safe = Math.max(min, this.safe - SHRINK);
        publish();
        double ring = this.safe + collapse.radius();
        int count = Math.min(RING_ROCKS, Math.max(4, Mth.ceil(Math.PI * ring / collapse.radius())));
        float turn = this.boss.getRandom().nextFloat() * Mth.TWO_PI;
        double cx = centerX();
        double cz = centerZ();
        for (int i = 0; i < count; i++) {
            double a = turn + i * Mth.TWO_PI / count;
            double x = cx + Math.cos(a) * ring;
            double z = cz + Math.sin(a) * ring;
            double y = this.boss.floor(x, this.boss.getY(), z);
            if (!Double.isNaN(y)) {
                this.boss.rockfall(x, y, z, collapse.radius(), collapse.windupTicks(), this.boss.damage(collapse), 0);
            }
        }
        this.boss.sound(ModSounds.PEAKS_COLLAPSE.get(), 1.6F, 0.9F + this.boss.getRandom().nextFloat() * 0.2F);
    }

    /** Un rocher annoncé sur chaque joueur resté hors du rayon sûr. */
    private void chase(EnemyAttack collapse) {
        double cx = centerX();
        double cz = centerZ();
        int placed = 0;
        List<Player> players = players();
        for (int i = 0; i < players.size() && placed < MAX_PLAYERS; i++) {
            Player player = players.get(i);
            double dx = player.getX() - cx;
            double dz = player.getZ() - cz;
            if (dx * dx + dz * dz > this.safe * this.safe && this.boss.canHit(player)) {
                this.boss.rockfall(player.getX(), player.getY(), player.getZ(), collapse.radius(),
                        collapse.windupTicks(), this.boss.damage(collapse), 0);
                placed++;
            }
        }
    }
}
