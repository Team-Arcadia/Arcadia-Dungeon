package com.arcadia.dungeon.client.mixin;

import com.arcadia.dungeon.client.anim.PlayerPoses;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Poses du joueur (coups d'arme, incantations, garde du rempart) : appliquées à la fin de
 * {@code HumanoidModel.setupAnim}, après la pose vanilla, qu'elles mélangent par un poids. NeoForge 1.21.1 n'a pas
 * d'événement après {@code setupAnim} ({@code RenderPlayerEvent.Pre} passe avant et serait écrasé), d'où ce seul
 * mixin. Injecté dans {@code HumanoidModel} et non {@code PlayerModel} : {@code PlayerModel.setupAnim} recopie
 * ensuite bras et corps sur les manches et la veste, qui suivent donc la pose. Client seulement (section
 * {@code client} de {@code arcadia_dungeon.mixins.json}). Idée reprise de God Wand (MIT, voir THIRD_PARTY.md),
 * code réécrit.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelPoseMixin {

    @Shadow
    @Final
    public ModelPart rightArm;
    @Shadow
    @Final
    public ModelPart leftArm;
    @Shadow
    @Final
    public ModelPart body;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void arcadia_dungeon$pose(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                      float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof Player player) {
            PlayerPoses.apply(player, rightArm, leftArm, body, ageInTicks - player.tickCount);
        }
    }
}
