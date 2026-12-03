package com.arcadia.dungeon.client.chest;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;

/**
 * Pose animée d'un coffre de donjon, recalculée à chaque image depuis la pose de repos (aucune allocation). Os (voir
 * tools/models/chest_shapes.py) : {@code lid} pivote sur son arête arrière, {@code latch_*} sont les loquets portés
 * par le couvercle, {@code lock_dial} le cadran à trou de serrure, {@code lock_gear_*}, {@code side_gear_*} et
 * {@code back_gear} des engrenages, {@code inner} le fond lumineux, {@code coin} et {@code fly_gear} les pièces
 * volantes (cachées, dessinées à part par {@link DungeonChestRenderer}).
 *
 * <p>Ouverture (ticks depuis l'ordre du serveur) : la serrure se déverrouille (engrenages qui s'emballent, cadran qui
 * tourne d'un quart), les loquets sautent ({@value #LATCH}), le coffre tremble, le couvercle s'ouvre avec un rebond
 * ({@value #LID} à {@value #LID_END}) et la lumière monte du fond. Ensuite l'état ouvert reste.
 */
public final class ChestModel {

    static final int BODY = 0;
    static final int GLOW = 1;
    static final int INNER = 2;

    static final float UNLOCK = 9F;
    static final float LATCH = 6F;
    static final float LID = 10F;
    static final float LID_END = 24F;
    /** Angle du couvercle ouvert (degrés). */
    static final float OPEN_ANGLE = 104F;

    /** Conteneur du modèle : c'est lui qui est dessiné (un os mal rangé reste visible, rien ne plante). */
    private final ModelPart model;
    private final ModelPart root;
    private final ModelPart[] parts;
    private final PartPose[] rest;
    private final boolean[] glow;
    private final int lid;
    private final int dial;
    private final int gearR;
    private final int gearL;
    private final int latchR;
    private final int latchL;
    private final int inner;
    private final int sideR;
    private final int sideL;
    private final int back;
    private final int body;
    final ModelPart coin;
    final ModelPart flyGear;
    /** Intensités calculées par {@link #pose} (0 à 1). */
    float glowLevel;
    float innerLevel;

    /** Clips en données ({@code idle}, {@code open}). */
    private final com.arcadia.dungeon.client.anim.ClipLibrary.Binding clips;
    private static com.arcadia.dungeon.core.anim.CompiledClip last;

    /** Clip en données joué à la dernière image par un coffre ({@code null} : l'animation codée). */
    public static com.arcadia.dungeon.core.anim.CompiledClip lastClip() {
        return last;
    }


    ChestModel(String id, ModelPart model, String[] names, boolean[] glow, ModelPart[] parts) {
        this.clips = com.arcadia.dungeon.client.anim.ClipLibrary.bind(id, names);
        this.model = model;
        this.glow = glow;
        this.parts = parts;
        this.rest = new PartPose[names.length];
        int[] at = new int[14];
        java.util.Arrays.fill(at, -1);
        String[] wanted = {"lid", "lock_dial", "lock_gear_r", "lock_gear_l", "latch_r", "latch_l", "inner",
                "side_gear_r", "side_gear_l", "back_gear", "body", "root", "coin", "fly_gear"};
        for (int i = 0; i < names.length; i++) {
            if (parts[i] == null) {
                // Os annoncé sans pièce : un os vide, jamais une exception au rendu.
                parts[i] = new ModelPart(java.util.List.of(), java.util.Map.of());
            }
            rest[i] = parts[i].getInitialPose();
            for (int k = 0; k < wanted.length; k++) {
                if (wanted[k].equals(names[i])) {
                    at[k] = i;
                }
            }
        }
        lid = at[0];
        dial = at[1];
        gearR = at[2];
        gearL = at[3];
        latchR = at[4];
        latchL = at[5];
        inner = at[6];
        sideR = at[7];
        sideL = at[8];
        back = at[9];
        body = at[10];
        // Os cherchés par leur nom, où qu'ils soient rangés : un modèle publié sans root, coin ou fly_gear (ou avec
        // ces os ailleurs que sous root) se dessine quand même, avec un os vide à la place du manquant.
        root = at[11] >= 0 ? parts[at[11]] : model;
        coin = at[12] >= 0 ? parts[at[12]] : child(root, "coin");
        flyGear = at[13] >= 0 ? parts[at[13]] : child(root, "fly_gear");
    }

