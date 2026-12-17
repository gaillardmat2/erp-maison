package fr.erpmaison.domaine;

/**
 * Les sortes de champs qu'une app du Studio peut avoir. Chacune a un libelle
 * (affiche a l'ecran) et ses propres regles de saisie (dans StudioService).
 */
public enum TypeChamp {
    /** Un texte court, sur une ligne (200 caracteres au plus). */
    TEXTE("Texte"),
    /** Un texte long, sur plusieurs lignes (4000 caracteres au plus). */
    NOTES("Long texte (notes)"),
    /** Un nombre, entier ou a virgule. */
    NOMBRE("Nombre"),
    /** Une date (jour, mois, annee). */
    DATE("Date"),
    /** Une case a cocher : oui ou non. */
    OUI_NON("Oui / non"),
    /** Une valeur parmi une liste fixee a la creation du champ. */
    CHOIX("Liste de choix"),
    /** Une adresse e-mail, verifiee et cliquable. */
    EMAIL("E-mail"),
    /** Un numero de telephone, verifie et cliquable. */
    TELEPHONE("Téléphone"),
    /** Une fiche d'une autre app du Studio (par exemple, le materiel prete). */
    LIEN("Lien vers une autre app");

    /** Le nom affiche a l'ecran (« Liste de choix »). */
    private final String libelle;

    /**
     * Appele par Java pour chaque valeur de la liste ci-dessus (TEXTE("Texte")...) :
     * range son libelle. En base, c'est le nom de la valeur (« CHOIX ») qui est
     * enregistre, pas le libelle.
     *
     * @param libelle le nom affiche a l'ecran
     */
    TypeChamp(String libelle) {
        this.libelle = libelle;
    }

    /** @return le nom affiche a l'ecran (« Liste de choix ») */
    public String getLibelle() {
        return libelle;
    }
}
