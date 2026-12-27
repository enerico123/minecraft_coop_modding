package com.enerico.coffeeshop;

import java.util.Locale;

/**
 * Les 5 produits du Coffee Shop. TOUT ce qui les différencie est ici : prix, nombre de bouffées,
 * durée d'inspiration, quantité / taille / couleur de la fumée, hauteur des sons.
 * (Pour équilibrer ou changer un prix, c'est ce fichier et rien d'autre.)
 */
public enum Produit {
    //          id                         prix  bouffées durée brûle  fumée: nombre taille vie  vitesse couleur   sonInsp sonSouf
    CIGARETTE("cigarette",                  1.0,   8,  50, true,   22, 0.34f, 60, 0.070f, 0xD8D8D8, 1.00f, 1.00f),
    PUFF("puff",                            1.0,  40,  45, false,  28, 0.50f, 70, 0.075f, 0xFFEAF6, 1.18f, 1.12f),
    CIGARE("cigare",                        1.0,  14,  70, true,   28, 0.50f, 95, 0.055f, 0xBDB4AA, 0.82f, 0.78f),
    CE("cigarette_electronique",            1.0,  60,  55, false,  32, 0.58f, 75, 0.080f, 0xF2FAFF, 1.10f, 1.05f),
    JOINT("joint",                          1.0,  10,  60, true,   26, 0.46f, 85, 0.060f, 0xD2DACB, 0.90f, 0.90f);

    /** Nom de l'objet dans le jeu (enerico_coffee_shop:<id>). */
    public final String id;
    public final double prix;
    /** Nombre de bouffées avant que l'objet soit fini. */
    public final int bouffees;
    /** Durée maximale d'inspiration (ticks) : si on tient plus longtemps, on souffle tout seul. */
    public final int dureeMax;
    /** Objet qui brûle : braise qui crépite et petite volute de fumée pendant l'inspiration. */
    public final boolean brule;
    /** Nombre de particules d'un souffle complet. */
    public final int fumeeNombre;
    public final float fumeeTaille;
    /** Durée de vie d'une particule (ticks). */
    public final int fumeeVie;
    public final float fumeeVitesse;
    public final int fumeeCouleur;
    public final float sonInspiration;
    public final float sonSouffle;

    Produit(String id, double prix, int bouffees, int dureeMax, boolean brule, int fumeeNombre, float fumeeTaille,
            int fumeeVie, float fumeeVitesse, int fumeeCouleur, float sonInspiration, float sonSouffle) {
        this.id = id;
        this.prix = prix;
        this.bouffees = bouffees;
        this.dureeMax = dureeMax;
        this.brule = brule;
        this.fumeeNombre = fumeeNombre;
        this.fumeeTaille = fumeeTaille;
        this.fumeeVie = fumeeVie;
        this.fumeeVitesse = fumeeVitesse;
        this.fumeeCouleur = fumeeCouleur;
        this.sonInspiration = sonInspiration;
        this.sonSouffle = sonSouffle;
    }

    /** Idée de la quantité de fumée, de 1 (très peu) à 5 (énorme), pour l'affichage dans la boutique. */
    public int niveauFumee() {
        double score = fumeeNombre * fumeeTaille;     // cigarette ~7.5, CE ~18.6
        return Math.max(1, Math.min(5, (int) Math.round(score / 3.8)));
    }

    public String formatPrix() {
        return String.format(Locale.ROOT, "%.2f $", prix);
    }

    public static Produit parIndex(int i) {
        Produit[] v = values();
        return i >= 0 && i < v.length ? v[i] : null;
    }
}