    /** Enfant direct de ce nom, ou un os vide. */
    private static ModelPart child(ModelPart parent, String name) {
        return parent.hasChild(name) ? parent.getChild(name) : new ModelPart(java.util.List.of(), java.util.Map.of());
    }

    /**
     * @param time      heure de jeu (ticks, fractions comprises) : engrenages au repos, pulsation
     * @param age       ticks depuis l'ouverture, négatif si fermé
     * @param vanilla   ouverture vanilla du coffre (0 à 1), pour un coffre de donjon sans ordre du serveur
     */
    void pose(float time, float age, float vanilla) {
        pose(time, age, vanilla, "");
    }

    /** Clip de la dernière pose de ce modèle et vrai s'il vient de l'état forcé du porteur. */
    private com.arcadia.dungeon.core.anim.CompiledClip played;

    /**
     * Événements (son, effet, secousse, éclair) du clip joué à la dernière pose, suivis par {@code owner} : clip de
     * l'état forcé du porteur, mais aussi clip d'ouverture ou de repos d'un coffre ordinaire ; rien si la pose
     * venait du code seul.
     */
    void events(Object owner, net.minecraft.world.level.Level level, double x, double y, double z) {
        if (played != null) {
            com.arcadia.dungeon.client.anim.ClipEvents.events(owner, level, x, y, z, 1F, played,
                    clips.time(played));
        }
    }

    /** @param forced état forcé synchronisé du porteur ({@code model.ClipHost}) ; vide : aucun */
    void pose(float time, float age, float vanilla, String forced) {
        for (int i = 0; i < parts.length; i++) {
            parts[i].loadPose(rest[i]);
        }
        coin.visible = false;
        flyGear.visible = false;
        // État de l'image : ouvert (ordre du serveur) ou fermé ; clip en données s'il existe.
        com.arcadia.dungeon.core.anim.CompiledClip clip = clips.choose(forced, age >= 0 ? "open" : "idle",
                age >= 0 ? age : time, time);
        last = clip;
        played = clip;
        if (!clips.hosted && (clip == null || !clip.replace)) {
            coded(time, age, vanilla);
        } else {
            glowLevel = 0.9F;
            innerLevel = !clips.hosted && age >= 0 ? 0.6F : 0;
        }
        if (clip != null) {
            clips.run(clip, parts, rest, null);
        }
    }

    /** Animation codée : engrenages, loquets, couvercle. */
    private void coded(float time, float age, float vanilla) {
        // Tic-tac des engrenages au repos : un cran toutes les secondes, amorti.
        float step = (float) Math.floor(time / 20F);
        float tick = Mth.clamp((time - step * 20F) / 4F, 0, 1);
        float idle = (step + 1 - (1 - tick) * (1 - tick)) * 22.5F * Mth.DEG_TO_RAD;
        float spin = 0;
        float lidAngle = 0;
        float latch = 0;
        float dialTurn = 0;
        if (age >= 0) {
            float u = Mth.clamp(age / UNLOCK, 0, 1);
            spin = (1 - (1 - u) * (1 - u)) * 4F * Mth.PI + Math.max(0, age - UNLOCK) * 0.02F;
            dialTurn = back(Mth.clamp(age / 7F, 0, 1)) * Mth.HALF_PI;
            latch = back(Mth.clamp((age - LATCH) / 4F, 0, 1)) * 72F * Mth.DEG_TO_RAD;
            float t = Mth.clamp((age - LID) / (LID_END - LID), 0, 1);
            lidAngle = OPEN_ANGLE * (1 - (float) Math.exp(-6F * t) * Mth.cos(9F * t)) * Mth.DEG_TO_RAD;
            if (t >= 1) {
                lidAngle = OPEN_ANGLE * Mth.DEG_TO_RAD;
            }
            float shake = age > 5 && age < 13 ? (1 - (age - 5) / 8F) : 0;
            if (shake > 0) {
                root.x += Mth.sin(age * 2.9F) * 0.45F * shake;
                root.zRot += Mth.sin(age * 3.7F) * 0.025F * shake;
                if (lid >= 0) {
                    parts[lid].xRot -= Math.abs(Mth.sin(age * 2.3F)) * 0.06F * shake;
                }
            }
            float rise = Mth.clamp((age - LID + 1) / 6F, 0, 1);
            innerLevel = rise * (0.55F + 0.45F * (float) Math.exp(-Math.max(0, age - LID_END) / 50F));
            glowLevel = 0.9F;
        } else {
            lidAngle = Mth.clamp(vanilla, 0, 1) * 95F * Mth.DEG_TO_RAD;
            innerLevel = Mth.clamp(vanilla, 0, 1) * 0.6F;
            glowLevel = 0.6F + 0.25F * Mth.sin(time * 0.11F);
        }
        rotate(gearR, 0, 0, idle + spin);
        rotate(gearL, 0, 0, -idle - spin);
        rotate(dial, 0, 0, dialTurn);
        rotate(sideR, idle * 0.5F + spin * 0.5F, 0, 0);
        rotate(sideL, -idle * 0.5F - spin * 0.5F, 0, 0);
        rotate(back, 0, 0, idle * 0.35F + spin * 0.3F);
        rotate(latchR, -latch, 0, 0);
        rotate(latchL, -latch * 0.92F, 0, 0);
        rotate(lid, -lidAngle, 0, 0);
        if (inner >= 0) {
            parts[inner].visible = innerLevel > 0.01F;
        }
    }

