package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.AttackStyle;
import com.arcadia.dungeon.core.clazz.BasicAttack;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.KitEntry;
import com.arcadia.dungeon.core.clazz.PassiveEffect;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.clazz.SkillEffect;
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
    private static final ResourceLocation[] MODIFIERS = {HEALTH, ARMOR, KNOCKBACK};

    private final DataRegistry<ClassDefinition> classes;
    private final Map<UUID, SkillState> states = new HashMap<>();
    private final Turrets turrets = new Turrets();
    private final Missiles missiles = new Missiles();
    private final Combos combos = new Combos();
    private SkillFxSink fx = SkillFxSink.NONE;

    public SkillService(DataRegistry<ClassDefinition> classes) {
        this.classes = classes;
    }

    /** Branche l'envoi des effets visuels ; {@code null} le coupe. */
    public void useFx(SkillFxSink sink) {
        this.fx = sink == null ? SkillFxSink.NONE : sink;
        turrets.useFx(this.fx);
        missiles.useFx(this.fx);
        combos.useFx(this.fx);
    }

    public Optional<SkillState> state(UUID player) {
        return Optional.ofNullable(states.get(player));
    }

    public Turrets turrets() {
        return turrets;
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
        SkillState state = new SkillState(run, player, definition, level);
        states.put(player.getUUID(), state);
        giveKit(player, definition);
        applyStats(player, definition, level);
        player.setHealth(player.getMaxHealth());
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
            if (state.chargeTicks > 0) {
                SkillDefinition skill = chargeSkill(state.definition);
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
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        turrets.remove(run, null);
        missiles.remove(run, null);
    }

    /** Arrêt du serveur : plus aucune référence vers des joueurs ou des entités. */
    public void clear() {
        turrets.clear();
        missiles.clear();
        combos.clear();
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
        SkillDefinition skill = state.definition.skill(slot);
        if (state.energy < skill.cost()) {
            return SkillAnswer.NO_ENERGY;
        }
        state.energy -= skill.cost();
        state.cooldowns[slot] = state.definition.cooldownTicks(slot);
        Vec3 impact = SkillEffects.play(this, state, skill, turrets);
        fx.skillCast(state.run, player, skill);
        if (impact != null) {
            fx.skillImpact(state.run, player, skill, impact.x, impact.y, impact.z);
        }
        return SkillAnswer.OK;
    }

    // ---------------------------------------------------------------- attaques de base

    /**
     * Sort de base de l'objet tenu (clic droit du bâton) : seulement en partie active, pour la classe dont
     * l'attaque de base est un missile ; énergie et recharge vérifiées ici, jamais par le client.
     *
     * @param itemCooldown ticks de recharge déjà affichés par l'objet (recharge vanilla de l'objet)
     */
    public SkillAnswer castMissile(ServerPlayer player, boolean itemCooldown) {
        SkillState state = states.get(player.getUUID());
        if (state == null || state.run.phase() != RunPhase.ACTIVE || !state.run.hasEntered(player.getUUID())
                || player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
            return SkillAnswer.NOT_ACTIVE;
        }
        BasicAttack attack = state.definition.basicAttack().orElse(null);
        if (attack == null || attack.style() != AttackStyle.MISSILE) {
            return SkillAnswer.WRONG_CLASS;
        }
        long now = player.level().getGameTime();
        if (itemCooldown || now < state.basicReadyAt
                || missiles.inFlight(player.getUUID()) >= Missiles.MAX_PER_PLAYER) {
            return SkillAnswer.COOLDOWN;
        }
        double cost = attack.param("cost");
        if (state.energy < cost) {
            return SkillAnswer.NO_ENERGY;
        }
        state.energy -= cost;
        state.basicReadyAt = now + attack.ticks("cooldown_seconds");
        missiles.launch(state, (float) attack.damageAt(state.level), attack.param("range"));
        return SkillAnswer.OK;
    }

    /** Recharge du sort de base en ticks (pour l'affichage de l'objet), 0 sans missile. */
    public int missileCooldownTicks(ServerPlayer player) {
        SkillState state = states.get(player.getUUID());
        return state == null ? 0 : state.definition.basicAttack()
                .filter(attack -> attack.style() == AttackStyle.MISSILE)
                .map(attack -> attack.ticks("cooldown_seconds")).orElse(0);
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

    private static void add(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** Retire tous les modificateurs du mod, qu'un état existe ou non. */
    public static void removeStats(ServerPlayer player) {
        for (ResourceLocation id : MODIFIERS) {
            for (Holder<Attribute> attribute : List.of(Attributes.MAX_HEALTH, Attributes.ARMOR,
                    Attributes.KNOCKBACK_RESISTANCE)) {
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
        for (Holder<Attribute> attribute : List.of(Attributes.MAX_HEALTH, Attributes.ARMOR,
                Attributes.KNOCKBACK_RESISTANCE)) {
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

    private static SkillDefinition chargeSkill(ClassDefinition definition) {
        for (SkillDefinition skill : definition.skills()) {
            if (skill.effect() == SkillEffect.CHARGE) {
                return skill;
            }
        }
        return null;
    }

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
