package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/**
 * Champion des cimes, boss du donjon des Cimes : un colosse-chevalier de pierre, en trois phases.
 * <ol>
 *   <li>Duel : taille (large bande), moulinet (grand disque), fente (ligne, course, sonné contre un mur).</li>
 *   <li>Piliers (seuil du donjon en partie, deux tiers de sa vie hors partie) : il fait surgir des piliers de roche
 *   (cercles fissurés, puis de vrais blocs) qui restructurent l'arène, puis lance une onde de choc qui balaie toute
 *   l'arène : seuls ceux qui se tiennent derrière un pilier sont épargnés. L'onde brise les piliers.</li>
 *   <li>Éboulement (un tiers de sa vie) : l'arène se rétrécit par paliers, des rochers tombent sur qui reste dehors,
 *   et il plante son épée ({@code plunge}) : rochers annoncés sous chaque joueur, puis il reste planté, ouvert,
 *   et encaisse {@value #EXPOSED_BONUS} fois les dégâts : la fenêtre de contre-attaque.</li>
 * </ol>
 * Détail des phases 2 et 3 : {@link PeaksChampionMoves}.
 */
public final class PeaksChampionEntity extends PeaksEntity implements ArcadiaBoss {

    public static final int CLEAVE = 1;
    public static final int SWEEP = 2;
    public static final int LUNGE = 3;
    public static final int PILLARS = 4;
    public static final int SHOCKWAVE = 5;
    public static final int PLUNGE = 6;
    /** Éboulement de phase 3 : paramètres seulement, jamais lancé comme une attaque. */
    public static final int COLLAPSE = 7;

