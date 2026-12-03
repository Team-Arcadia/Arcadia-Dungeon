package com.arcadia.dungeon.client.entity.trap;

import com.arcadia.dungeon.core.trap.TrapGeometry;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/**
 * Pose animée d'un mécanisme de piège, recalculée à chaque image depuis la pose de repos (aucune allocation).
 * Os communs (voir tools/models/generate_trap_models.py) : {@code rotor} tourne, {@code arm} est la pièce
 * mobile (lame, tête de piston, scie, tourelle), {@code blade} tourne dans son plan, {@code beam} est le pivot de
 * la lame pendulaire, {@code lamp} le voyant, {@code core} le cœur de cristal.
 */
final class TrapModel {

    /** Passes : boîtier, parties lumineuses sauf le voyant, voyant seul. */
    static final int BODY = 0;
    static final int GLOW = 1;
    static final int LAMP = 2;

    /** Hauteur du pivot de la lame pendulaire (pixels). */
    static final float PIVOT = 56F;

    private final ModelPart root;
    private final ModelPart[] parts;
    private final PartPose[] rest;
    private final boolean[] glow;
    private final int rotor;
    private final int arm;
    private final int blade;
    private final int beam;
    private final int lamp;
    private final int core;
    /** Intensités calculées par {@link #pose} (0 à 1). */
    float lampLevel;
    float glowLevel;

    /** Clips en données ({@code idle}, {@code warn}, {@code trigger}, {@code off}). */
    private final com.arcadia.dungeon.client.anim.ClipLibrary.Binding clips;

    TrapModel(String id, ModelPart root, String[] names, boolean[] glow) {
        this.clips = com.arcadia.dungeon.client.anim.ClipLibrary.bind(id, names);
        this.root = root;
        this.glow = glow;
        this.parts = new ModelPart[names.length];
        this.rest = new PartPose[names.length];
        int rotor = -1, arm = -1, blade = -1, beam = -1, lamp = -1, core = -1;
        for (int i = 0; i < names.length; i++) {
            ModelPart part = find(root, names[i]);
            this.parts[i] = part;
            this.rest[i] = part.getInitialPose();
            switch (names[i]) {
                case "rotor" -> rotor = i;
                case "arm" -> arm = i;
                case "blade" -> blade = i;
                case "beam" -> beam = i;
                case "lamp" -> lamp = i;
                case "core" -> core = i;
                default -> {
                }
            }
        }
        this.rotor = rotor;
        this.arm = arm;
        this.blade = blade;
        this.beam = beam;
        this.lamp = lamp;
        this.core = core;
    }

    private static ModelPart find(ModelPart root, String name) {
        // Depuis le conteneur : les os racines et les os vides ajoutés par le registre des modèles y sont.
        return search(root, name);
    }

    private static ModelPart search(ModelPart part, String name) {
        if (part.hasChild(name)) {
            return part.getChild(name);
        }
        for (ModelPart child : part.getAllParts().toList()) {
            if (child != part && child.hasChild(name)) {
                return child.getChild(name);
            }
        }
        throw new IllegalStateException("os absent : " + name);
    }

