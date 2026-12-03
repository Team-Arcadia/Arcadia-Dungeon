package com.arcadia.dungeon.model;

/**
 * Porteur d'un état d'animation forcé, synchronisé vers les clients : entités et blocs-entités du mod dont le rendu
 * joue alors le clip de cet état en boucle à la place de ses animations habituelles (mannequins de l'Atelier,
 * commandes d'essai). L'état n'est envoyé qu'à son changement.
 */
public interface ClipHost {

    /** État de clip forcé ; vide : aucun (animations habituelles). */
    String clipState();

    /**
     * Force un état (vide ou {@code null} : aucun). Le nom doit passer
     * {@link com.arcadia.dungeon.core.anim.AnimJson#validState} : à l'appelant de le vérifier.
     */
    void playState(String state);

    /** Modèle porté quand il est connu (ses clips publiés sont alors vérifiables), sinon vide. */
    default String clipModel() {
        return "";
    }
}
