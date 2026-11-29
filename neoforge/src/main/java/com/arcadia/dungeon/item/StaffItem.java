package com.arcadia.dungeon.item;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.skill.SkillAnswer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Bâton du Mage : clic droit = missile arcanique. Le client ne décide rien (pas même le geste) : le serveur vérifie
 * partie, classe, énergie et recharge, lance le missile et annonce la pose ; un refus s'affiche au-dessus de la
 * barre d'objets.
 */
public class StaffItem extends ClassItem {

    public StaffItem(Properties properties, int color) {
        super(properties, color);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer server)) {
            return InteractionResultHolder.consume(stack);
        }
        SkillAnswer answer = ArcadiaDungeon.skills().castMissile(server, server.getCooldowns().isOnCooldown(this));
        if (answer.ok()) {
            server.getCooldowns().addCooldown(this, ArcadiaDungeon.skills().missileCooldownTicks(server));
            return InteractionResultHolder.consume(stack);
        }
        if (answer != SkillAnswer.COOLDOWN) {
            server.displayClientMessage(answer.message(), true);
        }
        return InteractionResultHolder.fail(stack);
    }
}
