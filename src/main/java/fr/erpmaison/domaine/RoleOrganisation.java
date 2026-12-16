package fr.erpmaison.domaine;

/**
 * Le role d'un membre dans une organisation.
 *
 * <ul>
 *   <li>{@link #PROPRIETAIRE} : tout, y compris nommer d'autres proprietaires.
 *       Une organisation garde toujours au moins un proprietaire.</li>
 *   <li>{@link #ADMIN} : gere les membres, les apps, lit le journal.</li>
 *   <li>{@link #MEMBRE} : utilise les apps de l'organisation.</li>
 * </ul>
 */
public enum RoleOrganisation {

    PROPRIETAIRE("Propriétaire"),
    ADMIN("Administrateur"),
    MEMBRE("Membre");

    /** Le nom du role tel qu'on l'affiche a l'ecran (avec accents). */
    private final String libelle;

    /**
     * Constructeur appele par Java pour chaque valeur de l'enum, avec le
     * libelle ecrit entre parentheses.
     *
     * @param libelle le nom du role affiche a l'ecran
     */
    RoleOrganisation(String libelle) {
        this.libelle = libelle;
    }

    /** @return le nom du role tel qu'on l'affiche a l'ecran (« Administrateur ») */
    public String getLibelle() {
        return libelle;
    }

    /**
     * Dit si ce role permet d'administrer l'organisation : gerer les membres,
     * gerer les apps et lire le journal.
     *
     * @return true pour PROPRIETAIRE et ADMIN, false pour MEMBRE
     */
    public boolean peutAdministrer() {
        return this == PROPRIETAIRE || this == ADMIN;
    }
}
