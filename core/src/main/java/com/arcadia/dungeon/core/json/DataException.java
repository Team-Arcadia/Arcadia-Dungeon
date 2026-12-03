package com.arcadia.dungeon.core.json;

import java.util.List;

/** Fichier de données illisible ou qui ne respecte pas son contrat. */
public class DataException extends RuntimeException {

    private final List<String> problems;

    public DataException(String message) {
        super(message);
        this.problems = List.of(message);
    }

    /**
     * Plusieurs refus codés : le message reste le premier (un seul code à traduire), la liste entière est gardée
     * pour qui veut tout montrer.
     */
    public DataException(List<String> problems) {
        super(problems.get(0));
        this.problems = List.copyOf(problems);
    }

    /** Tous les refus codés, le premier en tête. */
    public List<String> problems() {
        return problems;
    }
}