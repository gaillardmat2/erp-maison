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

    private final String libelle;

    RoleOrganisation(String libelle) {
        this.libelle = libelle;
    }

    /** Ce qu'on affiche a l'ecran. */
    public String getLibelle() {
        return libelle;
    }

    /** Peut-il gerer les membres, les apps et lire le journal ? */
    public boolean peutAdministrer() {
        return this == PROPRIETAIRE || this == ADMIN;
    }
}
