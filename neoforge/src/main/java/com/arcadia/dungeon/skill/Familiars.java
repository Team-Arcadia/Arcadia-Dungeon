package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.PassiveDefinition;
import com.arcadia.dungeon.core.clazz.PassiveEffect;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.talent.TalentLoadout;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.core.run.RunPhase;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Familiers des Chasseurs (passif {@code familiar}) : un par joueur entré en partie, posé à ses côtés. Le serveur le
 * mène à chaque tick : il suit son maître (téléporté s'il est distancé), chasse la cible désignée (commande, bond,
 * marque) ou à défaut le dernier mob frappé par le maître puis le plus proche, mord à portée. Rappelé, il revient
 * et ignore les ennemis un temps. Tombé, il revient après le délai du passif (talents compris). Retiré au départ de son
 * maître (sortie, déconnexion) et en fin de partie : aucune entité ne survit à la partie.
 */
public final class Familiars {

    public static final String SUMMON = ArcadiaDungeon.MOD_ID + ":familiar_summon";
    public static final String BITE = ArcadiaDungeon.MOD_ID + ":familiar_bite";
    public static final String DOWN = ArcadiaDungeon.MOD_ID + ":familiar_down";

    /** Ticks entre deux morsures. */
    public static final int BITE_COOLDOWN = 20;
    /** Rappel : ticks pendant lesquels le familier ignore les ennemis. */
    public static final int RECALL_TICKS = 80;
    /** Au-delà, le familier est ramené près de son maître. */
    public static final double TELEPORT_DISTANCE = 18;
    /** Il ne chasse pas plus loin de son maître. */
    public static final double LEASH = 16;
    /** Rayon de recherche d'une proie autour du maître, sans ordre. */
    public static final double AGGRO_RADIUS = 10;
    /** Portée de la commande « attaque » (regard du maître). */
    public static final double COMMAND_RANGE = 24;
    private static final double FOLLOW_DISTANCE = 3.5;
    private static final double BITE_REACH = 1.6;

    /** Réponse à une commande du maître. */
    public enum Answer { OK, NOT_ACTIVE, NO_FAMILIAR, NO_TARGET }

    private final Map<UUID, Pet> pets = new HashMap<>();
    private SkillFxSink fx = SkillFxSink.NONE;

    static final class Pet {
        final SkillState owner;
        final float maxHealth;
        final float damage;
        final int respawnTicks;
        FamiliarEntity entity;
        int respawnLeft = -1;
        int biteReady;
        int recallLeft;
        int repath;
        /** Cible désignée (commande, bond, marque), prioritaire ; {@code struck} : dernier mob frappé par le maître. */
        Mob ordered;
        Mob struck;
        Mob target;

        Pet(SkillState owner, PassiveDefinition passive, TalentLoadout.Familiar bonus) {
            this.owner = owner;
            this.maxHealth = (float) (passive.param(PassiveEffect.FAMILIAR_HEALTH) * bonus.healthFactor());
            this.damage = (float) (passive.param(PassiveEffect.FAMILIAR_DAMAGE) * bonus.damageFactor()
                    * owner.talents.damageFactor());
            this.respawnTicks = Math.max(20, (int) Math.round(
                    passive.param(PassiveEffect.RESPAWN_SECONDS) * 20 * bonus.respawnFactor()));
        }
    }

    void useFx(SkillFxSink sink) {
        this.fx = sink == null ? SkillFxSink.NONE : sink;
    }

    // ---------------------------------------------------------------- cycle de vie

    /** Entrée en partie : familier posé si le passif de la classe en donne un. */
    void enter(SkillState state) {
        PassiveDefinition passive = state.definition.passive();
        if (passive.effect() != PassiveEffect.FAMILIAR) {
            return;
        }
        remove(state.run, state.player.getUUID());
        Pet pet = new Pet(state, passive, state.talents.familiar());
        pets.put(state.player.getUUID(), pet);
        spawn(pet);
    }

