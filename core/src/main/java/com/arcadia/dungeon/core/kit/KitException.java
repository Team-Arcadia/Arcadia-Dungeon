package com.arcadia.dungeon.core.kit;

/** Manifeste illisible ou kit qui ne respecte pas le contrat. */
public class KitException extends RuntimeException {

    public KitException(String message) {
        super(message);
    }
}
