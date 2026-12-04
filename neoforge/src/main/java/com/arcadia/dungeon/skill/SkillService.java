package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.AttackStyle;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.core.clazz.BasicAttack;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.KitEntry;
import com.arcadia.dungeon.core.clazz.PassiveEffect;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.clazz.SkillEffect;
import com.arcadia.dungeon.core.gear.GearBonuses;
import com.arcadia.dungeon.core.talent.TalentLoadout;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Compétences de classe : kit et stats de niveau à l'entrée, retirés à la sortie ; énergie,
 * recharges et effets. Utilisables seulement par un joueur entré dans une partie active.
 */
public final class SkillService implements RunListener {

    public static final ResourceLocation HEALTH = ArcadiaDungeon.id("class_health");
    public static final ResourceLocation ARMOR = ArcadiaDungeon.id("class_armor");
    public static final ResourceLocation KNOCKBACK = ArcadiaDungeon.id("class_knockback");
    public static final ResourceLocation GEAR_HEALTH = ArcadiaDungeon.id("gear_health");
    public static final ResourceLocation GEAR_SPEED = ArcadiaDungeon.id("gear_speed");
    public static final ResourceLocation TALENT_HEALTH = ArcadiaDungeon.id("talent_health");
    private static final ResourceLocation[] MODIFIERS = {HEALTH, ARMOR, KNOCKBACK, GEAR_HEALTH, GEAR_SPEED,
            TALENT_HEALTH};
    private static final List<Holder<Attribute>> ATTRIBUTES = List.of(Attributes.MAX_HEALTH, Attributes.ARMOR,
            Attributes.KNOCKBACK_RESISTANCE, Attributes.MOVEMENT_SPEED);

    /** Bonus de l'équipement de donjon d'un joueur pour une classe. */
    @FunctionalInterface
    public interface GearSource {
        GearSource NONE = (player, classId) -> GearBonuses.NONE;

        GearBonuses bonuses(ServerPlayer player, String classId);
    }

    /** Talents d'un joueur pour une classe, pris à l'entrée. */
    @FunctionalInterface
    public interface TalentSource {
        TalentSource NONE = (player, definition) -> TalentLoadout.base(definition);

        TalentLoadout loadout(ServerPlayer player, ClassDefinition definition);
    }

    private final DataRegistry<ClassDefinition> classes;
    private final Map<UUID, SkillState> states = new HashMap<>();
    private final Turrets turrets = new Turrets();
    private final Missiles missiles = new Missiles();
    private final Combos combos = new Combos();
    private final Familiars familiars = new Familiars();
    private final HunterMarks marks = new HunterMarks();
    private SkillFxSink fx = SkillFxSink.NONE;
    private GearSource gear = GearSource.NONE;
    private TalentSource talents = TalentSource.NONE;
    /** Compétence lancée (quêtes). */
    private java.util.function.BiConsumer<ServerPlayer, String> used = (player, skill) -> {};

    public SkillService(DataRegistry<ClassDefinition> classes) {
        this.classes = classes;
    }

    /** Branche l'envoi des effets visuels ; {@code null} le coupe. */
    public void useFx(SkillFxSink sink) {
        this.fx = sink == null ? SkillFxSink.NONE : sink;
        turrets.useFx(this.fx);
        missiles.useFx(this.fx);
        combos.useFx(this.fx);
        familiars.useFx(this.fx);
    }

    /** Branche l'équipement de donjon ; {@code null} le coupe. */
    public void useGear(GearSource source) {
        this.gear = source == null ? GearSource.NONE : source;
    }

    /** Branche un observateur des compétences lancées (identifiant de l'effet) ; {@code null} le coupe. */
    public void useObserver(java.util.function.BiConsumer<ServerPlayer, String> observer) {
        this.used = observer == null ? (player, skill) -> {} : observer;
    }

    /** Branche les talents ; {@code null} les coupe. */
    public void useTalents(TalentSource source) {
        this.talents = source == null ? TalentSource.NONE : source;
    }

    public Optional<SkillState> state(UUID player) {
        return Optional.ofNullable(states.get(player));
    }

    public Turrets turrets() {
        return turrets;
    }

    /** Familiers des Chasseurs (lecture pour le HUD et les tests). */
    public Familiars familiars() {
        return familiars;
    }

    HunterMarks marks() {
        return marks;
    }

    // ---------------------------------------------------------------- cycle de vie

