package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.fx.FxBinding;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Effets en données liés aux crochets du jeu ({@link FxBindings}, publiés par le staff) : joués avec un effet codé
 * ou à sa place, à l'ouverture et autour des coffres, et par les événements {@code fx:<id>} des clips. Les auras
 * des entités, pièges et décors sont tenues par {@link FxBindWatch}. Repli : une liaison dont l'effet est inconnu de
 * ce client ne joue rien et ne remplace rien, l'effet codé revient. Purement visuel. Thread client.
 */
public final class FxBinds {

    /** Distance au-delà de laquelle une aura n'est pas lancée (blocs). */
    static final double AURA_RANGE = 32;
    private static final UUID NOBODY = new UUID(0, 0);

    private static FxBindings table = FxBindings.EMPTY;
    /** Coffres vus : [fin de l'aura en cours par liaison..., ouvert (1/0)], par position. */
    private static final Map<Long, long[]> CHESTS = new HashMap<>();
    private static int played;
    private static int replaced;

    private FxBinds() {}

    /** Table en vigueur (publiée par le serveur ; vide hors ligne). */
    public static FxBindings current() {
        return table;
    }

    /** Effets liés joués depuis le lancement (auto-test). */
    public static int played() {
        return played;
    }

    /** Effets codés remplacés depuis le lancement (auto-test). */
    public static int replaced() {
        return replaced;
    }

    /** Table publiée reçue ({@code null} : retrait ou déconnexion). Faux si elle est refusée (rien ne change). */
    public static boolean applyPublished(byte[] json) {
        if (json == null) {
            table = FxBindings.EMPTY;
            clear();
            return true;
        }
        try {
            table = FxBindings.parse(json);
        } catch (DataException e) {
            ArcadiaDungeon.LOGGER.warn("fx event=bindings_refused : {}", e.getMessage());
            return false;
        }
        clear();
        return true;
    }

    /** Auto-test et Atelier hors ligne : pose une table sans passer par le serveur. */
    public static void local(FxBindings value) {
        table = value == null ? FxBindings.EMPTY : value;
        clear();
    }

    static void clear() {
        CHESTS.clear();
        FxBindWatch.clear();
    }

    // ---------------------------------------------------------------- effets codés

    /**
     * Effet codé reçu : joue ses effets liés (toutes phases, puis sa phase). Vrai si l'un d'eux le remplace (l'effet
     * codé n'est alors pas joué).
     */
    static boolean onEffect(SkillFx fx) {
        boolean general = table.uses(FxBindings.EFFECT);
        if (!general && !table.uses(FxBindings.BOSS) || fx.effectId().startsWith(FxEffectLimits.EFFECT_PREFIX)) {
            return false;
        }
        Entity owner = null;
        List<List<FxBinding>> lists = List.of();
        // Liaison propre au boss lanceur d'abord ({@code boss:<type>@<moment>}), sinon la liaison générale.
        String event = table.uses(FxBindings.BOSS) ? FxBindings.bossEvent(fx.effectId()) : "";
        if (!event.isEmpty()) {
            owner = entity(fx.casterId());
            if (owner != null) {
                List<FxBinding> own = table.forHook(FxBindings.bossHook(
                        com.arcadia.dungeon.entity.enemy.EnemyKey.of(owner),
                        event));
                if (!own.isEmpty()) {
                    lists = List.of(own);
                }
            }
        }
        if (lists.isEmpty() && general) {
            List<FxBinding> any = table.forHook(FxBindings.effectHook(fx.effectId(), -1));
            List<FxBinding> phase = table.forHook(FxBindings.effectHook(fx.effectId(), fx.phase()));
            if (any.isEmpty() && phase.isEmpty()) {
                return false;
            }
            lists = List.of(any, phase);
            owner = entity(fx.casterId());
        }
        if (lists.isEmpty()) {
            return false;
        }
        boolean replace = false;
        int n = 0;
        for (List<FxBinding> list : lists) {
            for (FxBinding binding : list) {
                if (!binding.hasFx()) {
                    // État seul : joué par le serveur, rien à montrer ici ; l'effet codé reste.
                    continue;
                }
                boolean ok = play(binding, owner, fx.x(), fx.y(), fx.z(), fx.yaw(), fx.seed() + 0x9E3779B9L * ++n,
                        fx.startTick());
                replace |= ok && binding.replace();
            }
        }
        if (replace) {
            replaced++;
        }
        return replace;
    }

