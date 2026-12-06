package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.client.anim.ClipEvents;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.CompiledClip;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

/**
 * Modèle d'un ennemi généré (os nommés, lumineux ou non). La pose est recalculée à chaque image depuis la pose de
 * repos par un {@link EnemyPoses.Poser} propre au rôle ; deux passes : le corps éclairé par le monde, puis les os
 * lumineux en pleine lumière (yeux, cœur, lame…). Aucune allocation par image.
 */
public final class EnemyModel<T extends EnemyEntity> extends EntityModel<T> {

    final ModelPart root;
    final ModelPart[] parts;
    private final PartPose[] rest;
    private final boolean[] glow;
    private final EnemyPoses.Poser poser;
    /** Table d'états en données : un clip remplace ou recouvre l'animation codée de son état. */
    private final ClipLibrary.Binding clips;
    private final String[] names;

    final int body;
    final int head;
    final int armR;
    final int armL;
    final int legR;
    final int legL;
    final int weapon;
    final int shield;
    final int halo;
    final int gear;
    final int plateR;
    final int plateL;
    final int robe;
    final int core;
    // Os des modèles des Cimes (quadrupède, cape, bannière, rocher tenu, étoffe en trois pans).
    final int hindR;
    final int hindL;
    final int tail;
    final int jaw;
    final int cape;
    final int banner;
    final int boulder;
    final int cloth1;
    final int cloth2;
    final int cloth3;

    /** Intensité de la lueur (0 à 1) et teinte, calculées par la pose. */
    float glowLevel = 1;
    int glowTint = 0xFFFFFF;
    private boolean glowPass;
    /** Vrai : pas de voile rouge de dégât pour cette image (statue qui se disloque : la pierre reste pierre). */
    boolean plain;
    /** Os dont les cubes ne sont pas dessinés pour cette image, leurs enfants si (épée qui survit au bras). */
    private final boolean[] ghost;
    /** Lueur propre à chaque os lumineux (multiplie {@link #glowLevel}), lue seulement si {@link #split}. */
    final float[] partGlow;
    boolean split;
    private int only = -1;

    /** Vrai : les animations codées ne sont pas jouées (réservé à un échec de cuisson ; les os requis absents sont désormais des os vides). */
    private final boolean frozen;

    EnemyModel(String id, ModelPart root, String[] names, boolean[] glow, ModelPart[] parts, EnemyPoses.Poser poser) {
        this(id, root, names, glow, parts, poser, false);
    }

