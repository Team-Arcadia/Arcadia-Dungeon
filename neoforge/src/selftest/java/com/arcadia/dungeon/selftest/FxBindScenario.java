package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.fx.FxBinds;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.fx.FxBinding;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.player.LocalPlayer;

import java.nio.charset.StandardCharsets;

/**
 * Liaisons d'effets (suite du scénario {@code fx}) : une table publiée depuis ce client revient du serveur ; un effet
 * codé de compétence est remplacé par l'effet lié aux pieds du lanceur ; une aura liée au joueur se lance seule ;
 * un événement de clip {@code fx:<id>@head} joue l'effet ; un effet lié inconnu ne remplace rien (repli sur l'effet
 * codé) ; la table retirée, plus rien n'est lié. Capture {@code fx-liaison-aura}.
 */
final class FxBindScenario {

    private static final String BOLT = "arcadia_dungeon:bolt";
    private static final String TABLE = """
            {"schema_version": 1, "bindings": [
              {"hook": "effect:arcadia_dungeon:bolt", "fx": "magic_circle", "mode": "replace", "at": "feet"},
              {"hook": "entity:minecraft:player", "fx": "class_aura", "at": "feet", "follow": true}
            ]}
            """;

    private static int start;
    private static int played;
    private static int replaced;
    private static int active;

    private FxBindScenario() {}

    static void add(Scenario s) {
        s.act("liaisons publiées depuis ce client", () -> {
                    FxBinds.applyPublished(null);
                    start = FxBinds.played();
                    FxPublish.publish(FxEffectLimits.BINDINGS, TABLE.getBytes(StandardCharsets.UTF_8));
                })
                .until("table revenue du serveur", 200, () -> FxBinds.current().all().size() == 2)
                .check("réponse acceptée", () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok()
                        ? null : "réponse : " + FxPublish.lastResult())
                .act("effet codé de compétence reçu", () -> {
                    played = FxBinds.played();
                    replaced = FxBinds.replaced();
                    active = FxEngine.activeCount();
                    FxEngine.receive(skill(BOLT));
                })
                .check("effet codé remplacé par l'effet lié", () -> FxBinds.replaced() == replaced + 1
                        && FxBinds.played() > played ? null
                        : "remplacés " + (FxBinds.replaced() - replaced) + ", joués " + (FxBinds.played() - played))
                .check("une seule case prise", () -> FxEngine.activeCount() >= active + 1 ? null
                        : "actifs : " + FxEngine.activeCount())
                // L'aura a pu partir dès l'arrivée de la table : on compte depuis la publication.
                .until("aura liée au joueur lancée", 40, () -> FxBinds.played() >= start + 2)
                .waitTicks(10)
                .shot("fx-liaison-aura")
                .check("événement de clip fx:<id>@head", () -> {
                    String problem = AnimEvents.problem(AnimEvents.FX, "fx:rune_burst@head");
                    if (problem != null) {
                        return "refusé : " + problem;
                    }
                    if (AnimEvents.problem(AnimEvents.FX, "fx:../evil") == null
                            || AnimEvents.problem(AnimEvents.FX, "fx:rune_burst@nowhere") == null) {
                        return "événement mal formé accepté";
                    }
                    LocalPlayer p = Scenarios.mc().player;
                    return FxBinds.clip("fx:rune_burst@head", p, p.getX(), p.getY(), p.getZ()) ? null
                            : "effet du clip pas joué";
                })
                .check("effet lié inconnu : l'effet codé revient", () -> {
                    FxBindings saved = FxBinds.current();
                    FxBinds.local(FxBindings.EMPTY.with(new FxBinding(FxBindings.effectHook(BOLT, -1),
                            "selftest_absent", true, FxBindings.TARGET, false)));
                    int before = FxBinds.replaced();
                    FxEngine.receive(skill(BOLT));
                    boolean kept = FxBinds.replaced() == before;
                    FxBinds.local(saved);
                    return kept ? null : "effet codé remplacé par un effet inconnu";
                })
                .act("liaisons retirées", () -> FxPublish.reset(FxEffectLimits.BINDINGS)).always()
                .until("plus aucune liaison", 200, () -> FxBinds.current().isEmpty())
                .check("rien n'est plus lié", () -> {
                    int before = FxBinds.played();
                    FxEngine.receive(skill(BOLT));
                    return FxBinds.played() == before ? null : "effet lié joué sans table";
                });
    }

    private static SkillFx skill(String id) {
        LocalPlayer p = Scenarios.mc().player;
        return new SkillFx(id, SkillFx.CAST, p.getX() + 2, p.getY(), p.getZ(), p.getYRot(), 42L, p.getUUID(),
                p.level().getGameTime());
    }
}
