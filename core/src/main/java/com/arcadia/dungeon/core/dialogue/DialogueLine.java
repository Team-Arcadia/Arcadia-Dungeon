package com.arcadia.dungeon.core.dialogue;

/**
 * Une réplique : clé de traduction, texte de repli (affiché si la clé manque, pour les réglages d'un serveur sans pack
 * de ressources ; vide sinon) et expression du portrait.
 */
public record DialogueLine(String text, String fallback, Expression expression) {
}
