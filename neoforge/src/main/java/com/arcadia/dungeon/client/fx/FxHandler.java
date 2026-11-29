package com.arcadia.dungeon.client.fx;

/**
 * Le dessin d'un effet. Le rendu est pur en fonction de l'âge : même âge, même image, chez tous les joueurs.
 * Les à-côtés (sons par paliers, particules, caméra) passent par {@link #tick}, une fois par tick client.
 * Enregistré par identifiant d'effet dans {@link FxEngine#register}.
 */
public interface FxHandler {

    /** Durée de l'effet en ticks ; au-delà il est retiré. */
    int durationTicks(FxInstance fx);

    /** Appelé une fois à l'arrivée (couleur, origine, sons d'ouverture). Facultatif. */
    default void start(FxInstance fx, float distanceToCamera) {}

    /**
     * Appelé à chaque tick client tant que l'effet vit, {@code age} entier depuis le départ (un message reçu en
     * retard commence donc à un âge positif : les paliers se déclenchent avec {@link FxSounds#cue}).
     */
    default void tick(FxInstance fx, int age) {}

    /** Dessine l'effet à l'âge donné (ticks, fractions comprises) avec les primitives de {@code draw}. */
    void render(FxInstance fx, float age, FxDraw draw);
}
