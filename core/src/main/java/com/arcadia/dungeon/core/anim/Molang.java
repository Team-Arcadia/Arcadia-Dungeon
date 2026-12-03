package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.json.DataException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sous-ensemble de Molang que l'import Bedrock sait cuire en clés : nombres, {@code + - * /}, parenthèses, moins
 * unaire, {@code q.anim_time} / {@code query.anim_time} (secondes), {@code math.pi} et les fonctions
 * {@code math.sin}, {@code math.cos} (angles en degrés, comme Molang), {@code math.abs}, {@code math.sqrt},
 * {@code math.min}, {@code math.max}, {@code math.clamp}, {@code math.lerp}. Tout le reste (variables, autres
 * requêtes, conditions, affectations) est refusé avec un message qui nomme l'expression.
 *
 * <p>Analyseur écrit ici, à descente récursive, borné en longueur et en profondeur : ni moteur de script ni
 * réflexion. Une expression analysée est un petit arbre immuable, évalué sans effet de bord.
 */
public final class Molang {

    /** Longueur d'une expression au plus. */
    public static final int MAX_LENGTH = 256;
    /** Imbrication (parenthèses, appels, moins unaires) au plus. */
    public static final int MAX_DEPTH = 24;
    /** Longueur de l'expression citée dans un message de refus. */
    public static final int SHOWN = 60;

    private static final int NUM = 0, TIME = 1, ADD = 2, SUB = 3, MUL = 4, DIV = 5, NEG = 6, CALL = 7;
    private static final String[] FUNCTIONS = {"math.sin", "math.cos", "math.abs", "math.sqrt", "math.min", "math.max",
            "math.clamp", "math.lerp"};
    private static final int[] ARITY = {1, 1, 1, 1, 2, 2, 3, 3};

    /** Expression analysée. */
    public static final class Expr {
        private final String source;
        private final Node root;
        private final boolean timed;

        private Expr(String source, Node root, boolean timed) {
            this.source = source;
            this.root = root;
            this.timed = timed;
        }

        /** Vrai si la valeur dépend du temps de l'animation (à cuire en clés) ; faux : constante. */
        public boolean timed() {
            return timed;
        }

        public String source() {
            return source;
        }

        /** Valeur au temps donné, en secondes ; refus si elle n'est pas un nombre fini (division par zéro…). */
        public double at(double seconds) {
            double v = root.eval(seconds);
            if (!Double.isFinite(v)) {
                throw refuse(source, "molang_not_finite");
            }
            return v;
        }
    }

    private record Node(int kind, double value, int function, Node[] args) {
        double eval(double t) {
            return switch (kind) {
                case NUM -> value;
                case TIME -> t;
                case ADD -> args[0].eval(t) + args[1].eval(t);
                case SUB -> args[0].eval(t) - args[1].eval(t);
                case MUL -> args[0].eval(t) * args[1].eval(t);
                case DIV -> args[0].eval(t) / args[1].eval(t);
                case NEG -> -args[0].eval(t);
                default -> call(t);
            };
        }

        private double call(double t) {
            double a = args[0].eval(t);
            return switch (function) {
                case 0 -> Math.sin(Math.toRadians(a));
                case 1 -> Math.cos(Math.toRadians(a));
                case 2 -> Math.abs(a);
                case 3 -> Math.sqrt(a);
                case 4 -> Math.min(a, args[1].eval(t));
                case 5 -> Math.max(a, args[1].eval(t));
                case 6 -> Math.max(args[1].eval(t), Math.min(args[2].eval(t), a));
                default -> a + (args[1].eval(t) - a) * args[2].eval(t);
            };
        }
    }

    private final String shown;
    private final String text;
    private int pos;
    private boolean timed;

    private Molang(String shown, String text) {
        this.shown = shown;
        this.text = text;
    }

    /** Constante déjà connue (valeur numérique du fichier). */
    public static Expr constant(double value) {
        return new Expr(Double.toString(value), new Node(NUM, value, 0, null), false);
    }

    /** Analyse une expression ; {@link DataException} qui la nomme si elle sort du sous-ensemble. */
    public static Expr parse(String expression) {
        String source = expression == null ? "" : expression;
        if (source.length() > MAX_LENGTH) {
            throw refuse(source, "molang_too_long", MAX_LENGTH);
        }
        Molang p = new Molang(source, source.toLowerCase(Locale.ROOT));
        p.blanks();
        if (p.pos >= p.text.length()) {
            throw refuse(source, "molang_empty");
        }
        Node root = p.sum(0);
        p.blanks();
        if (p.pos < p.text.length()) {
            throw refuse(source, "molang_trailing", show(p.text.substring(p.pos), 12));
        }
        return new Expr(source, root, p.timed);
    }

