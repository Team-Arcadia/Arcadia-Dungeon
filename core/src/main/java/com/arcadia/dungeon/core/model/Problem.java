package com.arcadia.dungeon.core.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Refus lié à un modèle ou à un clip : un code stable et quelques arguments courts, jamais une phrase. Le texte est
 * choisi par celui qui l'affiche (clé de traduction {@code arcadia_dungeon.model.problem.<code>} côté jeu). Sous
 * forme de chaîne, un refus s'écrit {@code code|arg|arg} ; la chaîne vide veut dire « aucun refus ».
 *
 * @param code lettres minuscules, chiffres et {@code _}, {@value #MAX_CODE} caractères au plus
 * @param args au plus {@value #MAX_ARGS} arguments de {@value #MAX_ARG} caractères au plus
 */
public record Problem(String code, List<String> args) {

    public static final int MAX_CODE = 48;
    public static final int MAX_ARGS = 8;
    public static final int MAX_ARG = 64;
    public static final char SEPARATOR = '|';
    /** Code d'un refus qui en enveloppe un autre : premier argument l'état du clip, la suite le refus du clip. */
    public static final String IN_CLIP = "in_clip";
    /** Code de secours : texte reçu qui n'est pas un refus codé (premier argument : ce texte, coupé). */
    public static final String OTHER = "other";

    public Problem {
        code = validCode(code) ? code : OTHER;
        List<String> kept = new ArrayList<>();
        if (args != null) {
            for (String arg : args) {
                if (kept.size() >= MAX_ARGS) {
                    break;
                }
                kept.add(clean(arg));
            }
        }
        args = List.copyOf(kept);
    }

    /** Refus sous forme de chaîne ; les arguments sont nettoyés et coupés. */
    public static String of(String code, Object... args) {
        List<String> list = new ArrayList<>();
        for (Object arg : args) {
            list.add(String.valueOf(arg));
        }
        return new Problem(code, list).encode();
    }

    /** Enveloppe le refus d'un clip avec le nom de son état ; un refus vide reste vide. */
    public static String inClip(String state, String problem) {
        if (problem == null || problem.isEmpty()) {
            return "";
        }
        Problem inner = decode(problem);
        List<String> args = new ArrayList<>();
        args.add(state);
        args.add(inner.code());
        args.addAll(inner.args());
        return new Problem(IN_CLIP, args).encode();
    }

    /** Refus enveloppé par {@link #IN_CLIP}, ou {@code null} si ce refus n'en enveloppe pas. */
    public Problem inner() {
        if (!IN_CLIP.equals(code) || args.size() < 2) {
            return null;
        }
        return new Problem(args.get(1), args.subList(2, args.size()));
    }

    public String encode() {
        StringBuilder out = new StringBuilder(code);
        for (String arg : args) {
            out.append(SEPARATOR).append(arg);
        }
        return out.toString();
    }

    /** Relit une chaîne ; un texte qui n'est pas un refus codé devient {@link #OTHER} avec ce texte en argument. */
    public static Problem decode(String text) {
        if (text == null || text.isEmpty()) {
            return new Problem(OTHER, List.of());
        }
        int cut = text.indexOf(SEPARATOR);
        String code = cut < 0 ? text : text.substring(0, cut);
        if (!validCode(code)) {
            return new Problem(OTHER, List.of(text));
        }
        List<String> args = new ArrayList<>();
        while (cut >= 0 && args.size() < MAX_ARGS) {
            int next = text.indexOf(SEPARATOR, cut + 1);
            args.add(text.substring(cut + 1, next < 0 ? text.length() : next));
            cut = next;
        }
        return new Problem(code, args);
    }

    public static boolean validCode(String code) {
        if (code == null || code.isEmpty() || code.length() > MAX_CODE) {
            return false;
        }
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_')) {
                return false;
            }
        }
        return true;
    }

    private static String clean(String arg) {
        if (arg == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(Math.min(arg.length(), MAX_ARG));
        for (int i = 0; i < arg.length() && out.length() < MAX_ARG; i++) {
            char c = arg.charAt(i);
            out.append(c == SEPARATOR ? '/' : c < ' ' || c == 0x7F ? ' ' : c);
        }
        return out.toString();
    }
}
