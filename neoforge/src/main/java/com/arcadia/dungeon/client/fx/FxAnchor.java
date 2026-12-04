package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.entity.ModelDummyEntity;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Locale;

/**
 * Points d'attache des effets liés ({@link FxBinds}) : cible (le point de l'événement), pieds, tête, arme, os nommé.
 * Un os est pris à sa position de repos dans le modèle de l'Atelier qui habille l'entité, tournée avec le corps et mise
 * à l'échelle de l'entité (l'animation en cours n'est pas suivie) ; os absent : mi-hauteur du corps. L'arme : un os
 * d'arme ou de main droite s'il existe, sinon devant la main droite. Résultat dans {@link #x}, {@link #y}, {@link #z}.
 * Thread client, sans allocation hors du premier accès à un modèle.
 */
final class FxAnchor {

    private static final String[] WEAPON_BONES = {"weapon", "right_item", "right_hand", "hand_right", "right_arm",
            "arm_right", "rightArm"};

    static double x;
    static double y;
    static double z;

    private FxAnchor() {}

    /**
     * Place le point d'attache {@code at} de {@code owner} à l'instant {@code partial} ; sans porteur, ou pour la
     * cible, le point de l'événement ({@code px}, {@code py}, {@code pz}).
     */
    static void resolve(String at, Entity owner, double px, double py, double pz, float partial) {
        if (owner == null || at == null || FxBindings.TARGET.equals(at)) {
            x = px;
            y = py;
            z = pz;
            return;
        }
        double ex = Mth.lerp(partial, owner.xo, owner.getX());
        double ey = Mth.lerp(partial, owner.yo, owner.getY());
        double ez = Mth.lerp(partial, owner.zo, owner.getZ());
        x = ex;
        y = ey;
        z = ez;
        switch (at) {
            case FxBindings.FEET -> { }
            case FxBindings.HEAD -> y = ey + owner.getEyeHeight();
            case FxBindings.WEAPON -> {
                for (String bone : WEAPON_BONES) {
                    if (bone(owner, bone, ex, ey, ez, partial)) {
                        return;
                    }
                }
                // Devant la main droite, à hauteur de hanche haute.
                double yaw = Math.toRadians(yaw(owner, partial));
                double fx = -Math.sin(yaw), fz = Math.cos(yaw);
                x = ex + fx * 0.45 - fz * 0.35;
                z = ez + fz * 0.45 + fx * 0.35;
                y = ey + owner.getBbHeight() * 0.6;
            }
            default -> {
                if (!at.startsWith(FxBindings.BONE)
                        || !bone(owner, at.substring(FxBindings.BONE.length()), ex, ey, ez, partial)) {
                    y = ey + owner.getBbHeight() * 0.5;
                }
            }
        }
    }

    /** Position de repos de l'os {@code name} du modèle de l'entité ; faux si l'os ou le modèle manque. */
    private static boolean bone(Entity owner, String name, double ex, double ey, double ez, float partial) {
        ModelDefinition model = model(owner);
        ModelDefinition.Bone bone = model == null ? null : model.bone(name);
        if (bone == null) {
            return false;
        }
        // Repère de l'Atelier : pixels, y vers le haut, face vers -z, +x à droite du modèle.
        float scale = owner instanceof LivingEntity living ? living.getScale() : 1;
        double right = bone.pivot().x() / 16 * scale;
        double up = bone.pivot().y() / 16 * scale;
        double forward = -bone.pivot().z() / 16 * scale;
        double yaw = Math.toRadians(yaw(owner, partial));
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        // Droite du corps quand il regarde (fx, fz) : (-fz, fx).
        x = ex + fx * forward - fz * right;
        y = ey + up;
        z = ez + fz * forward + fx * right;
        return true;
    }

    private static float yaw(Entity owner, float partial) {
        if (owner instanceof LivingEntity living) {
            return Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot);
        }
        return owner.getViewYRot(partial);
    }

    /** Modèle de l'Atelier qui habille l'entité : habit choisi, sinon celui de son type. */
    static ModelDefinition model(Entity owner) {
        String wear = owner instanceof EnemyEntity enemy ? enemy.modelId()
                : owner instanceof ModelDummyEntity dummy ? dummy.modelId()
                : owner instanceof SanctuaryNpc npc ? npc.modelId() : "";
        if (wear != null && !wear.isEmpty()) {
            ModelDefinition model = ModelLibrary.definition(wear);
            if (model != null) {
                return model;
            }
        }
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType()).getPath();
        String id = switch (path) {
            case "familiar" -> "hunter_familiar";
            case "turret" -> "engineer_turret";
            case "trap_core" -> owner instanceof TrapCoreEntity trap
                    ? "trap_" + trap.kind().name().toLowerCase(Locale.ROOT) : path;
            default -> path;
        };
        return ModelLibrary.definition(id);
    }
}
