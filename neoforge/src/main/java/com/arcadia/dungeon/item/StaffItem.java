package com.arcadia.dungeon.item;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.skill.SkillAnswer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Bâton du Mage : clic droit = missile arcanique, lâché au relâchement du bouton ; maintenu au moins
 * {@link SkillTimelines#MISSILE_CHARGE} ticks, c'est un tir chargé. Le client ne décide rien (pas même le geste) :
 * la durée de maintien est celle que compte le serveur (utilisation d'objet vanilla), qui vérifie partie, classe,
 * énergie et recharge, lance le missile et annonce la pose ; un refus s'affiche au-dessus de la barre d'objets.
 */
public class StaffItem extends ClassItem {

    /** Maintien maximal (comme un arc) : la charge plafonne bien avant. */
    static final int USE_DURATION = 72000;

    public StaffItem(Properties properties, int color) {
        super(properties, color);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            // Refus immédiats (hors partie, autre classe) : rien à charger.
            SkillAnswer answer = ArcadiaDungeon.skills().canCastMissile(server);
            if (!answer.ok()) {
                server.displayClientMessage(answer.message(), true);
                return InteractionResultHolder.fail(stack);
            }
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof ServerPlayer server) {
            release(server, getUseDuration(stack, entity) - timeLeft);
        }
    }

    /** Fin du maintien après {@code held} ticks : tir simple ou chargé (public pour les tests). */
    public SkillAnswer release(ServerPlayer server, int held) {
        SkillAnswer answer = ArcadiaDungeon.skills().castMissile(server, server.getCooldowns().isOnCooldown(this),
                Math.max(0, held));
        if (answer.ok()) {
            server.getCooldowns().addCooldown(this, ArcadiaDungeon.skills().missileCooldownTicks(server));
        } else if (answer != SkillAnswer.COOLDOWN) {
            server.displayClientMessage(answer.message(), true);
        }
        return answer;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        // Pas de pose vanilla : la pose du mod vient du serveur au lancer, la charge est dessinée par client.fx.
        return UseAnim.NONE;
    }
}