    @Override
    public void playerEntered(RunInstance run, ServerPlayer player) {
        String classId = run.run().player(player.getUUID()).map(RunPlayer::classId).orElse(null);
        ClassDefinition definition = classId == null ? null : classes.get(classId).orElse(null);
        if (definition == null) {
            ArcadiaDungeon.LOGGER.error("Classe introuvable à l'entrée : joueur={} classe={}",
                    player.getGameProfile().getName(), classId);
            return;
        }
        int level = ProfileStore.get(player.server).get(player.getUUID()).level(definition.id());
        GearBonuses bonuses = gear.bonuses(player, definition.id());
        TalentLoadout loadout = talents.loadout(player, definition);
        SkillState state = new SkillState(run, player, definition, level, bonuses, loadout);
        states.put(player.getUUID(), state);
        giveKit(player, definition);
        applyStats(player, definition, level);
        applyGear(player, bonuses);
        if (loadout.health() > 0) {
            add(player, Attributes.MAX_HEALTH, TALENT_HEALTH, loadout.health());
        }
        player.setHealth(player.getMaxHealth());
        familiars.enter(state);
    }

    @Override
    public void playerRespawned(RunInstance run, ServerPlayer player) {
        player.setHealth(player.getMaxHealth());
        SkillState state = states.get(player.getUUID());
        if (state != null) {
            state.chargeTicks = 0;
        }
    }

    @Override
    public void playerLeaving(RunInstance run, ServerPlayer player) {
        SkillState state = states.remove(player.getUUID());
        turrets.remove(run, player.getUUID());
        missiles.remove(run, player.getUUID());
        familiars.remove(run, player.getUUID());
        marks.remove(run, player.getUUID());
        combos.forget(player.getUUID());
        removeStats(player);
        if (state == null) {
            return;
        }
        // Les effets donnés par les compétences partent avec l'état restauré ; rien d'autre à rendre.
    }

    @Override
    public void tick(RunInstance run) {
        for (SkillState state : states.values()) {
            if (state.run != run) {
                continue;
            }
            state.tick();
            if (state.meteorTicks > 0 && --state.meteorTicks == 0) {
                SkillEffects.meteorLand(state, fx);
            }
            if (state.chargeTicks > 0) {
                SkillDefinition skill = state.talents.active(SkillEffect.CHARGE);
                if (skill != null) {
                    SkillEffects.chargeTick(state, skill);
                    if (state.chargeTicks == 0) {
                        // Arrivée : onde de choc côté client.
                        fx.skillImpact(run, state.player, skill, state.player.getX(), state.player.getY(),
                                state.player.getZ());
                    }
                } else {
                    state.chargeTicks = 0;
                }
            }
        }
        turrets.tick(run);
        missiles.tick(run);
        int probe = com.arcadia.dungeon.perf.Probe.enter(com.arcadia.dungeon.perf.Probe.Site.FAMILIARS);
        try {
            familiars.tick(run);
        } finally {
            com.arcadia.dungeon.perf.Probe.exit(probe);
        }
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        turrets.remove(run, null);
        missiles.remove(run, null);
        familiars.remove(run, null);
        marks.remove(run, null);
    }

    /** Arrêt du serveur : plus aucune référence vers des joueurs ou des entités. */
    public void clear() {
        turrets.clear();
        missiles.clear();
        combos.clear();
        familiars.clear();
        marks.clear();
        states.clear();
    }

    // ---------------------------------------------------------------- utilisation

    public SkillAnswer use(ServerPlayer player, int slot) {
        if (slot < 0 || slot >= ClassDefinition.SKILL_SLOTS) {
            return SkillAnswer.BAD_SLOT;
        }
        SkillState state = states.get(player.getUUID());
        if (state == null || state.run.phase() != RunPhase.ACTIVE || !state.run.hasEntered(player.getUUID())
                || player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
            return SkillAnswer.NOT_ACTIVE;
        }
        if (state.cooldowns[slot] > 0) {
            return SkillAnswer.COOLDOWN;
        }
        SkillDefinition skill = state.skill(slot);
        if (state.energy < skill.cost()) {
            return SkillAnswer.NO_ENERGY;
        }
        SkillAnswer needs = needs(state, skill);
        if (!needs.ok()) {
            return needs;
        }
        state.energy -= skill.cost();
        state.cooldowns[slot] = state.cooldownMax(slot);
        // Action composée liée à la compétence (lot FX3) : en remplacement, ni l'effet codé ni ses visuels.
        if (!Actions.skillCast(player, state.run, skill.effect().id())) {
            Vec3 impact = SkillEffects.play(this, state, skill, turrets);
            fx.skillCast(state.run, player, skill);
            if (impact != null) {
                fx.skillImpact(state.run, player, skill, impact.x, impact.y, impact.z);
            }
        }
        used.accept(player, skill.effect().id());
        return SkillAnswer.OK;
    }

