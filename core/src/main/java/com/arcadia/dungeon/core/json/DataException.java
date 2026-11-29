package com.arcadia.dungeon.core.json;

/** Fichier de données illisible ou qui ne respecte pas son contrat. */
public class DataException extends RuntimeException {

    public DataException(String message) {
        super(message);
    }
}
