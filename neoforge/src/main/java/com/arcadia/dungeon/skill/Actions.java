package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.EnemyKey;
import com.arcadia.dungeon.model.FxStore;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * Actions composées côté serveur (lot FX3) : vérification à la publication (effets connus, crochet libre), index des
 * liaisons refait quand {@link FxStore} change, crochets appelés par les compétences et les attaques d'ennemis, et
 * lancement vers {@link ActionRunner}. Sans action liée, chaque crochet ne coûte qu'un test de table vide : le
 * comportement codé reste intact. Une action retirée ne lie plus rien, le code revient. Thread serveur.
 */
public final class Actions {

    /** Action liée à un crochet. */
    public record Bound(String name, FxAction action, boolean replace) {}

    private static final Map<String, Bound> INDEX = new HashMap<>();
    private static final Map<String, FxAction> PARSED = new HashMap<>();
    /** Ennemis dont l'attaque en cours a vu son action de remplacement démarrer (clés faibles). */
    private static final Map<EnemyEntity, String> REPLACING = new java.util.WeakHashMap<>();
    private static int seen = -1;

    private Actions() {}

    // ---------------------------------------------------------------- publication

    /**
     * Refus de publier l'action {@code id} (déjà relue par {@link FxStore#check}) : effet inconnu, crochet déjà pris par
     * une autre action. Chaîne vide si c'est bon. Thread serveur.
     */
    public static String publishProblem(String id, byte[] json) {
        FxAction action;
        try {
            action = FxActionJson.parse(json);
        } catch (DataException e) {
            return e.getMessage() == null ? Problem.of("fx_invalid") : e.getMessage();
        }
        for (String fx : FxActionJson.effects(action)) {
            if (!FxStore.known(fx)) {
                return Problem.of("fx_action_unknown_fx", fx);
            }
        }
        String name = id.substring(FxEffectLimits.ACTION_PREFIX.length());
        index();
        for (FxAction.Bind bind : action.binds()) {
            Bound other = INDEX.get(bind.hook());
            if (other != null && !other.name().equals(name)) {
                return Problem.of("fx_action_hook_taken", bind.hook(), other.name());
            }
        }
        return "";
    }

    // ---------------------------------------------------------------- index

    /** Action publiée de ce nom ({@code null} si inconnue ou illisible). */
    public static FxAction get(String name) {
        index();
        return PARSED.get(name);
    }

    /** Action liée à ce crochet, {@code null} sinon. */
    static Bound bound(String hook) {
        index();
        return INDEX.isEmpty() ? null : INDEX.get(hook);
    }

    private static void index() {
        if (seen == FxStore.version()) {
            return;
        }
        seen = FxStore.version();
        INDEX.clear();
        PARSED.clear();
        for (FxStore.Entry entry : FxStore.all()) {
            if (!FxEffectLimits.isAction(entry.id())) {
                continue;
            }
            String name = entry.id().substring(FxEffectLimits.ACTION_PREFIX.length());
            FxAction action;
            try {
                action = FxActionJson.parse(entry.json());
            } catch (DataException e) {
                ArcadiaDungeon.LOGGER.warn("fx event=action_unreadable id={} : {}", entry.id(), e.getMessage());
                continue;
            }
            PARSED.put(name, action);
            for (FxAction.Bind bind : action.binds()) {
                // Ordre des identifiants : en cas de conflit (fichiers posés à la main), la première garde le crochet.
                INDEX.putIfAbsent(bind.hook(), new Bound(name, action, bind.replace()));
            }
        }
    }

    // ---------------------------------------------------------------- crochets

    /**
     * Compétence lancée par {@code player} : joue l'action liée s'il y en a une. Vrai si elle remplace l'effet codé
     * (et qu'elle a bien démarré : sinon le code joue, rien n'est perdu).
     */
    public static boolean skillCast(ServerPlayer player, RunInstance run, String effect) {
        Bound bound = bound(FxAction.skillHook(effect));
        if (bound == null) {
            return false;
        }
        boolean started = ActionRunner.start(player, run, bound.name(), bound.action(), FxAction.skillHook(effect),
                bound.replace()).isEmpty();
        return started && bound.replace();
    }

    /** Liaison de cette attaque d'ennemi ({@code null} : aucune). Lecture seule, ne démarre rien. */
    public static Bound boundFor(EnemyEntity enemy, String attack) {
        return bound(FxAction.enemyHook(EnemyKey.of(enemy), attack));
    }

    /**
     * Attaque d'un ennemi générique liée par sa définition à l'action publiée {@code action} : elle démarre en
     * remplacement (crochet {@code enemy:custom:<id>@<attaque>}), avec la cible de l'attaque. Vrai si elle a démarré ;
     * sinon (action retirée, lanceur occupé) l'ennemi joue son coup au contact générique.
     */
    public static boolean customAttack(EnemyEntity enemy, String action, String attack) {
        if (!REPLACING.isEmpty()) {
            REPLACING.remove(enemy);
        }
        FxAction parsed = get(action);
        if (parsed == null) {
            return false;
        }
        String hook = FxAction.enemyHook(EnemyKey.of(enemy), attack);
        boolean started = ActionRunner.start(enemy, null, action, parsed, hook, true).isEmpty();
        if (started) {
            REPLACING.put(enemy, attack);
        }
        return started;
    }

    /**
     * Début d'une attaque d'ennemi (ou de boss) : joue l'action liée s'il y en a une. Vrai si une liaison en
     * remplacement a bien démarré (l'attaque codée ne doit alors rien jouer).
     */
    public static boolean enemyAttack(EnemyEntity enemy, String attack) {
        if (!REPLACING.isEmpty()) {
            REPLACING.remove(enemy);
        }
        index();
        if (INDEX.isEmpty()) {
            return false;
        }
        String hook = FxAction.enemyHook(EnemyKey.of(enemy), attack);
        Bound bound = INDEX.get(hook);
        if (bound != null) {
            boolean started = ActionRunner.start(enemy, null, bound.name(), bound.action(), hook, bound.replace())
                    .isEmpty();
            if (started && bound.replace()) {
                REPLACING.put(enemy, attack);
            }
            return started && bound.replace();
        }
        return false;
    }

    /**
     * Vrai si le coup codé de cette attaque est remplacé : l'action liée en remplacement a bien démarré au début de
     * cette attaque (même si elle dure moins que la préparation). Refusée (lanceur occupé, trop d'actions) ou
     * retirée, le coup codé joue : l'ennemi ne perd jamais son coup.
     */
    public static boolean replacesStrike(EnemyEntity enemy, String attack) {
        if (REPLACING.isEmpty()) {
            return false;
        }
        return attack.equals(REPLACING.remove(enemy));
    }

    /** Commande d'essai : joue l'action publiée {@code name} depuis {@code caster}. Rend le refus ou "". */
    public static String play(LivingEntity caster, RunInstance run, String name) {
        FxAction action = get(name);
        if (action == null) {
            return Problem.of("fx_not_published", FxEffectLimits.action(name));
        }
        return ActionRunner.start(caster, run, name, action, "", false);
    }

    /** Tests : index oublié. */
    static void forget() {
        seen = -1;
    }
}