    /** Ce qu'exigent le bond (un familier présent, une cible) et la marque (une cible) ; rien n'est dépensé sinon. */
    private SkillAnswer needs(SkillState state, SkillDefinition skill) {
        if (skill.effect() == SkillEffect.POUNCE) {
            if (!familiars.alive(state.player.getUUID())) {
                return SkillAnswer.NO_FAMILIAR;
            }
            if (Familiars.aimed(state, skill.param("range")) == null
                    && familiars.target(state.player.getUUID()) == null) {
                return SkillAnswer.NO_TARGET;
            }
        } else if (skill.effect() == SkillEffect.MARK && Familiars.aimed(state, skill.param("range")) == null) {
            return SkillAnswer.NO_TARGET;
        }
        return SkillAnswer.OK;
    }

    /** Commande du familier (touche du Chasseur) : attaque le mob visé, ou rappel. */
    public Familiars.Answer commandFamiliar(ServerPlayer player, boolean recall) {
        SkillState state = states.get(player.getUUID());
        if (state == null || state.run.phase() != RunPhase.ACTIVE || !state.run.hasEntered(player.getUUID())) {
            return Familiars.Answer.NOT_ACTIVE;
        }
        return familiars.command(player, recall);
    }

    /** Un joueur en partie a blessé un mob : son familier peut s'y mettre ; facteur de marque des dégâts. */
    public double struck(ServerPlayer player, LivingEntity victim) {
        SkillState state = states.get(player.getUUID());
        if (state == null) {
            return 1;
        }
        if (victim instanceof net.minecraft.world.entity.Mob mob) {
            familiars.struck(player, mob);
        }
        return marks.factor(state.run, victim);
    }

    // ---------------------------------------------------------------- attaques de base

    /**
     * Sort de base de l'objet tenu (clic droit du bâton) : seulement en partie active, pour la classe dont
     * l'attaque de base est un missile ; énergie et recharge vérifiées ici, jamais par le client.
     *
     * @param itemCooldown ticks de recharge déjà affichés par l'objet (recharge vanilla de l'objet)
     */
    public SkillAnswer castMissile(ServerPlayer player, boolean itemCooldown) {
        return castMissile(player, itemCooldown, 0);
    }

    /**
     * Comme {@link #castMissile(ServerPlayer, boolean)}, après {@code heldTicks} ticks de clic droit maintenu
     * (compté par le serveur, jamais par le client) : à partir de {@link SkillTimelines#MISSILE_CHARGE}, tir chargé
     * (dégâts × {@code charge_multiplier}, coût {@code charge_cost}, éclat de {@code charge_radius} blocs). Un tir
     * chargé sans assez d'énergie est refusé (pas de repli sur le tir simple : le joueur voit le refus).
     */
    public SkillAnswer castMissile(ServerPlayer player, boolean itemCooldown, int heldTicks) {
        SkillAnswer allowed = canCastMissile(player);
        if (!allowed.ok()) {
            return allowed;
        }
        SkillState state = states.get(player.getUUID());
        BasicAttack attack = state.definition.basicAttack().orElseThrow();
        long now = player.level().getGameTime();
        if (itemCooldown || now < state.basicReadyAt
                || missiles.inFlight(player.getUUID()) >= Missiles.MAX_PER_PLAYER) {
            return SkillAnswer.COOLDOWN;
        }
        boolean charged = heldTicks >= SkillTimelines.MISSILE_CHARGE;
        double cost = attack.param(charged ? "charge_cost" : "cost");
        if (state.energy < cost) {
            return SkillAnswer.NO_ENERGY;
        }
        state.energy -= cost;
        state.basicReadyAt = now + state.gear.cooldownTicks(attack.ticks("cooldown_seconds"));
        float damage = (float) attack.damageAt(state.level);
        if (charged) {
            missiles.launch(state, damage * (float) attack.param("charge_multiplier"), attack.param("range"), true,
                    attack.param("charge_radius"));
        } else {
            missiles.launch(state, damage, attack.param("range"), false, 0);
        }
        return SkillAnswer.OK;
    }

    /**
     * Le joueur peut-il commencer à charger le bâton ? Seulement en partie active, entré, hors spectateur, pour une
     * classe dont l'attaque de base est un missile ({@link SkillAnswer#OK}, sinon le refus à afficher).
     */
    public SkillAnswer canCastMissile(ServerPlayer player) {
        SkillState state = states.get(player.getUUID());
        if (state == null || state.run.phase() != RunPhase.ACTIVE || !state.run.hasEntered(player.getUUID())
                || player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
            return SkillAnswer.NOT_ACTIVE;
        }
        BasicAttack attack = state.definition.basicAttack().orElse(null);
        return attack == null || attack.style() != AttackStyle.MISSILE ? SkillAnswer.WRONG_CLASS : SkillAnswer.OK;
    }