    /** Entité de cet identifiant dans le niveau du client, {@code null} si absente. */
    static Entity entity(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (id == null || mc.level == null || NOBODY.equals(id)) {
            return null;
        }
        Entity player = mc.level.getPlayerByUUID(id);
        if (player != null) {
            return player;
        }
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (id.equals(entity.getUUID())) {
                return entity;
            }
        }
        return null;
    }

    /**
     * Joue une liaison à son point d'attache. Faux si son effet est inconnu de ce client (repli sur l'effet codé).
     */
    static boolean play(FxBinding binding, Entity owner, double x, double y, double z, float yaw, long seed,
                        long startTick) {
        if (FxLibrary.get(binding.fx()) == null) {
            return false;
        }
        FxAnchor.resolve(binding.at(), owner, x, y, z, 1);
        FxInstance slot = FxEngine.start(new SkillFx(FxEffectLimits.effectId(binding.fx()), 0, FxAnchor.x,
                FxAnchor.y, FxAnchor.z, yaw, seed, owner == null ? NOBODY : owner.getUUID(), startTick));
        if (slot != null && !FxBindings.TARGET.equals(binding.at()) && owner != null) {
            // L'effet part du porteur : le point de l'événement devient la cible des trajectoires.
            double d = (x - FxAnchor.x) * (x - FxAnchor.x) + (y - FxAnchor.y) * (y - FxAnchor.y)
                    + (z - FxAnchor.z) * (z - FxAnchor.z);
            // Un point sur le porteur lui-même (événement de clip) n'est pas une cible.
            if (d > 0.25 && owner.distanceToSqr(x, y, z) > 0.25) {
                slot.hasTarget = true;
                slot.tx = x;
                slot.ty = y;
                slot.tz = z;
            }
        }
        if (slot != null && binding.follow() && owner != null) {
            slot.follow = owner;
            slot.followAt = binding.at();
        }
        played++;
        return true;
    }

    /** Joue tout de suite les liaisons d'un crochet déclenché (chute, piège, ouverture). Rend le nombre joué. */
    static int fire(String hook, Entity owner, double x, double y, double z, float yaw, long seed) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return 0;
        }
        int n = 0;
        for (FxBinding binding : table.forHook(hook)) {
            if (play(binding, owner, x, y, z, yaw, seed + n, mc.level.getGameTime())) {
                n++;
            }
        }
        return n;
    }

    /** Durée d'une aura avant de la relancer : la vie de son effet (au moins une seconde). */
    static int life(FxBinding binding) {
        FxLibrary.Compiled compiled = FxLibrary.get(binding.fx());
        return compiled == null ? 100 : Math.max(20, compiled.effect.life());
    }

    // ---------------------------------------------------------------- clips

    /** Effets proposés aux événements de clip : ceux de la liste blanche, puis {@code fx:<id>} des effets connus. */
    public static List<String> clipFxIds() {
        List<String> out = new java.util.ArrayList<>(AnimEvents.FX_IDS);
        for (String id : FxLibrary.ids()) {
            out.add(AnimEvents.DATA_FX + id);
        }
        return out;
    }

    /**
     * Événement {@code fx:<id>[@<attache>]} d'un clip, joué autour de {@code owner} (entité) ou du point donné (bloc).
     * Faux si l'événement est mal formé ou l'effet inconnu.
     */
    public static boolean clip(String event, Entity owner, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !AnimEvents.dataFx(event)) {
            return false;
        }
        String body = event.substring(AnimEvents.DATA_FX.length());
        int at = body.indexOf('@');
        String id = at < 0 ? body : body.substring(0, at);
        String anchor = at < 0 ? FxBindings.FEET : body.substring(at + 1);
        float yaw = owner == null ? 0 : owner.getYRot();
        long seed = (owner == null ? BlockPos.containing(x, y, z).asLong() : owner.getId()) * 31L
                + mc.level.getGameTime();
        // Un effet de clip suit son porteur : il naît sur une pose et l'accompagne.
        return play(new FxBinding("", id, false, anchor, owner != null), owner, x, y, z, yaw, seed,
                mc.level.getGameTime());
    }

    // ---------------------------------------------------------------- coffres

    /**
     * Coffre dessiné à cette image : aura tant qu'il est fermé, liaisons d'ouverture au moment où il s'ouvre pour
     * ce joueur. Sortie immédiate sans liaison de coffre.
     */
    public static void chest(BlockPos pos, ChestStyle style, boolean open, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (!table.uses(FxBindings.CHEST) || mc.level == null || style == null) {
            return;
        }
        long now = mc.level.getGameTime();
        long[] seen = CHESTS.get(pos.asLong());
        if (seen == null) {
            if (CHESTS.size() >= 256) {
                CHESTS.clear();
            }
            seen = new long[FxBindings.MAX_PER_HOOK + 2];
            seen[FxBindings.MAX_PER_HOOK] = open ? 1 : 0;
            CHESTS.put(pos.asLong(), seen);
        }
        boolean was = seen[FxBindings.MAX_PER_HOOK] == 1;
        seen[FxBindings.MAX_PER_HOOK] = open ? 1 : 0;
        if (open && !was) {
            fire(FxBindings.hook(FxBindings.CHEST, style.id(), "open"), null, x, y, z, 0, pos.asLong());
        }
        // Appelé à chaque image : la table n'est relue qu'à l'échéance de la prochaine aura (case après « ouvert »).
        int next = FxBindings.MAX_PER_HOOK + 1;
        if (open || now >= seen[next] - 600 && now < seen[next]
                || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z) > AURA_RANGE * AURA_RANGE) {
            return;
        }
        List<FxBinding> aura = table.forHook(FxBindings.hook(FxBindings.CHEST, style.id(), FxBindings.AURA));
        long soonest = now + 20;
        for (int i = 0; i < aura.size() && i < FxBindings.MAX_PER_HOOK; i++) {
            if (now >= seen[i] || now < seen[i] - 600) {
                FxBinding binding = aura.get(i);
                seen[i] = now + life(binding);
                play(binding, null, x, y, z, 0, pos.asLong() + i, now);
            }
            soonest = i == 0 ? seen[i] : Math.min(soonest, seen[i]);
        }
        seen[next] = soonest;
    }
}
