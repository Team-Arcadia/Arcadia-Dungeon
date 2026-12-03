package com.arcadia.dungeon.client.mixin;

import com.arcadia.dungeon.client.fx.BossIntro;
import com.arcadia.dungeon.client.mist.MistClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Caméra pilotée (voyage dans la brume, introduction mise en scène d'un boss) : position et regard remplacés après
 * le calcul vanilla.
 */
@Mixin(Camera.class)
public abstract class CameraMistMixin {

    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void arcadia$mistCamera(BlockGetter level, Entity entity, boolean thirdPerson, boolean mirror,
                                    float partial, CallbackInfo ci) {
        double[] pose = MistClient.cameraPose(partial);
        if (pose == null) {
            // Introduction mise en scène d'un boss : même pilotage, le calcul vanilla sert au retour vers le joueur.
            Camera self = (Camera) (Object) this;
            pose = BossIntro.cameraPose(partial, self.getPosition().x, self.getPosition().y, self.getPosition().z,
                    self.getYRot(), self.getXRot());
        }
        if (pose != null) {
            setPosition(pose[0], pose[1], pose[2]);
            setRotation((float) pose[3], (float) pose[4]);
            if (pose[5] > 0) {
                detached = true;
            }
        }
    }
}
