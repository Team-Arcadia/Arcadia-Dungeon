package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.BossBindings;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Ennemi générique entièrement en données : un seul type d'entité ({@code arcadia_dungeon:custom_enemy}), habillé et
 * piloté par la définition {@code dungeon_custom_enemy/<id>.json} que porte sa donnée synchronisée {@code DEF}. Il garde
 * tout ce qu'a un ennemi du mod (attaques à rangs, données d'entité lues par le client, modèle, boîte, échelle) : ses
 * attaques sont tirées au poids parmi celles qui sont prêtes, chacune jouant son action composée publiée dès le tick 0
 * (aucune anticipation ni coup codés) ou, sans action, un coup au contact générique annoncé au sol. Boss, il passe ses
 * phases à ses propres seuils (en partie par le combat, hors partie lui-même), y appelle ses renforts et joue clip,
 * invulnérabilité courte et liaison {@code boss:custom:<id>@phase<N>}. Sans définition valide, il s'efface.
 */
public final class CustomEnemyEntity extends EnemyEntity implements ArcadiaBoss {

    /** Repli tant qu'aucune définition n'est posée (jamais joué : l'entité s'efface au premier tick). */
    public static final EnemyDefinition DEFAULTS = new EnemyDefinition(ArcadiaDungeon.MOD_ID + ":custom_enemy", 20, 2,
            0, 0.25, 0, 32, List.of(new EnemyAttack("strike", 10, 10, 20, 2, 1.5, 1)));

    /** Identifiant de la définition ({@code arcadia_dungeon:astral_colossus}) ; vide : aucune. */
    private static final EntityDataAccessor<String> DEF =
            SynchedEntityData.defineId(CustomEnemyEntity.class, EntityDataSerializers.STRING);
    /** État de clip de l'attaque en cours ({@code attack_<id>} ou celui de la définition), lu par le rendu. */
    private static final EntityDataAccessor<String> MOVE_CLIP =
            SynchedEntityData.defineId(CustomEnemyEntity.class, EntityDataSerializers.STRING);
    /** Phase en cours (1 = la première), lue par le rendu et le HUD. */
    private static final EntityDataAccessor<Byte> PHASE =
            SynchedEntityData.defineId(CustomEnemyEntity.class, EntityDataSerializers.BYTE);

    private static final String DEF_TAG = "arcadia_custom_enemy";
    private static final String PHASE_TAG = "arcadia_custom_phase";
    private static final ResourceLocation PHASE_SPEED =
            ResourceLocation.fromNamespaceAndPath(ArcadiaDungeon.MOD_ID, "custom_phase_speed");
    /** Fenêtre (ticks) dans laquelle une attaque compte comme bientôt prête (style {@code mixed}). */
    private static final int SOON = 20;
    /** Tour d'un tireur qui se décale de côté, en ticks. */
    private static final int STRAFE_TURN = 60;

    /** Définition résolue et sa version de l'ennemi du mod (statistiques, attaques à rangs). */
    private CustomEnemyDefinition custom;
    private EnemyDefinition tuned = DEFAULTS;
    /** Révision du registre lue, ou la définition figée de la partie (alors jamais relue). */
    private Object revision;
    private boolean pinnedChecked;
    private boolean pinned;
    /** Rangs des attaques prêtes, réutilisé à chaque choix (sans allocation). */
    private final int[] readyBuffer = new int[CustomEnemyDefinition.MAX_ATTACKS];
    private BoundingBox arena;
    private int invulnerableLeft;
    private String stateClip = "";
    private int stateLeft;
    /** Renforts appelés hors partie, pour en borner le nombre vivant. */
    private final List<Entity> adds = new ArrayList<>();
    private boolean reported;

