package com.arcadia.dungeon.core.enemy;

import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyForm;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyParser;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyWriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** La fiche « Nouvel ennemi » écrit une définition que le lecteur du serveur accepte, et se relit sans perte. */
class CustomEnemyFormTest {

    private static final String ID = "arcadia_dungeon:essai";

    @Test
    void ficheNeuveAcceptee() {
        CustomEnemyForm form = CustomEnemyForm.blank("astral_colossus");
        form.name = "Gardien";
        CustomEnemyDefinition d = CustomEnemyParser.parse(ID, form.json().toString());
        assertEquals("Gardien", d.name());
        assertEquals(1, d.attacks().size());
        assertNull(d.boss());
    }

    @Test
    void bossAvecPhasesEtRenforts() {
        CustomEnemyForm form = CustomEnemyForm.blank("astral_colossus");
        form.name = "Roi";
        form.health = "300";
        form.width = "2";
        form.height = "4";
        form.style = "mixed";
        form.boss = true;
        CustomEnemyForm.Phase p = form.addPhase();
        p.invulnerable = "20";
        p.reinforcements = "arcadia_dungeon:soldier*2";
        CustomEnemyForm.Attack a = form.addAttack();
        a.phases = "2";
        a.range = "6";
        CustomEnemyDefinition d = CustomEnemyParser.parse(ID, form.json().toString());
        assertEquals(1, d.boss().phases().size());
        assertEquals(2, d.boss().phases().getFirst().reinforcementCount());
        assertEquals(java.util.List.of(2), d.attacks().get(1).phases());
        assertEquals(CustomEnemyDefinition.Style.MIXED, d.movement().style());

        CustomEnemyForm back = CustomEnemyForm.of(ID, CustomEnemyWriter.json(d));
        assertEquals(CustomEnemyWriter.write(d),
                CustomEnemyWriter.write(CustomEnemyParser.parse(ID, back.json().toString())));
    }

    /** Audit M-3 : un clip de phase choisi dans la fiche (sans durée) reçoit une durée et sera joué. */
    @Test
    void clipDePhaseSansDureeEstJoue() {
        CustomEnemyForm form = CustomEnemyForm.blank("astral_colossus");
        form.name = "Hurleur";
        form.boss = true;
        form.addPhase().clip = "roar";
        CustomEnemyDefinition.Phase phase = CustomEnemyParser.parse(ID, form.json().toString()).boss().phases().getFirst();
        assertEquals("roar", phase.clip());
        assertEquals(CustomEnemyDefinition.Phase.DEFAULT_CLIP_TICKS, phase.clipTicks());
    }
}