    private Node sum(int depth) {
        Node left = product(depth);
        while (true) {
            blanks();
            char c = peek();
            if (c != '+' && c != '-') {
                return left;
            }
            pos++;
            left = new Node(c == '+' ? ADD : SUB, 0, 0, new Node[] {left, product(depth)});
        }
    }

    private Node product(int depth) {
        Node left = unary(depth);
        while (true) {
            blanks();
            char c = peek();
            if (c != '*' && c != '/') {
                return left;
            }
            pos++;
            left = new Node(c == '*' ? MUL : DIV, 0, 0, new Node[] {left, unary(depth)});
        }
    }

    private Node unary(int depth) {
        if (depth > MAX_DEPTH) {
            throw refuse(shown, "molang_too_deep");
        }
        blanks();
        char c = peek();
        if (c == '-') {
            pos++;
            return new Node(NEG, 0, 0, new Node[] {unary(depth + 1)});
        }
        if (c == '+') {
            pos++;
            return unary(depth + 1);
        }
        if (c == '(') {
            pos++;
            Node inner = sum(depth + 1);
            expect(')');
            return inner;
        }
        if (c >= '0' && c <= '9' || c == '.') {
            return number();
        }
        if (c >= 'a' && c <= 'z' || c == '_') {
            return name(depth);
        }
        if (pos >= text.length()) {
            throw refuse(shown, "molang_unexpected_end");
        }
        throw refuse(shown, "molang_unexpected", show(String.valueOf(c), 4));
    }

    private Node number() {
        int start = pos;
        while (pos < text.length() && (digit(text.charAt(pos)) || text.charAt(pos) == '.')) {
            pos++;
        }
        // Exposant : seulement s'il est suivi de chiffres (« 2e3 », « 1e-2 »).
        if (peek() == 'e') {
            int after = pos + 1;
            if (after < text.length() && (text.charAt(after) == '+' || text.charAt(after) == '-')) {
                after++;
            }
            if (after < text.length() && digit(text.charAt(after))) {
                pos = after;
                while (pos < text.length() && digit(text.charAt(pos))) {
                    pos++;
                }
            }
        }
        try {
            double v = Double.parseDouble(text.substring(start, pos));
            if (Double.isFinite(v)) {
                return new Node(NUM, v, 0, null);
            }
        } catch (NumberFormatException e) {
            // Refusé ci-dessous.
        }
        throw refuse(shown, "molang_bad_number", show(text.substring(start, pos), 16));
    }

    private Node name(int depth) {
        int start = pos;
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (!(c >= 'a' && c <= 'z' || digit(c) || c == '_' || c == '.')) {
                break;
            }
            pos++;
        }
        String id = text.substring(start, pos);
        blanks();
        if (peek() != '(') {
            if (id.equals("q.anim_time") || id.equals("query.anim_time")) {
                timed = true;
                return new Node(TIME, 0, 0, null);
            }
            if (id.equals("math.pi")) {
                return new Node(NUM, Math.PI, 0, null);
            }
            throw refuse(shown, "molang_unknown_name", show(id, 32));
        }
        int function = -1;
        for (int i = 0; i < FUNCTIONS.length; i++) {
            if (FUNCTIONS[i].equals(id)) {
                function = i;
            }
        }
        if (function < 0) {
            throw refuse(shown, "molang_unknown_function", show(id, 32));
        }
        pos++;
        List<Node> args = new ArrayList<>();
        blanks();
        if (peek() != ')') {
            do {
                if (args.size() >= 3) {
                    throw refuse(shown, "molang_too_many_args", id);
                }
                args.add(sum(depth + 1));
                blanks();
            } while (take(','));
        }
        expect(')');
        if (args.size() != ARITY[function]) {
            throw refuse(shown, "molang_arity", id, ARITY[function]);
        }
        return new Node(CALL, 0, function, args.toArray(new Node[0]));
    }

    private boolean take(char c) {
        if (peek() == c) {
            pos++;
            return true;
        }
        return false;
    }

    private void expect(char c) {
        blanks();
        if (!take(c)) {
            throw refuse(shown, "molang_expected", c);
        }
    }

    private char peek() {
        return pos < text.length() ? text.charAt(pos) : '\0';
    }

    private void blanks() {
        while (pos < text.length() && text.charAt(pos) <= ' ') {
            pos++;
        }
    }

    private static boolean digit(char c) {
        return c >= '0' && c <= '9';
    }

    /** Refus codé : l'expression citée est le premier argument. */
    private static DataException refuse(String expression, String code, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = show(expression, SHOWN);
        System.arraycopy(args, 0, all, 1, args.length);
        return new DataException(Problem.of(code, all));
    }

    /** Texte cité dans un message : tronqué, sans caractère de contrôle ni guillemet. */
    static String show(String text, int max) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length() && i < max; i++) {
            char c = text.charAt(i);
            out.append(c < ' ' || c == '"' || c == '\\' || c == 0x7F ? '?' : c);
        }
        return text.length() > max ? out + "…" : out.toString();
    }
}