    public CustomEnemyEntity(EntityType<? extends CustomEnemyEntity> type, Level level) {
        super(type, level, DEFAULTS, "strike");
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DEF, "");
        builder.define(MOVE_CLIP, "");
        builder.define(PHASE, (byte) 1);
    }

    // ---------------------------------------------------------------- définition

    /** Identifiant de la définition portée ; vide : aucune. */
    public String definitionId() {
        return this.entityData.get(DEF);
    }

    /** Clip de l'attaque en cours (données d'entité) ; vide hors attaque. */
    public String moveClip() {
        return move() == 0 ? "" : this.entityData.get(MOVE_CLIP);
    }

    /** Pose la définition {@code id} (avant la préparation) : table d'attaques et réglages en découlent. */
    public void define(String id) {
        this.entityData.set(DEF, id == null ? "" : id);
        this.custom = null;
        this.revision = null;
        this.pinnedChecked = false;
        this.pinned = false;
        custom();
    }

    /**
     * Définition en vigueur : celle figée par sa partie, sinon celle du registre (relue s'il change) ;
     * {@code null} si elle n'existe pas.
     */
    public CustomEnemyDefinition custom() {
        String id = definitionId();
        if (id.isEmpty()) {
            return null;
        }
        if (!this.pinnedChecked && MobSpawner.tokenOf(this) != null) {
            this.pinnedChecked = true;
            CustomEnemyDefinition frozen = EnemyBook.pinnedCustom(this);
            if (frozen != null) {
                this.pinned = true;
                adopt(frozen);
            }
        }
        if (this.pinned) {
            return this.custom;
        }
        Object now = ArcadiaDungeon.customEnemies().revision();
        if (now != this.revision) {
            this.revision = now;
            adopt(ArcadiaDungeon.customEnemies().get(id).orElse(null));
        }
        return this.custom;
    }

    private void adopt(CustomEnemyDefinition next) {
        if (next == this.custom) {
            return;
        }
        this.custom = next;
        if (next == null) {
            this.tuned = DEFAULTS;
            attackNames("strike");
            return;
        }
        if (!level().isClientSide) {
            com.arcadia.dungeon.data.CustomEnemyContent.warnUnpublished(next);
        }
        List<EnemyAttack> attacks = new ArrayList<>();
        String[] ids = new String[next.attacks().size()];
        for (int i = 0; i < ids.length; i++) {
            CustomEnemyDefinition.Attack a = next.attacks().get(i);
            ids[i] = a.id();
            attacks.add(new EnemyAttack(a.id(), a.windupTicks(), a.recoverTicks(), a.cooldownTicks(), a.rangeMax(),
                    a.radius(), a.damage()));
        }
        this.tuned = new EnemyDefinition(next.key(), next.health(), next.damage(), next.armor(), next.speed(),
                next.knockback(), next.followRange(), attacks, next.xp(), next.lootChance(), next.model(), next.body());
        attackNames(ids);
    }

    @Override
    public EnemyDefinition definition() {
        return custom() == null ? DEFAULTS : this.tuned;
    }

    @Override
    public void tick() {
        if (!level().isClientSide && !isRemoved() && custom() == null) {
            if (!this.reported) {
                this.reported = true;
                ArcadiaDungeon.LOGGER.warn("custom_enemy event=undefined def=\"{}\" at={} : retiré", definitionId(),
                        blockPosition().toShortString());
            }
            discard();
            return;
        }
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (this.invulnerableLeft > 0) {
            this.invulnerableLeft--;
        }
        if (this.stateLeft > 0 && --this.stateLeft == 0 && this.stateClip.equals(clipState())) {
            playState("");
        }
    }

    // ---------------------------------------------------------------- choix

    /**
     * Tirage pondéré, par le hasard de l'entité, parmi les attaques prêtes : recharge finie, cible dans
     * {@code [range_min, range_max]}, permise dans la phase en cours, en vue si demandé. 0 : rien de prêt (il se
     * déplace).
     */
    @Override
    protected int choose(LivingEntity target, double distance) {
        CustomEnemyDefinition d = custom();
        if (d == null) {
            return 0;
        }
        int count = 0;
        int total = 0;
        int sight = -1;
        int phase = phase();
        for (int i = 0; i < d.attacks().size(); i++) {
            CustomEnemyDefinition.Attack a = d.attacks().get(i);
            if (cooldownLeft(i + 1) > 0 || !a.inPhase(phase) || distance < a.rangeMin() || distance > a.rangeMax()) {
                continue;
            }
            if (a.needsSight()) {
                if (sight < 0) {
                    sight = getSensing().hasLineOfSight(target) ? 1 : 0;
                }
                if (sight == 0) {
                    continue;
                }
            }
            this.readyBuffer[count++] = i;
            total += a.weight();
        }
        if (count == 0 || total <= 0) {
            return 0;
        }
        int roll = this.random.nextInt(total);
        for (int k = 0; k < count; k++) {
            roll -= d.attacks().get(this.readyBuffer[k]).weight();
            if (roll < 0) {
                return this.readyBuffer[k] + 1;
            }
        }
        return this.readyBuffer[count - 1] + 1;
    }

    /** Style {@code mixed} : l'attaque la plus lourde parmi celles bientôt prêtes de la phase, sinon la plus proche de l'être. */
    private CustomEnemyDefinition.Attack keyAttack(CustomEnemyDefinition d) {
        CustomEnemyDefinition.Attack best = null;
        CustomEnemyDefinition.Attack soonest = null;
        int soonestLeft = Integer.MAX_VALUE;
        int phase = phase();
        for (int i = 0; i < d.attacks().size(); i++) {
            CustomEnemyDefinition.Attack a = d.attacks().get(i);
            if (!a.inPhase(phase)) {
                continue;
            }
            int left = cooldownLeft(i + 1);
            if (left <= SOON && (best == null || a.weight() > best.weight())) {
                best = a;
            }
            if (left < soonestLeft) {
                soonestLeft = left;
                soonest = a;
            }
        }
        return best != null ? best : soonest;
    }

    @Override
    protected double preferredDistance() {
        CustomEnemyDefinition d = custom();
        if (d == null) {
            return 0;
        }
        if (d.movement().style() == CustomEnemyDefinition.Style.MIXED) {
            CustomEnemyDefinition.Attack a = keyAttack(d);
            return a == null ? d.movement().keepMax() : a.rangeMax();
        }
        return d.movement().keepMax();
    }

    @Override
    protected double approachBeyond() {
        return preferredDistance();
    }

    @Override
    protected double retreatBelow() {
        CustomEnemyDefinition d = custom();
        if (d == null) {
            return -1;
        }
        return switch (d.movement().style()) {
            case MELEE -> -1;
            case RANGED -> d.movement().keepMin();
            case MIXED -> {
                CustomEnemyDefinition.Attack a = keyAttack(d);
                yield a == null || a.rangeMin() <= 0 ? -1 : a.rangeMin();
            }
        };
    }

    /** Un tireur mobile ({@code strafe}) se décale de côté dans sa bande ; les autres se tiennent là. */
    @Override
    protected void holdDistance(LivingEntity target) {
        CustomEnemyDefinition d = custom();
        if (d != null && d.movement().strafe() && d.movement().style() != CustomEnemyDefinition.Style.MELEE) {
            getNavigation().stop();
            float side = (this.tickCount / STRAFE_TURN & 1) == 0 ? 0.5F : -0.5F;
            getMoveControl().strafe(0, side);
            return;
        }
        super.holdDistance(target);
    }

    // ---------------------------------------------------------------- attaques

    /** Clip de l'attaque posé pour le rendu ; l'action de la définition démarre au tick 0, avec sa cible. */
    @Override
    protected boolean ownAction(int slot, EnemyAttack attack) {
        CustomEnemyDefinition d = custom();
        CustomEnemyDefinition.Attack own = d == null || slot > d.attacks().size() ? null : d.attacks().get(slot - 1);
        this.entityData.set(MOVE_CLIP, own == null ? "" : own.clipOrDefault());
        return own != null && own.hasAction()
                && com.arcadia.dungeon.skill.Actions.customAttack(this, own.action(), own.id());
    }

    /** Coup au contact générique : bande annoncée au sol devant lui, de la portée et de la largeur de l'attaque. */
    @Override
    protected void windup(int slot, EnemyAttack attack) {
        float length = (float) Math.max(1, attack.range());
        hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) attack.radius(), length,
                aimYaw(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
        sound(ModSounds.TELEGRAPH.get(), 0.6F, 1.0F);
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        hitAhead(Math.max(1, attack.range()), attack.radius(), damage(attack), 0.6);
    }

    // ---------------------------------------------------------------- corps

    @Override
    public void aiStep() {
        float yaw = getYRot();
        super.aiStep();
        CustomEnemyDefinition d = level().isClientSide ? null : custom();
        if (d != null && !isDeadOrDying()) {
            // Rotation bornée : un grand corps tourne lentement, ce qui laisse lire ses coups.
            float turn = (float) d.movement().turnSpeed();
            float next = Mth.approachDegrees(yaw, getYRot(), turn);
            if (next != getYRot()) {
                setYRot(next);
                this.yBodyRot = Mth.approachDegrees(this.yBodyRotO, next, turn);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.invulnerableLeft > 0 && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    /** Distance de rendu : celle du jeu selon la taille, et au moins 128 blocs (géants vus de loin). */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double size = getBoundingBox().getSize();
        double range = Math.max(128, (Double.isNaN(size) ? 1 : size) * 64 * getViewScale());
        return distance < range * range;
    }

    // ---------------------------------------------------------------- boss

    @Override
    public boolean bossRole() {
        CustomEnemyDefinition d = custom();
        return d != null && d.isBoss();
    }

    @Override
    public void arena(BoundingBox box) {
        this.arena = box;
    }

    /** Salle du boss donnée par le combat ({@code null} hors partie). */
    public BoundingBox arena() {
        return this.arena;
    }

    @Override
    public int phase() {
        return this.entityData.get(PHASE);
    }

    @Override
    public int phaseCount() {
        CustomEnemyDefinition d = custom();
        return d == null ? 1 : d.phaseCount();
    }

    @Override
    public boolean inPhaseTwo() {
        return phase() >= 2;
    }

    @Override
    public void enterPhaseTwo() {
        enterPhase(2);
    }

    @Override
    public double threshold(int phase) {
        CustomEnemyDefinition d = custom();
        if (d == null || d.boss() == null || phase < 2 || phase > d.phaseCount()) {
            return -1;
        }
        return d.boss().phases().get(phase - 2).at();
    }

    @Override
    public boolean firesOwnPhases() {
        return true;
    }

    /**
     * Passe à la phase {@code next} si elle est plus loin (les phases ne reculent pas) : renforts de chaque phase
     * franchie, vitesse, clip et invulnérabilité de la dernière, liaison {@code boss:custom:<id>@phase<N>}.
     */
    @Override
    public void enterPhase(int next) {
        CustomEnemyDefinition d = custom();
        int from = phase();
        if (level().isClientSide || d == null || d.boss() == null || next <= from || next > d.phaseCount()) {
            return;
        }
        this.entityData.set(PHASE, (byte) next);
        for (int p = from + 1; p <= next; p++) {
            reinforce(d, d.boss().phases().get(p - 2));
        }
        CustomEnemyDefinition.Phase reached = d.boss().phases().get(next - 2);
        speed(reached.speedFactor());
        if (!reached.clip().isEmpty() && reached.clipTicks() > 0) {
            stopAttack();
            playState(reached.clip());
            this.stateClip = reached.clip();
            this.stateLeft = reached.clipTicks();
        }
        this.invulnerableLeft = Math.max(this.invulnerableLeft, reached.invulnerableTicks());
        BossBindings.fire(this, FxBindings.BOSS_PHASE + next);
        ArcadiaDungeon.LOGGER.info("custom_enemy event=phase def={} phase={} health={}", d.id(), next,
                String.format(java.util.Locale.ROOT, "%.2f", getHealth() / Math.max(1e-4F, getMaxHealth())));
    }

    private void speed(double factor) {
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(PHASE_SPEED);
        if (Math.abs(factor - 1) > 1e-6) {
            speed.addPermanentModifier(new AttributeModifier(PHASE_SPEED, factor - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    /**
     * Renforts d'une phase : en partie par le combat (suivis, sans butin) ; hors partie posés ici, sans dépasser
     * {@value CustomEnemyDefinition#MAX_REINFORCEMENTS} vivants.
     */
    private void reinforce(CustomEnemyDefinition d, CustomEnemyDefinition.Phase phase) {
        if (!(level() instanceof ServerLevel server) || phase.reinforcements().isEmpty()) {
            return;
        }
        List<BlockPos> ring = ring();
        for (CustomEnemyDefinition.Reinforcement r : phase.reinforcements()) {
            if (EnemyKey.custom(r.entity()) && EnemyKey.definition(r.entity()) == null
                    && EnemyBook.pinnedCustom(MobSpawner.tokenOf(this), r.entity()) == null) {
                ArcadiaDungeon.LOGGER.warn("custom_enemy event=reinforcement_missing def={} entity={}", d.id(),
                        r.entity());
                continue;
            }
            int got = ArcadiaDungeon.combat().summon(this, r.entity(), ring, r.count());
            if (got >= 0) {
                continue;
            }
            this.adds.removeIf(e -> !e.isAlive() || e.isRemoved());
            for (int i = 0; i < r.count() && this.adds.size() < CustomEnemyDefinition.MAX_REINFORCEMENTS; i++) {
                Entity entity = EnemyKey.create(server, r.entity());
                if (!(entity instanceof Mob mob)) {
                    if (entity != null) {
                        entity.discard();
                    }
                    continue;
                }
                BlockPos at = ring.get(i % ring.size());
                mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, this.random.nextFloat() * 360, 0);
                MobSpawner.finalizeSpawn(mob, server, at);
                // Pas persistant, marqué de son boss : retiré avec lui (audit M-2), même après un redémarrage.
                mob.getPersistentData().putUUID(EnemyBook.ADD_OF_TAG, getUUID());
                if (server.addFreshEntity(mob)) {
                    this.adds.add(mob);
                } else {
                    mob.discard();
                }
            }
        }
    }

    /** Boss retiré (mort, essai nettoyé, déchargé, arrêt) : ses renforts hors partie partent avec lui. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            for (Entity add : this.adds) {
                if (!add.isRemoved()) {
                    add.discard();
                }
            }
            this.adds.clear();
        }
        super.remove(reason);
    }

    /** Renforts hors partie encore vivants (tests). */
    public int liveAdds() {
        this.adds.removeIf(e -> !e.isAlive() || e.isRemoved());
        return this.adds.size();
    }

    /** Huit places autour de lui, juste hors de son corps. */
    private List<BlockPos> ring() {
        double radius = getBbWidth() / 2 + 1.5;
        List<BlockPos> out = new ArrayList<>(8);
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            out.add(BlockPos.containing(getX() + Math.cos(angle) * radius, getY(), getZ() + Math.sin(angle) * radius));
        }
        return out;
    }

    /** Hors partie, ses seuils sont appliqués par lui-même (en partie, par le combat). */
    @Override
    protected void serverTick() {
        if (MobSpawner.tokenOf(this) != null || isDummy()) {
            return;
        }
        double fraction = getHealth() / Math.max(1e-4F, getMaxHealth());
        int reached = phase();
        while (reached < phaseCount() && fraction <= threshold(reached + 1)) {
            reached++;
        }
        if (reached > phase()) {
            enterPhase(reached);
        }
    }

    @Override
    public int introTicks(boolean brief) {
        CustomEnemyDefinition d = custom();
        if (d == null || d.boss() == null || d.boss().introClip().isEmpty()) {
            return 0;
        }
        return brief ? BossTimelines.BRIEF_TICKS : BossTimelines.STAGED_TICKS;
    }

    @Override
    public void intro(int ticks) {
        CustomEnemyDefinition d = custom();
        if (level().isClientSide || ticks <= 0 || d == null || d.boss() == null || d.boss().introClip().isEmpty()) {
            return;
        }
        stopAttack();
        playState(d.boss().introClip());
        this.stateClip = d.boss().introClip();
        this.stateLeft = ticks;
    }

    // ---------------------------------------------------------------- sauvegarde

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(DEF_TAG, definitionId());
        tag.putByte(PHASE_TAG, (byte) phase());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        define(tag.getString(DEF_TAG));
        // Phase gardée telle quelle : ni renforts ni clip rejoués (la vitesse est un modificateur sauvegardé).
        this.entityData.set(PHASE, (byte) Math.max(1, tag.getByte(PHASE_TAG)));
    }
}
