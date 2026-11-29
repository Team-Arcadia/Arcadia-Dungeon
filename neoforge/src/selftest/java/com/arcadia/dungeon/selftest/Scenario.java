package com.arcadia.dungeon.selftest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Un scénario : des étapes jouées une par tick client. ACT (une action), WAIT (n ticks), UNTIL (condition, avec un délai
 * en ticks), SHOT (capture de l'image suivante), CHECK (vérification : {@code null} si elle tient, sinon ce qu'on a vu).
 * Une exception ou un délai dépassé arrête le scénario (les étapes {@link #always()} jouent quand même) ; un CHECK raté
 * est noté et le scénario continue.
 */
final class Scenario {

    enum Kind { ACT, WAIT, UNTIL, SHOT, CHECK }

    static final class Step {
        final Kind kind;
        final String name;
        final int ticks;
        final Runnable act;
        final BooleanSupplier cond;
        final Supplier<String> check;
        boolean always;

        Step(Kind kind, String name, int ticks, Runnable act, BooleanSupplier cond, Supplier<String> check) {
            this.kind = kind;
            this.name = name;
            this.ticks = ticks;
            this.act = act;
            this.cond = cond;
            this.check = check;
        }
    }

    final String name;
    final List<Step> steps = new ArrayList<>();

    Scenario(String name) {
        this.name = name;
    }

    private Scenario add(Step step) {
        steps.add(step);
        return this;
    }

    Scenario act(String name, Runnable r) {
        return add(new Step(Kind.ACT, name, 0, r, null, null));
    }

    Scenario waitTicks(int n) {
        return add(new Step(Kind.WAIT, "attente " + n, n, null, null, null));
    }

    Scenario until(String name, int timeoutTicks, BooleanSupplier c) {
        return add(new Step(Kind.UNTIL, name, timeoutTicks, null, c, null));
    }

    Scenario shot(String name) {
        return add(new Step(Kind.SHOT, name, 100, null, null, null));
    }

    Scenario check(String name, Supplier<String> c) {
        return add(new Step(Kind.CHECK, name, 0, null, null, c));
    }

    Scenario expect(String name, BooleanSupplier c, Supplier<String> seen) {
        return check(name, () -> c.getAsBoolean() ? null : seen.get());
    }

    Scenario always() {
        steps.get(steps.size() - 1).always = true;
        return this;
    }

    Scenario then(Consumer<Scenario> part) {
        part.accept(this);
        return this;
    }
}