    private void spawn(Pet pet) {
        ServerPlayer player = pet.owner.player;
        ServerLevel level = player.serverLevel();
        FamiliarEntity entity = ModEntities.FAMILIAR.get().create(level);
        if (entity == null) {
            ArcadiaDungeon.LOGGER.warn("Familier non créé : joueur={}", player.getGameProfile().getName());
            pet.respawnLeft = pet.respawnTicks;
            return;
        }
        Vec3 at = beside(player);
        entity.moveTo(at.x, at.y, at.z, player.getYRot(), 0);
        entity.getAttribute(Attributes.MAX_HEALTH).setBaseValue(pet.maxHealth);
        entity.setHealth(pet.maxHealth);
        if (!level.addFreshEntity(entity)) {
            ArcadiaDungeon.LOGGER.warn("Familier refusé par le monde : joueur={}", player.getGameProfile().getName());
            pet.respawnLeft = pet.respawnTicks;
            return;
        }
        pet.entity = entity;
        pet.respawnLeft = -1;
        pet.target = null;
        pet.ordered = null;
        pet.struck = null;
        fx.attackFx(pet.owner.run, player, SUMMON, SkillFx.CAST, at.x, at.y, at.z,
                ThreadLocalRandom.current().nextLong(), true);
    }

    /** Un peu derrière le maître, à sa droite. */
    private static Vec3 beside(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        double x = player.getX() - Math.sin(yaw) * -1.2 - Math.cos(yaw) * 1.0;
        double z = player.getZ() + Math.cos(yaw) * -1.2 - Math.sin(yaw) * 1.0;
        Vec3 spot = new Vec3(x, player.getY(), z);
        // Pas dans un mur : sinon aux pieds du maître.
        return player.level().noCollision(ModEntities.FAMILIAR.get().getDimensions().makeBoundingBox(spot))
                ? spot : player.position();
    }

    /** Retire le familier d'un joueur, ou ceux de toute la partie ({@code owner} nul). */
    void remove(RunInstance run, UUID owner) {
        for (Iterator<Pet> it = pets.values().iterator(); it.hasNext(); ) {
            Pet pet = it.next();
            if (pet.owner.run == run && (owner == null || pet.owner.player.getUUID().equals(owner))) {
                discard(pet);
                it.remove();
            }
        }
    }

    void clear() {
        pets.values().forEach(Familiars::discard);
        pets.clear();
    }

    private static void discard(Pet pet) {
        if (pet.entity != null) {
            pet.entity.discard();
            pet.entity = null;
        }
    }

    // ---------------------------------------------------------------- tick

    /** Une fois par tick de la partie. Aucune allocation hors recherche de proie (toutes les 10 ticks au plus). */
    void tick(RunInstance run) {
        for (Pet pet : pets.values()) {
            if (pet.owner.run != run) {
                continue;
            }
            ServerPlayer owner = pet.owner.player;
            FamiliarEntity entity = pet.entity;
            if (entity != null && (entity.isRemoved() || !entity.isAlive())) {
                fx.attackFx(run, owner, DOWN, SkillFx.CAST, entity.getX(), entity.getY(), entity.getZ(),
                        entity.getId(), true);
                // Le corps tombe (animation de chute) puis disparaît seul : jamais sauvegardé.
                pet.entity = null;
                pet.respawnLeft = pet.respawnTicks;
                continue;
            }
            if (entity == null) {
                if (pet.respawnLeft > 0) {
                    pet.respawnLeft--;
                }
                if (pet.respawnLeft <= 0 && ready(run, owner)) {
                    spawn(pet);
                }
                continue;
            }
            drive(pet, entity, owner);
        }
    }

    private static boolean ready(RunInstance run, ServerPlayer owner) {
        return run.phase() == RunPhase.ACTIVE && run.hasEntered(owner.getUUID()) && owner.isAlive()
                && owner.gameMode.getGameModeForPlayer() != GameType.SPECTATOR;
    }

    private void drive(Pet pet, FamiliarEntity entity, ServerPlayer owner) {
        if (entity.level() != owner.level() || entity.distanceToSqr(owner) > TELEPORT_DISTANCE * TELEPORT_DISTANCE) {
            Vec3 at = beside(owner);
            if (entity.level() == owner.level()) {
                entity.teleportTo(at.x, at.y, at.z);
                entity.getNavigation().stop();
            } else {
                // Autre dimension (sortie ratée) : on repart de zéro près du maître.
                discard(pet);
                spawn(pet);
                return;
            }
        }
        if (pet.biteReady > 0) {
            pet.biteReady--;
        }
        if (pet.recallLeft > 0) {
            if (--pet.recallLeft == 0) {
                entity.recalled(false);
            }
            pet.target = null;
            follow(pet, entity, owner);
            return;
        }
        Mob target = choose(pet, entity, owner);
        pet.target = target;
        entity.setTarget(target);
        if (target == null) {
            follow(pet, entity, owner);
            return;
        }
        double reach = BITE_REACH + target.getBbWidth() / 2;
        if (entity.distanceToSqr(target) <= reach * reach) {
            entity.getNavigation().stop();
            entity.getLookControl().setLookAt(target, 30, 30);
            if (pet.biteReady <= 0) {
                bite(pet, entity, target, pet.damage);
            }
        } else if (--pet.repath <= 0) {
            pet.repath = 5;
            entity.getNavigation().moveTo(target, 1.25);
        }
    }

