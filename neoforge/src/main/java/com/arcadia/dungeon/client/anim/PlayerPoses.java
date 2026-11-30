package com.arcadia.dungeon.client.anim;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.combat.ComboTracker;
import com.arcadia.dungeon.core.fx.PoseClip;
import com.arcadia.dungeon.core.fx.PoseClips;
import com.arcadia.dungeon.item.BulwarkItem;
import com.arcadia.dungeon.item.StaffItem;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Poses jouées par joueur (identifiant d'entité) : au plus {@value #SLOTS} à la fois, cases réutilisées, aucune
 * allocation à l'image. Déclenchées par les messages {@code skill_fx} du serveur (compétences, missile, coups des
 * autres joueurs) et, pour le joueur local, par sa propre attaque (prédiction de l'enchaînement, recalée sur le
 * rang que renvoie le serveur). Visibles en 3e personne par tous ({@link #apply}) et en 1re personne
 * ({@link FirstPersonPoses}). La garde du rempart se lit directement sur l'objet utilisé, sans message.
 */
public final class PlayerPoses {

    static final int SLOTS = 32;
    private static final String PREFIX = ArcadiaDungeon.MOD_ID + ":";
    /** Prédiction locale avant le premier rang connu du serveur. */
    private static final int DEFAULT_HITS = 3;
    private static final int PREDICT_WINDOW = 40;

    private static final int[] IDS = new int[SLOTS];
    private static final PoseClip[] CLIPS = new PoseClip[SLOTS];
    private static final long[] STARTS = new long[SLOTS];
    private static final float[] OUT = new float[PoseClip.CHANNELS];
    private static final ComboTracker LOCAL_COMBO = new ComboTracker();
    private static int localHits = DEFAULT_HITS;
    private static ClientLevel level;

    private PlayerPoses() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerPoses::onAttackKey);
        NeoForge.EVENT_BUS.addListener((RenderHandEvent event) -> FirstPersonPoses.render(event));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    public static void clear() {
        java.util.Arrays.fill(CLIPS, null);
        LOCAL_COMBO.reset();
        localHits = DEFAULT_HITS;
        level = null;
    }

    /** Arme à enchaînement tenue : {@code hammer}, {@code wrench}, ou {@code null}. */
    static String weapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return switch (path) {
            case "guardian_hammer" -> "hammer";
            case "engineer_wrench" -> "wrench";
            default -> null;
        };
    }

    // ---------------------------------------------------------------- déclencheurs

    /** Attaque du joueur local (avant la remise à zéro de la force vanilla) : pose du coup prédit. */
    private static void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (!event.isAttack() || event.getHand() != InteractionHand.MAIN_HAND || player == null
                || minecraft.level == null || minecraft.hitResult == null
                || minecraft.hitResult.getType() == HitResult.Type.BLOCK) {
            return;
        }
        String weapon = weapon(player.getMainHandItem());
        if (weapon == null) {
            return;
        }
        boolean full = player.getAttackStrengthScale(0.5f) >= 0.9f;
        int step = LOCAL_COMBO.hit(minecraft.level.getGameTime(), localHits, PREDICT_WINDOW, full);
        play(player.getId(), PoseClips.combo(weapon, step, localHits));
    }

    /** Message d'effet reçu : pose du lanceur (compétence, missile, coup d'un autre joueur). */
    public static void onFx(SkillFx fx) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || fx.casterId() == null || !fx.effectId().startsWith(PREFIX)) {
            return;
        }
        Player caster = minecraft.level.getPlayerByUUID(fx.casterId());
        if (caster == null) {
            return;
        }
        String effect = fx.effectId().substring(PREFIX.length());
        if (effect.startsWith("combo_")) {
            int step = fx.phase() & 3;
            boolean finisher = (fx.phase() & 4) != 0;
            int hits = finisher ? step + 1 : Math.max(step + 2, DEFAULT_HITS);
            if (caster == minecraft.player) {
                // Recalage sur le serveur : le coup suivant prédit suivra son rang.
                if (finisher) {
                    localHits = step + 1;
                }
                return;
            }
            play(caster.getId(), PoseClips.combo(effect.substring("combo_".length()), step, hits));
            return;
        }
        if (fx.phase() == SkillFx.CAST) {
            play(caster.getId(), PoseClips.skill(effect));
        }
    }

    static void play(int entityId, PoseClip clip) {
        Minecraft minecraft = Minecraft.getInstance();
        if (clip == null || minecraft.level == null) {
            return;
        }
        checkLevel(minecraft.level);
        long now = minecraft.level.getGameTime();
        int free = -1;
        int oldest = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (CLIPS[i] != null && IDS[i] == entityId) {
                free = i;
                break;
            }
            if (free < 0 && CLIPS[i] == null) {
                free = i;
            }
            if (STARTS[i] < STARTS[oldest]) {
                oldest = i;
            }
        }
        int slot = free >= 0 ? free : oldest;
        IDS[slot] = entityId;
        CLIPS[slot] = clip;
        STARTS[slot] = now;
    }

    private static void checkLevel(ClientLevel current) {
        if (current != level) {
            java.util.Arrays.fill(CLIPS, null);
            level = current;
        }
    }

    // ---------------------------------------------------------------- lecture

    /** Case de la pose en cours de l'entité, -1 si aucune (une pose finie est libérée). */
    static int slot(int entityId, long gameTime) {
        for (int i = 0; i < SLOTS; i++) {
            if (CLIPS[i] != null && IDS[i] == entityId) {
                if (gameTime - STARTS[i] > CLIPS[i].duration() + 1) {
                    CLIPS[i] = null;
                    return -1;
                }
                return i;
            }
        }
        return -1;
    }

    static PoseClip clip(int slot) {
        return CLIPS[slot];
    }

    static float age(int slot, long gameTime, float partial) {
        return (gameTime - STARTS[slot]) + partial;
    }

    /** Applique la pose en cours au modèle, après la pose vanilla (appelé par le mixin du modèle). */
    public static void apply(Player player, ModelPart rightArm, ModelPart leftArm, ModelPart body, float partial) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null || player.isSleeping() || player.isSpectator()) {
            return;
        }
        partial = Mth.clamp(partial, 0, 1);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        float mist = com.arcadia.dungeon.client.mist.MistGesturePose.thirdPerson(player, partial, OUT);
        if (mist > 0) {
            // Geste du sceptre de brume (charge, plein, relâche, annulation), même assis.
            blend(rightArm, leftArm, body, right, mist, true);
            return;
        }
        if (player.isPassenger()) {
            return;
        }
        int slot = slot(player.getId(), current.getGameTime());
        if (slot >= 0) {
            PoseClip clip = CLIPS[slot];
            float age = age(slot, current.getGameTime(), partial);
            float weight = clip.weight(age);
            if (weight > 0) {
                clip.sample(age, OUT);
                blend(rightArm, leftArm, body, right, weight, clip.twoHanded());
                return;
            }
        }
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof BulwarkItem) {
            // Garde : le bras du rempart est le bras « libre » de la pose.
            boolean shieldRight = (player.getUsedItemHand() == InteractionHand.MAIN_HAND) == right;
            float weight = Mth.clamp((player.getTicksUsingItem() + partial) / 2f, 0, 1);
            for (int c = 0; c < PoseClip.CHANNELS; c++) {
                OUT[c] = PoseClips.guard(c);
            }
            blend(rightArm, leftArm, body, !shieldRight, weight, true);
        } else if (player.isUsingItem() && player.getUseItem().getItem() instanceof StaffItem) {
            // Charge du bâton : pointé devant, à deux mains, le temps que le tir parte.
            float weight = Mth.clamp((player.getTicksUsingItem() + partial) / 3f, 0, 1);
            for (int c = 0; c < PoseClip.CHANNELS; c++) {
                OUT[c] = PoseClips.staffCharge(c);
            }
            blend(rightArm, leftArm, body, right, weight, true);
        }
    }

    /** Mélange {@link #OUT} au modèle ; {@code right} : le bras principal de la pose est le bras droit. */
    private static void blend(ModelPart rightArm, ModelPart leftArm, ModelPart body, boolean right, float w,
                              boolean twoHanded) {
        ModelPart main = right ? rightArm : leftArm;
        ModelPart off = right ? leftArm : rightArm;
        float m = right ? 1 : -1;
        float oldBody = body.yRot;
        float bodyYaw = Mth.lerp(w, oldBody, m * OUT[PoseClip.BODY_Y]);
        float turn = bodyYaw - oldBody;
        body.yRot = bodyYaw;
        float s = Mth.sin(bodyYaw) * 5;
        float c = Mth.cos(bodyYaw) * 5;
        rightArm.z = s;
        rightArm.x = -c;
        leftArm.z = -s;
        leftArm.x = c;
        main.xRot = Mth.lerp(w, main.xRot, OUT[PoseClip.MAIN_X]);
        main.yRot = Mth.lerp(w, main.yRot, m * OUT[PoseClip.MAIN_Y]) + turn;
        main.zRot = Mth.lerp(w, main.zRot, m * OUT[PoseClip.MAIN_Z]);
        if (twoHanded) {
            off.xRot = Mth.lerp(w, off.xRot, OUT[PoseClip.OFF_X]);
            off.yRot = Mth.lerp(w, off.yRot, m * OUT[PoseClip.OFF_Y]) + turn;
            off.zRot = Mth.lerp(w, off.zRot, m * OUT[PoseClip.OFF_Z]);
        } else {
            off.yRot += turn;
        }
    }

    /** Pose de 1re personne du joueur local dans {@code out}, rend son poids (0 : rien). */
    static float firstPerson(Player player, float partial, float[] out) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null) {
            return 0;
        }
        int slot = slot(player.getId(), current.getGameTime());
        if (slot < 0) {
            return 0;
        }
        float age = age(slot, current.getGameTime(), partial);
        float weight = CLIPS[slot].weight(age);
        if (weight > 0) {
            CLIPS[slot].sample(age, out);
        }
        return weight;
    }
}