    public static final float PHASE_TWO_AT = 0.66F;
    public static final float PHASE_THREE_AT = 0.33F;
    public static final float EXPOSED_BONUS = 1.5F;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_champion",
            420, 10, 8, 0.23, 1.0, 48, List.of(
            new EnemyAttack("cleave", 18, 20, 24, 5.5, 1.6, 1.1),
            new EnemyAttack("sweep", 24, 20, 70, 4.5, 5.0, 1.3),
            new EnemyAttack("lunge", 26, 30, 140, 22, 1.6, 1.5),
            new EnemyAttack("pillars", 34, 20, 300, 48, 1.2, 0.5),
            new EnemyAttack("shockwave", 44, 34, 120, 48, 14, 1.6),
            new EnemyAttack("plunge", 30, 70, 220, 48, 2.4, 1.0),
            new EnemyAttack("collapse", 30, 20, 160, 7, 2.2, 0.6)));

    private static final EntityDataAccessor<Byte> PHASE =
            SynchedEntityData.defineId(PeaksChampionEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> SAFE =
            SynchedEntityData.defineId(PeaksChampionEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<BlockPos> CENTER =
            SynchedEntityData.defineId(PeaksChampionEntity.class, EntityDataSerializers.BLOCK_POS);

    private static final EntityDataAccessor<Long> INTRO_START =
            SynchedEntityData.defineId(PeaksChampionEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> INTRO_LENGTH =
            SynchedEntityData.defineId(PeaksChampionEntity.class, EntityDataSerializers.INT);

    private final EnemyCharge charge = new EnemyCharge(this, 0.95);
    private final PeaksChampionMoves moves = new PeaksChampionMoves(this);

    public PeaksChampionEntity(EntityType<? extends PeaksChampionEntity> type, Level level) {
        super(type, level, DEFAULTS, "cleave", "sweep", "lunge", "pillars", "shockwave", "plunge", "collapse");
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PHASE, (byte) 1);
        builder.define(SAFE, 0F);
        builder.define(CENTER, BlockPos.ZERO);
        builder.define(INTRO_START, 0L);
        builder.define(INTRO_LENGTH, 0);
    }

    // ---------------------------------------------------------------- introduction

    /**
     * Introduction mise en scène, en partie seulement : agenouillé, l'épée plantée dans la roche, il l'arrache, se
     * lève et rugit. Version courte (joueurs « droit au but ») : le même geste en {@value BossTimelines#BRIEF_TICKS}
     * ticks. Le combat de la partie le fige et le rend invulnérable pendant ce temps.
     */
    @Override
    public int introTicks(boolean brief) {
        return brief ? BossTimelines.BRIEF_TICKS : BossTimelines.STAGED_TICKS;
    }

    @Override
    public void intro(int ticks) {
        if (!level().isClientSide && ticks > 0) {
            stopAttack();
            this.entityData.set(INTRO_LENGTH, ticks);
            this.entityData.set(INTRO_START, level().getGameTime());
        }
    }

    /**
     * Avancement de l'introduction, de 0 à 1 ; -1 hors introduction (jamais lancée, finie, ou boss mourant). Lu par
     * le client pour la pose et les effets : même valeur chez tous les joueurs, retardataires compris.
     */
    public float introProgress(float partial) {
        int length = this.entityData.get(INTRO_LENGTH);
        if (length <= 0 || isDeadOrDying()) {
            return -1;
        }
        float age = level().getGameTime() - this.entityData.get(INTRO_START) + partial;
        return age < 0 || age >= length ? -1 : age / length;
    }

    // ---------------------------------------------------------------- phases

    @Override
    public int phaseCount() {
        return 3;
    }

    @Override
    public void enterPhase(int phase) {
        if (phase >= 2) {
            enterPhaseTwo();
        }
        if (phase >= 3) {
            enterPhaseThree();
        }
    }

    /** Phase en cours : 1, 2 ou 3. */
    @Override
    public int phase() {
        return this.entityData.get(PHASE);
    }

    /** Rayon encore sûr de l'arène pendant l'éboulement, 0 : pas d'éboulement. */
    public float safeRadius() {
        return this.entityData.get(SAFE);
    }

    /** Centre de l'arène (valable quand {@link #safeRadius()} &gt; 0). */
    public BlockPos arenaCenter() {
        return this.entityData.get(CENTER);
    }

    void safe(float radius, BlockPos center) {
        this.entityData.set(CENTER, center);
        this.entityData.set(SAFE, radius);
    }

    @Override
    public void arena(BoundingBox box) {
        this.moves.arena(box);
    }

    @Override
    public boolean inPhaseTwo() {
        return phase() >= 2;
    }

    @Override
    public void enterPhaseTwo() {
        if (phase() >= 2 || level().isClientSide) {
            return;
        }
        this.entityData.set(PHASE, (byte) 2);
        cooldown(PILLARS, 30);
        sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.4F, 0.9F);
        sound(ModSounds.PEAKS_ROCK_CRACK.get(), 1.4F, 0.6F);
    }

    /** Phase 3 : les piliers tombent, l'arène commence à se refermer. Sans dégât : tout ce qui suit est annoncé. */
    public void enterPhaseThree() {
        if (phase() >= 3 || level().isClientSide) {
            return;
        }
        this.entityData.set(PHASE, (byte) 3);
        stopAttack();
        this.moves.crumble();
        this.moves.startCollapse(attack(COLLAPSE));
        cooldown(PLUNGE, 60);
        sound(ModSounds.PEAKS_COLLAPSE.get(), 1.6F, 1.0F);
        sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.4F, 0.7F);
    }

    @Override
    protected void serverTick() {
        this.moves.rememberHome();
        this.moves.expirePillars();
        float health = getHealth() / getMaxHealth();
        if (phase() == 1 && MobSpawner.tokenOf(this) == null && health < PHASE_TWO_AT) {
            enterPhaseTwo();
        }
        if (phase() < 3 && health < PHASE_THREE_AT) {
            enterPhaseTwo();
            enterPhaseThree();
        }
        if (phase() == 3 && attack(COLLAPSE).enabled()) {
            this.moves.collapseTick(attack(COLLAPSE));
        }
    }

    // ---------------------------------------------------------------- choix

    @Override
    protected int choose(LivingEntity target, double distance) {
        int phase = phase();
        if (phase == 2) {
            if (this.moves.pillarsStanding()) {
                if (cooled(SHOCKWAVE) && this.moves.pillarsAge() >= 40 && this.moves.pillarsShelter()) {
                    return SHOCKWAVE;
                }
            } else if (cooled(PILLARS)) {
                return PILLARS;
            }
        }
        if (phase == 3 && cooled(PLUNGE)) {
            return PLUNGE;
        }
        if (distance <= attack(SWEEP).range() && ready(SWEEP, distance)) {
            return SWEEP;
        }
        if (ready(CLEAVE, distance)) {
            return CLEAVE;
        }
        return distance >= 6 && ready(LUNGE, distance) && getSensing().hasLineOfSight(target) ? LUNGE : 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == LUNGE;
    }

    // ---------------------------------------------------------------- attaques

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        float scale = getScale();
        switch (slot) {
            case CLEAVE -> {
                warnLine(attack.range() * scale, attack.radius() * scale, attack.windupTicks());
                sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 0.8F, 1.2F);
            }
            case SWEEP -> {
                warnCircle(getX(), getY(), getZ(), attack.radius() * scale, attack.windupTicks(), HazardEntity.DANGER);
                sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.0F, 1.0F);
                sound(SoundEvents.GRINDSTONE_USE, 1.0F, 0.5F);
            }
            case LUNGE -> {
                float length = (float) Math.min(attack.range(), aimDistance() + 4);
                this.charge.aim(getYRot(), length);
                warnLine(length, attack.radius() * scale, attack.windupTicks());
                sound(ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.2F, 0.8F);
            }
            case PILLARS -> this.moves.pillarsWindup(attack);
            case SHOCKWAVE -> this.moves.shockwaveWindup(attack);
            case PLUNGE -> this.moves.plungeWindup(attack);
            default -> {
            }
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        float scale = getScale();
        switch (slot) {
            case CLEAVE -> {
                hitAhead(attack.range() * scale, attack.radius() * scale, damage(attack), 1.0);
                sound(ModSounds.PEAKS_CHAMPION_SWORD.get(), 1.2F, 1.0F);
            }
            case SWEEP -> {
                hitCircle(getX(), getY(), getZ(), attack.radius() * scale, damage(attack), 1.4);
                sound(ModSounds.PEAKS_CHAMPION_SWORD.get(), 1.3F, 0.8F);
            }
            case LUNGE -> {
                this.charge.start(damage(attack), attack.radius() * scale, 1.8);
                sound(ModSounds.PEAKS_STEP.get(), 2.0F, 0.5F);
            }
            case PILLARS -> this.moves.pillarsStrike(attack);
            case SHOCKWAVE -> this.moves.shockwaveStrike(attack);
            case PLUNGE -> this.moves.plungeStrike(attack);
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == LUNGE && this.charge.step() == EnemyCharge.WALL) {
            sound(ModSounds.PEAKS_ROCK_IMPACT.get(), 1.4F, 0.7F);
        } else if (slot == SHOCKWAVE && after == PeaksChampionMoves.SHATTER_AFTER) {
            this.moves.crumble();
        }
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
    }

    // ---------------------------------------------------------------- fenêtre, tests

    /** Vrai pendant la reprise de l'épée plantée : il encaisse {@link #EXPOSED_BONUS} fois les dégâts. */
    public boolean exposed() {
        return recovering(PLUNGE);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, !level().isClientSide && exposed() ? amount * EXPOSED_BONUS : amount);
    }

    public boolean pillarsStanding() {
        return this.moves.pillarsStanding();
    }

    /** Blocs de pilier posés (tests). */
    public int pillarBlocks() {
        return this.moves.pillarBlocks();
    }

    /** Fait tomber un palier d'éboulement tout de suite (tests, auto-test). */
    public void collapseNow() {
        this.moves.collapseNow(attack(COLLAPSE));
    }

    // ---------------------------------------------------------------- fin, sauvegarde

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide) {
            this.moves.crumble();
            this.entityData.set(SAFE, 0F);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && reason.shouldDestroy()) {
            this.moves.crumble();
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("peaks_phase", (byte) phase());
        tag.putLongArray("peaks_pillars", this.moves.savePillars());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(PHASE, (byte) Math.max(1, Math.min(3, tag.getByte("peaks_phase"))));
        this.moves.loadPillars(tag.getLongArray("peaks_pillars"));
    }

    // ---------------------------------------------------------------- sons, mort

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.PEAKS_CHAMPION_ROAR.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 260;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.PEAKS_CHAMPION_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 1.2F;
    }

    @Override
    public float getVoicePitch() {
        return 0.7F;
    }

    @Override
    protected float stepVolume() {
        return 1.3F;
    }

    @Override
    protected int deathTicks() {
        // 3,5 s de mise en scène calées sur le son, puis l'épée reste seule plantée dans l'arène.
        return DEATH_TICKS;
    }

    @Override
    protected boolean poofOnRemoval() {
        // L'épée s'effrite déjà (PeaksFx.dyingTick) : pas de second nuage vanilla par-dessus.
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    /** Mort mise en scène : séquence de {@link #DEATH_SCENE} ticks, puis l'épée seule jusqu'à la fin. */
    public static final int DEATH_TICKS = 120;
    public static final int DEATH_SCENE = 70;
    /** Temps forts de la séquence, calés sur les trois accents du son (1,0 s, 1,5 s et 2,1 s) et sa retombée. */
    public static final int DEATH_PLANT = 20;
    public static final int DEATH_KNEES = 30;
    public static final int DEATH_CRACK = 42;
    public static final int DEATH_CRUMBLE = 44;

    ServerLevel serverLevel() {
        return level() instanceof ServerLevel server ? server : null;
    }
}
