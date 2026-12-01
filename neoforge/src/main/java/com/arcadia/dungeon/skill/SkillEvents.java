package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Branchement des compétences : pas de dégâts entre alliés, enchaînements des armes, restes de tourelles,
 * commande de test.
 */
public final class SkillEvents {

    private SkillEvents() {}

    public static void register(IEventBus bus, SkillService skills) {
        List<Entity> leftovers = new ArrayList<>();
        bus.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, Probe.timed(Probe.Site.SKILL_EVENT, event -> {
            if (isFriendlyFire(skills, event.getEntity(), event.getSource())) {
                event.setCanceled(true);
            }
        }));
        // Enchaînements : le coup vanilla est compté avant ses dégâts, puis le bonus du dernier coup s'y ajoute.
        bus.addListener(AttackEntityEvent.class, Probe.timed(Probe.Site.SKILL_EVENT, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                skills.meleeHit(player, event.getTarget());
            }
        }));
        bus.addListener(LivingIncomingDamageEvent.class, Probe.timed(Probe.Site.SKILL_EVENT, event -> {
            DamageSource source = event.getSource();
            if (source.getEntity() instanceof ServerPlayer player && source.getDirectEntity() == player
                    && source.is(DamageTypes.PLAYER_ATTACK)) {
                float bonus = skills.takeComboBonus(player, event.getEntity());
                if (bonus > 0) {
                    event.setAmount(event.getAmount() + bonus);
                }
            }
        }));
        // Chasseur : le familier suit les coups de son maître ; une cible marquée prend plus.
        bus.addListener(LivingIncomingDamageEvent.class, Probe.timed(Probe.Site.SKILL_EVENT, event -> {
            if (!event.isCanceled() && event.getSource().getEntity() instanceof ServerPlayer player
                    && event.getEntity() != player) {
                double factor = skills.struck(player, event.getEntity());
                if (factor != 1) {
                    event.setAmount((float) (event.getAmount() * factor));
                }
            }
        }));
        // Équipement de donjon : après les bonus d'enchaînement, sur les coups encore valables.
        bus.addListener(EventPriority.LOW, LivingIncomingDamageEvent.class, Probe.timed(Probe.Site.SKILL_EVENT, event -> {
            if (!event.isCanceled() && event.getSource().getEntity() instanceof ServerPlayer player) {
                event.setAmount(GearEffects.outgoing(skills, event.getEntity(), event.getSource(), event.getAmount(),
                        player.getRandom().nextInt(100)));
            }
        }));
        bus.addListener(EventPriority.LOW, LivingDeathEvent.class, Probe.timed(Probe.Site.SKILL_EVENT, event -> {
            if (!event.isCanceled() && !event.getEntity().level().isClientSide()) {
                GearEffects.killed(skills, event.getEntity(), event.getSource());
            }
        }));
        // Une tourelle relue du disque vient d'une partie perdue : jamais annulée, retirée au tick suivant.
        bus.addListener(EntityJoinLevelEvent.class, Probe.timed(Probe.Site.SKILL_EVENT, event -> {
            if (event.loadedFromDisk() && Turrets.isTurret(event.getEntity())) {
                leftovers.add(event.getEntity());
            }
        }));
        bus.addListener(ServerTickEvent.Post.class, Probe.timed(Probe.Site.SKILL_TICK, event -> {
            if (!leftovers.isEmpty()) {
                leftovers.forEach(Entity::discard);
                leftovers.clear();
            }
        }));
        bus.addListener((ServerStoppedEvent event) -> {
            leftovers.clear();
            skills.clear();
        });
        bus.addListener((RegisterCommandsEvent event) -> registerCommand(event.getDispatcher(), skills));
    }

    /** Vrai si un joueur d'une partie est frappé par un allié de la même partie (ou sa tourelle). */
    public static boolean isFriendlyFire(SkillService skills, LivingEntity victim, DamageSource source) {
        return victim instanceof ServerPlayer target && source.getEntity() instanceof ServerPlayer attacker
                && attacker != target && skills.sameRun(attacker.getUUID(), target.getUUID());
    }

    /** {@code /arcadia_dungeon admin skill <0|1>} : utilise une compétence comme le ferait la touche. */
    static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher, SkillService skills) {
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("admin")
                        .requires(com.arcadia.dungeon.server.ModPermissions.command(
                                com.arcadia.dungeon.server.ModPermissions.ADMIN))
                        .then(Commands.literal("skill")
                                .then(Commands.argument("slot", IntegerArgumentType.integer(0, 1))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            SkillAnswer answer = skills.use(player,
                                                    IntegerArgumentType.getInteger(context, "slot"));
                                            if (answer.ok()) {
                                                context.getSource().sendSuccess(() -> Component.translatable(
                                                        ArcadiaDungeon.MOD_ID + ".skill.used"), false);
                                                return 1;
                                            }
                                            context.getSource().sendFailure(answer.message());
                                            return 0;
                                        })))));
    }
}
