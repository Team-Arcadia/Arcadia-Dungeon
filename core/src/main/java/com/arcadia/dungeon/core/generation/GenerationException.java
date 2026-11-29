package com.arcadia.dungeon.core.generation;

/** Aucun plan valable n'a pu être construit avec ce kit et cette seed. */
public class GenerationException extends RuntimeException {

    public GenerationException(String message) {
        super(message);
    }
}