    /**
     * @param time  âge de l'entité en ticks (rotations continues)
     * @param state état du piège, {@code age} ticks depuis son début
     */
    void pose(TrapCoreEntity trap, float time, int state, float age, int span) {
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            part.loadPose(rest[i]);
            part.xScale = part.yScale = part.zScale = 1F;
            part.visible = true;
        }
        // État de l'image : annonce, coup, désarmé, sinon repos ; clip en données s'il existe.
        String name = state == TrapCoreEntity.ACTIVE ? "trigger" : state == TrapCoreEntity.TELEGRAPH ? "warn"
                : state == TrapCoreEntity.DISARMED || state == TrapCoreEntity.SPENT ? "off" : "idle";
        com.arcadia.dungeon.core.anim.CompiledClip clip = clips.choose(trap.clipState(), name,
                "idle".equals(name) ? time : age, time);
        if (!clips.hosted && (clip == null || !clip.replace)) {
            coded(trap, time, state, age, span);
        } else {
            lampLevel = glowLevel = 1;
        }
        if (clip != null) {
            clips.run(clip, parts, rest, trap);
        }
    }

    /** Animation codée du genre de piège. */
    private void coded(TrapCoreEntity trap, float time, int state, float age, int span) {
        TrapGeometry g = trap.geometry();
        TrapKind kind = trap.kind();
        boolean active = state == TrapCoreEntity.ACTIVE;
        boolean warning = state == TrapCoreEntity.TELEGRAPH;
        boolean dead = state == TrapCoreEntity.DISARMED || state == TrapCoreEntity.SPENT;
        float t = span > 0 ? Mth.clamp(age / span, 0F, 1F) : 0F;

        // Rotor : lent au repos, s'emballe au télégraphe, à fond pendant le coup, arrêté une fois désarmé.
        float speed = dead ? 0F : active ? 0.6F : warning ? 0.08F + 0.5F * t : 0.04F;
        if (rotor >= 0) {
            parts[rotor].yRot = rest[rotor].yRot + time * speed;
        }

        switch (kind) {
            case PENDULUM -> {
                ModelPart pivot = parts[beam];
                pivot.y -= PIVOT;
                pivot.z -= (float) ((g.start + g.length / 2.0) * 16);
                // Au repos la lame est tirée en arrière ; elle part au coup.
                float a = active ? (float) g.pendulumAngle(age, PIVOT / 16.0)
                        : (float) g.pendulumAngle(0, PIVOT / 16.0) * (warning ? 1F : 0.95F);
                parts[arm].xRot = -a;
            }
            case PISTON_WALL -> {
                float ext;
                if (warning) {
                    ext = -0.15F * t;
                } else if (active) {
                    ext = age < 3 ? -0.15F + 1.35F * (age / 3F) : Math.max(0F, 1.2F - (age - 3F) / 9F * 1.2F);
                } else {
                    ext = 0F;
                }
                parts[arm].z -= ext * 16F;
            }
            case SAW_RAIL -> {
                double s = active ? g.saw(age) : g.start + 0.5;
                parts[arm].z -= (float) (s * 16);
                if (blade >= 0) {
                    parts[blade].xRot = rest[blade].xRot + time * (active ? 1.4F : warning ? 0.2F + t : 0.02F);
                }
            }
            case CRYSTAL_TURRET -> {
                float rise = warning ? t : active ? 1F : state == TrapCoreEntity.COOLDOWN
                        ? Math.max(0F, 1F - age / 20F) : 0F;
                ModelPart tower = parts[arm];
                tower.y += (1F - easeOutBack(rise)) * 22F;
                tower.visible = rise > 0.02F;
                if (active) {
                    var aim = trap.aimPoint();
                    double dx = aim.x - trap.getX();
                    double dz = aim.z - trap.getZ();
                    if (dx * dx + dz * dz > 0.01) {
                        float world = (float) Math.atan2(-dx, dz);
                        tower.yRot = world - (180F - trap.getYRot()) * Mth.DEG_TO_RAD + Mth.PI;
                    }
                }
            }
            default -> {
            }
        }

        // Cœur : pulse doucement, s'éteint désarmé ; voyant : clignote de plus en plus vite au télégraphe.
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.15F);
        if (core >= 0) {
            float s = dead ? 0.7F : 1F + (warning ? 0.15F * t : 0.04F * pulse);
            parts[core].xScale = parts[core].yScale = parts[core].zScale = s;
            if (!dead) {
                parts[core].yRot = rest[core].yRot + time * 0.05F;
            }
        }
        glowLevel = dead ? 0.12F : Mth.clamp(0.55F + 0.25F * pulse + (active ? 0.4F : 0F) + (warning ? 0.3F * t : 0F),
                0F, 1F);
        if (warning) {
            float rate = 0.35F + 1.4F * t;
            lampLevel = Mth.sin(age * rate) > -0.2F ? 1F : 0.25F;
        } else if (active) {
            lampLevel = 1F;
        } else if (dead) {
            lampLevel = 0F;
        } else {
            lampLevel = state == TrapCoreEntity.ARMING || state == TrapCoreEntity.COOLDOWN ? 0.08F : 0.3F;
        }
        if (lamp >= 0) {
            parts[lamp].visible = true;
        }
    }

    private static float easeOutBack(float x) {
        float c = 1.7F;
        float u = x - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    void render(PoseStack pose, VertexConsumer buffer, int light, int pass, int color) {
        for (int i = 0; i < parts.length; i++) {
            boolean draw = switch (pass) {
                case BODY -> !glow[i];
                case GLOW -> glow[i] && i != lamp;
                default -> i == lamp;
            };
            parts[i].skipDraw = !draw;
        }
        root.render(pose, buffer, light, OverlayTexture.NO_OVERLAY, color);
    }
}