    private void bite(Pet pet, FamiliarEntity entity, Mob target, float damage) {
        pet.biteReady = BITE_COOLDOWN;
        // Ni gênée par l'invulnérabilité laissée par un coup du maître, ni source d'une nouvelle invulnérabilité :
        // l'arc et le familier frappent chacun à leur rythme.
        int invulnerable = target.invulnerableTime;
        target.invulnerableTime = 0;
        target.hurt(biteSource(entity, pet.owner.player), damage);
        target.invulnerableTime = invulnerable;
        entity.bit();
        fx.attackFx(pet.owner.run, pet.owner.player, BITE, SkillFx.IMPACT, target.getX(),
                target.getY() + target.getBbHeight() * 0.5, target.getZ(), entity.getId() * 31L + entity.tickCount,
                true);
    }

    /**
     * Morsure : coup de mob porté par le familier, le maître en cause (butin, quêtes et marque lui reviennent), sans
     * les effets de son équipement ni de ses talents ({@link GearEffects}).
     */
    public static DamageSource biteSource(FamiliarEntity familiar, ServerPlayer owner) {
        // Ordre réel : entité directe puis cause (les noms des paramètres du mapping sont inversés).
        return familiar.damageSources().source(DamageTypes.MOB_ATTACK, familiar, owner);
    }

    /** Vrai pour une morsure de familier. */
    public static boolean isBite(DamageSource source) {
        return source.getDirectEntity() instanceof FamiliarEntity && source.is(DamageTypes.MOB_ATTACK);
    }

    private static void follow(Pet pet, FamiliarEntity entity, ServerPlayer owner) {
        entity.setTarget(null);
        double d = entity.distanceToSqr(owner);
        if (d > FOLLOW_DISTANCE * FOLLOW_DISTANCE) {
            if (--pet.repath <= 0) {
                pet.repath = 10;
                entity.getNavigation().moveTo(owner, d > 64 ? 1.4 : 1.1);
            }
        } else {
            entity.getNavigation().stop();
            entity.getLookControl().setLookAt(owner, 20, 20);
        }
    }

    /** Cible : ordre en cours, puis dernier mob frappé par le maître, puis le plus proche du maître. */
    private static Mob choose(Pet pet, FamiliarEntity entity, ServerPlayer owner) {
        RunInstance run = pet.owner.run;
        if (pet.ordered != null && !valid(run, pet.ordered, owner)) {
            pet.ordered = null;
        }
        if (pet.ordered != null) {
            return pet.ordered;
        }
        if (pet.struck != null && !valid(run, pet.struck, owner)) {
            pet.struck = null;
        }
        if (pet.struck != null) {
            return pet.struck;
        }
        if (pet.target != null && valid(run, pet.target, owner)) {
            return pet.target;
        }
        if ((entity.tickCount + entity.getId()) % 10 != 0) {
            return null;
        }
        Mob best = null;
        double bestD = AGGRO_RADIUS * AGGRO_RADIUS;
        for (Mob mob : SkillEffects.enemies(run, owner.serverLevel(), owner.getBoundingBox().inflate(AGGRO_RADIUS))) {
            double d = mob.distanceToSqr(owner);
            if (d <= bestD && Turrets.sees(entity, mob)) {
                bestD = d;
                best = mob;
            }
        }
        return best;
    }

    private static boolean valid(RunInstance run, Mob mob, ServerPlayer owner) {
        return !mob.isRemoved() && mob.level() == owner.level() && SkillEffects.isEnemy(run, mob)
                && mob.distanceToSqr(owner) <= LEASH * LEASH;
    }

    // ---------------------------------------------------------------- ordres

    /** Le maître a blessé un mob de la partie : le familier s'y met s'il n'a pas d'ordre. */
    void struck(ServerPlayer owner, Mob mob) {
        Pet pet = pets.get(owner.getUUID());
        if (pet != null && pet.entity != null && pet.recallLeft == 0 && SkillEffects.isEnemy(pet.owner.run, mob)) {
            pet.struck = mob;
        }
    }