    /** Recharge du sort de base en ticks (pour l'affichage de l'objet), 0 sans missile. */
    public int missileCooldownTicks(ServerPlayer player) {
        SkillState state = states.get(player.getUUID());
        return state == null ? 0 : state.definition.basicAttack()
                .filter(attack -> attack.style() == AttackStyle.MISSILE)
                .map(attack -> state.gear.cooldownTicks(attack.ticks("cooldown_seconds"))).orElse(0);
    }

    /**
     * Coup de corps à corps vanilla d'un joueur en partie (avant les dégâts) : rang dans l'enchaînement, ou -1 si
     * le coup ne compte pas (hors partie, autre arme, cible qui n'est pas un mob de la partie).
     */
    public int meleeHit(ServerPlayer player, Entity target) {
        return meleeHit(player, target, player.getAttackStrengthScale(0.5f));
    }

    /** Idem avec la force d'attaque vanilla donnée (0 à 1) ; les tests s'en servent. */
    public int meleeHit(ServerPlayer player, Entity target, float strength) {
        SkillState state = states.get(player.getUUID());
        if (state == null || state.run.phase() != RunPhase.ACTIVE || !state.run.hasEntered(player.getUUID())) {
            return -1;
        }
        return combos.hit(state, target, strength);
    }

    /** Bonus du dernier coup d'un enchaînement, consommé par les dégâts de ce coup. */
    public float takeComboBonus(ServerPlayer player, Entity target) {
        return combos.takeBonus(player.getUUID(), target.getUUID(), player.level().getGameTime());
    }

    // ---------------------------------------------------------------- kit et stats

    private static void giveKit(ServerPlayer player, ClassDefinition definition) {
        for (KitEntry entry : definition.kit()) {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.item()));
            player.getInventory().setItem(entry.slot().containerIndex(), new ItemStack(item, entry.count()));
        }
    }

    private static void applyStats(ServerPlayer player, ClassDefinition definition, int level) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.addOrUpdateTransientModifier(new AttributeModifier(HEALTH,
                    definition.stats().healthAt(level) - health.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
        }
        if (definition.passive().effect() == PassiveEffect.STURDY) {
            add(player, Attributes.ARMOR, ARMOR, definition.passive().param(PassiveEffect.ARMOR));
            add(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK,
                    definition.passive().param(PassiveEffect.KNOCKBACK_RESISTANCE));
        }
    }

    /** Vie et vitesse de l'équipement de donjon (le reste agit sur l'état des compétences et les dégâts). */
    private static void applyGear(ServerPlayer player, GearBonuses bonuses) {
        if (bonuses.health() > 0) {
            add(player, Attributes.MAX_HEALTH, GEAR_HEALTH, bonuses.health());
        }
        if (bonuses.swiftness() > 0) {
            AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                speed.addOrUpdateTransientModifier(new AttributeModifier(GEAR_SPEED, bonuses.swiftness() / 100.0,
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }
    }

    private static void add(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** Retire tous les modificateurs du mod, qu'un état existe ou non. */
    public static void removeStats(ServerPlayer player) {
        for (ResourceLocation id : MODIFIERS) {
            for (Holder<Attribute> attribute : ATTRIBUTES) {
                AttributeInstance instance = player.getAttribute(attribute);
                if (instance != null) {
                    instance.removeModifier(id);
                }
            }
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    /** Vrai si un modificateur du mod reste sur le joueur. */
    public static boolean hasStats(ServerPlayer player) {
        for (Holder<Attribute> attribute : ATTRIBUTES) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null) {
                for (ResourceLocation id : MODIFIERS) {
                    if (instance.hasModifier(id)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- outils

    /** Joueurs de la partie, entrés et non spectateurs, à portée (le lanceur compris). */
    List<ServerPlayer> alliesNear(RunInstance run, ServerPlayer caster, double radius) {
        List<ServerPlayer> allies = new ArrayList<>();
        for (SkillState state : states.values()) {
            ServerPlayer other = state.player;
            if (state.run == run && run.hasEntered(other.getUUID())
                    && other.gameMode.getGameModeForPlayer() != GameType.SPECTATOR
                    && other.level() == caster.level() && other.distanceToSqr(caster) <= radius * radius) {
                allies.add(other);
            }
        }
        if (!allies.contains(caster)) {
            allies.add(caster);
        }
        return allies;
    }

    /** Vrai si les deux joueurs sont entrés dans la même partie. */
    public boolean sameRun(UUID a, UUID b) {
        SkillState first = states.get(a);
        SkillState second = states.get(b);
        return first != null && second != null && first.run == second.run;
    }
}
