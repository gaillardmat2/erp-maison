package fr.erpmaison.domaine;

/**
 * Ce qu'une personne peut faire dans une app du Studio. Les niveaux sont
 * ranges du plus faible au plus fort : chaque niveau permet tout ce que
 * permettent ceux d'avant.
 */
public enum NiveauAcces {

    /** L'app est cachee : elle n'apparait pas, et son adresse repond « introuvable ». */
    AUCUN("Ne voit pas l'app"),
    /** La personne consulte les fiches, sans pouvoir les changer. */
    VOIR("Consulte les fiches"),
    /** La personne consulte, ajoute, modifie et supprime les fiches. */
    MODIFIER("Consulte et modifie les fiches");

    private final String libelle;

    /**
     * @param libelle le texte affiche a l'ecran
     */
    NiveauAcces(String libelle) {
        this.libelle = libelle;
    }

    /** @return le texte affiche a l'ecran (« Consulte les fiches ») */
    public String getLibelle() {
        return libelle;
    }

    /** @return true si ce niveau permet de voir l'app et ses fiches */
    public boolean peutVoir() {
        return this != AUCUN;
    }

    /** @return true si ce niveau permet d'ajouter, modifier et supprimer des fiches */
    public boolean peutModifier() {
        return this == MODIFIER;
    }

    /**
     * Le plus fort de deux niveaux (ils sont ranges du plus faible au plus fort).
     *
     * @param autre l'autre niveau, ou null (alors c'est celui-ci qui compte)
     * @return le plus fort des deux
     */
    public NiveauAcces auMoins(NiveauAcces autre) {
        return autre != null && autre.compareTo(this) > 0 ? autre : this;
    }
}