    private void rotate(int index, float x, float y, float z) {
        if (index >= 0) {
            ModelPart part = parts[index];
            part.xRot += x;
            part.yRot += y;
            part.zRot += z;
        }
    }

    /** Dépassement à l'arrivée (ressort). */
    private static float back(float t) {
        float c = 2.4F;
        float u = t - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    void render(PoseStack pose, VertexConsumer buffer, int light, int overlay, int pass, int color) {
        for (int i = 0; i < parts.length; i++) {
            boolean draw = switch (pass) {
                case BODY -> !glow[i];
                case GLOW -> glow[i] && i != inner;
                default -> i == inner;
            };
            parts[i].skipDraw = !draw;
        }
        model.render(pose, buffer, light, overlay, color);
    }

    /** Dessine une pièce volante (pièce d'or ou engrenage) dans le repère courant. */
    static void renderFlyer(ModelPart part, PoseStack pose, VertexConsumer buffer, int light, int overlay) {
        part.visible = true;
        part.skipDraw = false;
        if (part.hasChild("fly_gear_diag")) {
            part.getChild("fly_gear_diag").skipDraw = false;
        }
        part.render(pose, buffer, light, overlay);
        part.visible = false;
    }

    /**
     * Sonde de test : construit le coffre {@code id} sur ce modèle cuit, le pose fermé puis tout au long de son
     * ouverture, et dessine ses trois passes et ses pièces volantes dans un tampon qui ne fait que compter. Renvoie
     * le nombre de sommets émis ; une exception ici serait un plantage du rendu chez tous les clients.
     */
    public static int probe(String id, com.arcadia.dungeon.client.model.ModelLibrary.Baked baked) {
        ChestModel chest = new ChestModel(id, baked.root(), baked.names(), baked.glow(), baked.parts());
        int[] count = {0};
        VertexConsumer sink = new VertexConsumer() {
            @Override
            public VertexConsumer addVertex(float x, float y, float z) {
                count[0]++;
                return this;
            }

            @Override
            public VertexConsumer setColor(int r, int g, int b, int a) {
                return this;
            }

            @Override
            public VertexConsumer setUv(float u, float v) {
                return this;
            }

            @Override
            public VertexConsumer setUv1(int u, int v) {
                return this;
            }

            @Override
            public VertexConsumer setUv2(int u, int v) {
                return this;
            }

            @Override
            public VertexConsumer setNormal(float x, float y, float z) {
                return this;
            }
        };
        PoseStack pose = new PoseStack();
        for (float age : new float[] {-1F, 0F, 8F, 12F, LID_END + 20F}) {
            chest.pose(100F, age, age < 0 ? 0.5F : 0F);
            for (int pass = BODY; pass <= INNER; pass++) {
                chest.render(pose, sink, 0xF000F0, 0, pass, 0xFFFFFFFF);
            }
            renderFlyer(chest.coin, pose, sink, 0xF000F0, 0);
            renderFlyer(chest.flyGear, pose, sink, 0xF000F0, 0);
        }
        return count[0];
    }

    int body() {
        return body;
    }
}
