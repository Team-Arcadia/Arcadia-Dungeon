package com.arcadia.dungeon.core.economy;

/**
 * Bourse d'un joueur : rouages et nombre d'achats faits (il change la graine des offres : après un achat, le marchand
 * propose d'autres pièces). Valeur immuable.
 */
public record Wallet(int balance, int purchases) {

    public static final Wallet EMPTY = new Wallet(0, 0);

    public Wallet {
        if (balance < 0 || balance > Economy.MAX_BALANCE || purchases < 0) {
            throw new IllegalArgumentException("bourse invalide : " + balance + ", " + purchases);
        }
    }

    /** Ajoute des rouages, plafonnés. */
    public Wallet credit(int amount) {
        return new Wallet((int) Math.min(Economy.MAX_BALANCE, (long) balance + Math.max(0, amount)), purchases);
    }

    public boolean canPay(int price) {
        return price >= 0 && balance >= price;
    }

    /** Paie un achat ; le compteur d'achats avance. */
    public Wallet buy(int price) {
        if (!canPay(price)) {
            throw new IllegalStateException("fonds insuffisants : " + balance + " < " + price);
        }
        return new Wallet(balance - price, purchases == Integer.MAX_VALUE ? 0 : purchases + 1);
    }
}