    /** @param id modèle dont viennent les clips (celui qui habille l'ennemi) */
    EnemyModel(String id, ModelPart root, String[] names, boolean[] glow, ModelPart[] parts, EnemyPoses.Poser poser,
               boolean frozen) {
        this.frozen = frozen;
        this.root = root;
        this.parts = parts;
        this.glow = glow;
        this.poser = poser;
        this.clips = ClipLibrary.bind(id, names);
        this.names = names;
        this.rest = new PartPose[parts.length];
        this.ghost = new boolean[parts.length];
        this.partGlow = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            this.rest[i] = parts[i].getInitialPose();
        }
        this.body = index(names, "body");
        this.head = index(names, "head");
        this.armR = index(names, "arm_r");
        this.armL = index(names, "arm_l");
        this.legR = index(names, "leg_r");
        this.legL = index(names, "leg_l");
        this.weapon = index(names, "weapon");
        this.shield = index(names, "shield");
        this.halo = index(names, "halo");
        this.gear = index(names, "gear");
        this.plateR = index(names, "plate_r");
        this.plateL = index(names, "plate_l");
        this.robe = index(names, "robe");
        this.core = index(names, "core");
        this.hindR = index(names, "hind_r");
        this.hindL = index(names, "hind_l");
        this.tail = index(names, "tail");
        this.jaw = index(names, "jaw");
        this.cape = index(names, "cape");
        this.banner = index(names, "banner");
        this.boulder = index(names, "boulder");
        this.cloth1 = index(names, "cloth1");
        this.cloth2 = index(names, "cloth2");
        this.cloth3 = index(names, "cloth3");
    }

    private static int index(String[] names, String name) {
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void setupAnim(T enemy, float limbSwing, float limbAmount, float ageInTicks, float headYaw, float headPitch) {
        for (int i = 0; i < this.parts.length; i++) {
            ModelPart part = this.parts[i];
            part.loadPose(this.rest[i]);
            part.xScale = part.yScale = part.zScale = 1F;
            part.visible = true;
            this.ghost[i] = false;
            this.partGlow[i] = 1F;
        }
        this.split = false;
        this.glowTint = 0xFFFFFF;
        this.plain = false;
        float partial = ageInTicks - enemy.tickCount;
        this.clips.last = null;
        String forced = enemy.clipState();
        if (!forced.isEmpty()) {
            // État forcé (mannequin de l'Atelier, action composée) : joué depuis son début, en boucle avec une pause
            // entre deux passages ; pendant la pause, l'animation habituelle reprend.
            CompiledClip free = this.clips.state(forced);
            if (free != null) {
                float since = com.arcadia.dungeon.client.anim.ClipClock.since(enemy, forced, enemy.clipSeq(), ageInTicks);
                float at = free.end == AnimClip.ONCE ? since % (free.length + 20F) : since;
                if (free.end != AnimClip.ONCE || at <= free.length) {
                    this.clips.apply(free, free.time(at), 1F, this.parts, this.rest);
                    ClipEvents.events(enemy, free, free.time(at));
                    return;
                }
            }
        }
        // État de l'image et son horloge (données d'entité déjà synchronisées) ; clip en données s'il existe.
        CompiledClip clip = null;
        float time = 0;
        float weight = 1;
        int move = enemy.move();
        if (enemy.isDeadOrDying()) {
            clip = this.clips.get(2);
            time = enemy.deathTime + partial;
        } else if (move > 0) {
            // Clip nommé d'après l'attaque (attack_slam) d'abord, puis le numéroté (attack1).
            clip = this.clips.attack(enemy.attackName(move), move);
            if (clip != null) {
                // Le serveur fait foi : le repère d'impact du clip est recalé sur son anticipation.
                time = AnimClip.retime(enemy.moveAge(partial), enemy.moveWindup(), clip.strike);
            }
        } else if (enemy.hurtTime > 0 && this.clips.get(3) != null) {
            clip = this.clips.get(3);
            time = enemy.hurtDuration - enemy.hurtTime + partial;
        }
        if (clip == null && move == 0 && !enemy.isDeadOrDying()) {
            if (limbAmount > 0.05F && this.clips.get(1) != null) {
                // Marche : la phase vient de la distance parcourue, l'amplitude de la vitesse.
                clip = this.clips.get(1);
                time = limbSwing * 1.5F;
                weight = Math.min(1F, limbAmount * 2F);
            } else {
                clip = this.clips.get(0);
                time = ageInTicks;
            }
        }
        this.clips.last = null;
        if (clip != null && !(clip.end == AnimClip.ONCE && time > clip.length)) {
            float t = clip.time(time);
            if (!clip.replace && !this.frozen) {
                this.poser.pose(this, enemy, limbSwing, limbAmount, ageInTicks, partial, headYaw, headPitch);
            }
            this.clips.apply(clip, t, weight * clip.fade(time), this.parts, this.rest);
            ClipEvents.events(enemy, clip, t);
            return;
        }
        if (!this.frozen) {
            this.poser.pose(this, enemy, limbSwing, limbAmount, ageInTicks, partial, headYaw, headPitch);
        }
    }

    /** Vrai si les animations codées de son type ne jouent pas sur ce modèle (os requis absents). */
    public boolean frozen() {
        return this.frozen;
    }

    public String[] boneNames() {
        return this.names;
    }

    /**
     * Atelier (« Créer depuis le code ») : pose de l'animation codée seule pour l'état courant de l'entité, en
     * écarts au repos dans les unités d'un clip (degrés, pixels, échelle), {@code os × 9}. Hors du chemin de rendu.
     */
    public void codePose(EnemyEntity enemy, float swing, float amount, float age, float[] out) {
        for (int i = 0; i < this.parts.length; i++) {
            this.parts[i].loadPose(this.rest[i]);
            this.parts[i].xScale = this.parts[i].yScale = this.parts[i].zScale = 1F;
        }
        this.poser.pose(this, enemy, swing, amount, age, 0, 0, 0);
        float deg = (float) (180.0 / Math.PI);
        for (int i = 0; i < this.parts.length && i * 9 + 8 < out.length; i++) {
            ModelPart p = this.parts[i];
            PartPose r = this.rest[i];
            out[i * 9] = (p.xRot - r.xRot) * deg;
            out[i * 9 + 1] = (p.yRot - r.yRot) * deg;
            out[i * 9 + 2] = (p.zRot - r.zRot) * deg;
            out[i * 9 + 3] = p.x - r.x;
            out[i * 9 + 4] = p.y - r.y;
            out[i * 9 + 5] = p.z - r.z;
            out[i * 9 + 6] = p.xScale;
            out[i * 9 + 7] = p.yScale;
            out[i * 9 + 8] = p.zScale;
        }
    }

    /** Clip joué à la dernière image, {@code null} si c'est le code (Atelier, auto-test). */
    public CompiledClip lastClip() {
        return this.clips.last;
    }

    /** Rotation ajoutée à un os ; indice absent (-1) : rien. */
    void rot(int index, float x, float y, float z) {
        if (index >= 0) {
            ModelPart p = this.parts[index];
            p.xRot += x;
            p.yRot += y;
            p.zRot += z;
        }
    }

    /** Décalage ajouté à un os, en pixels du modèle (y vers le bas). */
    void move(int index, float x, float y, float z) {
        if (index >= 0) {
            ModelPart p = this.parts[index];
            p.x += x;
            p.y += y;
            p.z += z;
        }
    }

    /** Masque un os (et ses enfants) pour cette image. */
    void hide(int index) {
        if (index >= 0) {
            this.parts[index].visible = false;
        }
    }

    /** Ne dessine pas les cubes de cet os pour cette image ; ses enfants restent dessinés. */
    void ghost(int index) {
        if (index >= 0) {
            this.ghost[index] = true;
        }
    }

    boolean glows(int index) {
        return this.glow[index];
    }

    /** Passe émissive limitée à un os (-1 : tous). */
    void only(int index) {
        this.only = index;
    }

    ModelPart part(int index) {
        return index >= 0 ? this.parts[index] : null;
    }

    void glowPass(boolean value) {
        this.glowPass = value;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        for (int i = 0; i < this.parts.length; i++) {
            this.parts[i].skipDraw = this.glow[i] != this.glowPass || this.ghost[i]
                    || this.glowPass && this.only >= 0 && this.only != i;
        }
        this.root.render(pose, buffer, light, this.plain ? net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY
                : overlay, color);
    }
}
