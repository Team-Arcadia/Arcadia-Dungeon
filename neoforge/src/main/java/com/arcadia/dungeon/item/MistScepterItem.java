package com.arcadia.dungeon.item;

import com.arcadia.dungeon.mist.MistHall;
import com.arcadia.dungeon.mist.MistTravel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Sceptre de brume (opérateurs) : clic droit maintenu = charge, relâché après {@link MistTravel#CHARGE_TICKS} ticks =
 * voyage vers la salle au-dessus de la brume (ou retour, depuis la salle). Dans la salle, un clic en visant la boule
 * de cristal change sa teinte. Le serveur juge tout (permission, charge comptée par l'utilisation vanilla) ; côté
 * client, la vérification d'opérateur ne sert qu'à ne pas montrer une charge vouée au refus.
 */
public class MistScepterItem extends Item {

    static final int USE_DURATION = 72000;

    public MistScepterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean allowed = player instanceof ServerPlayer server ? MistTravel.INSTANCE.mayUse(server)
                : player.hasPermissions(2);
        if (!allowed) {
            if (player instanceof ServerPlayer server) {
                server.displayClientMessage(Component.translatable("arcadia_dungeon.mist.refused"), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (aimsAtOrb(level, player)) {
            if (player instanceof ServerPlayer server) {
                MistTravel.INSTANCE.touchOrb(server);
            }
            return InteractionResultHolder.success(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean aimsAtOrb(Level level, Player player) {
        if (level.dimension() != MistHall.KEY) {
            return false;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        return MistHall.looksAtOrb(eye.x, eye.y, eye.z, look.x, look.y, look.z, 0.4);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof ServerPlayer server) {
            MistTravel.INSTANCE.release(server, getUseDuration(stack, entity) - timeLeft);
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines,
                                net.minecraft.world.item.TooltipFlag flag) {
        lines.add(Component.translatable("item.arcadia_dungeon.mist_scepter.desc")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.translatable("item.arcadia_dungeon.mist_scepter.style." + ScepterStyle.of(stack).id())
                .withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
    }
}