    /** Commande du maître : attaque le mob visé ({@code recall} faux) ou revient au pied. */
    Answer command(ServerPlayer owner, boolean recall) {
        Pet pet = pets.get(owner.getUUID());
        if (pet == null || !ready(pet.owner.run, owner)) {
            return pet == null ? Answer.NO_FAMILIAR : Answer.NOT_ACTIVE;
        }
        if (pet.entity == null) {
            return Answer.NO_FAMILIAR;
        }
        if (recall) {
            pet.ordered = null;
            pet.struck = null;
            pet.target = null;
            pet.recallLeft = RECALL_TICKS;
            pet.entity.recalled(true);
            pet.repath = 0;
            return Answer.OK;
        }
        Mob mob = aimed(pet.owner, COMMAND_RANGE);
        if (mob == null) {
            return Answer.NO_TARGET;
        }
        order(pet, mob);
        return Answer.OK;
    }

    private static void order(Pet pet, Mob mob) {
        pet.ordered = mob;
        pet.recallLeft = 0;
        pet.repath = 0;
        if (pet.entity != null) {
            pet.entity.recalled(false);
        }
    }

    /** Mob visé par le regard du joueur, arrêté par les blocs. */
    static Mob aimed(SkillState state, double range) {
        ServerPlayer player = state.player;
        Vec3 from = player.getEyePosition();
        Vec3 to = SkillEffects.reach(player, range);
        EntityHitResult hit = SkillEffects.aim(state, from, to);
        return hit != null && hit.getEntity() instanceof Mob mob ? mob : null;
    }

    /** Vrai si le joueur a un familier présent (pas tombé). */
    boolean alive(UUID owner) {
        Pet pet = pets.get(owner);
        return pet != null && pet.entity != null && pet.entity.isAlive();
    }

    /**
     * Bond : le familier saute sur le mob visé (à défaut sa cible du moment), mord fort et l'entrave. Rend le point
     * d'impact, ou {@code null} sans familier ni cible.
     */
    Vec3 pounce(SkillState state, SkillDefinition skill) {
        Pet pet = pets.get(state.player.getUUID());
        if (pet == null || pet.entity == null) {
            return null;
        }
        Mob mob = aimed(state, skill.param("range"));
        if (mob == null) {
            mob = pet.target;
        }
        if (mob == null || !SkillEffects.isEnemy(state.run, mob)) {
            return null;
        }
        FamiliarEntity entity = pet.entity;
        Vec3 from = entity.position();
        Vec3 away = from.subtract(mob.position());
        away = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize().scale(mob.getBbWidth() / 2 + 0.6);
        Vec3 land = mob.position().add(away);
        if (entity.level().noCollision(entity, entity.getDimensions(entity.getPose()).makeBoundingBox(land))) {
            entity.teleportTo(land.x, land.y, land.z);
        }
        entity.pounced();
        order(pet, mob);
        bite(pet, entity, mob, (float) skill.param("damage") * (float) pet.owner.talents.familiar().damageFactor());
        mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, skill.ticks("duration_seconds"),
                (int) skill.param("amplifier")), state.player);
        return new Vec3(mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ());
    }

    /** Marque posée : le familier traque la cible. */
    void hunt(ServerPlayer owner, Mob mob) {
        Pet pet = pets.get(owner.getUUID());
        if (pet != null) {
            order(pet, mob);
        }
    }

    // ---------------------------------------------------------------- lecture (HUD, tests)

    /** Familier présent d'un joueur, ou {@code null}. */
    public FamiliarEntity of(UUID owner) {
        Pet pet = pets.get(owner);
        return pet == null ? null : pet.entity;
    }

    /** Ticks avant le retour d'un familier tombé ; -1 s'il est présent ou si le joueur n'en a pas. */
    public int respawnLeft(UUID owner) {
        Pet pet = pets.get(owner);
        return pet == null || pet.entity != null ? -1 : Math.max(0, pet.respawnLeft);
    }

    /** Délai total de retour du familier d'un joueur, en ticks (0 sans familier). */
    public int respawnTotal(UUID owner) {
        Pet pet = pets.get(owner);
        return pet == null ? 0 : pet.respawnTicks;
    }

    /** Vrai si le joueur mène un familier dans une partie (présent ou en attente de retour). */
    public boolean has(UUID owner) {
        return pets.containsKey(owner);
    }

    /** Cible actuelle du familier d'un joueur, ou {@code null}. */
    public Entity target(UUID owner) {
        Pet pet = pets.get(owner);
        return pet == null ? null : pet.target;
    }

    /** Nombre de familiers présents dans une partie. */
    public int count(RunInstance run) {
        int n = 0;
        for (Pet pet : pets.values()) {
            if (pet.owner.run == run && pet.entity != null) {
                n++;
            }
        }
        return n;
    }
}
