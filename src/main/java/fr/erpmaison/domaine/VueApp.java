package fr.erpmaison.domaine;

/**
 * La vue principale d'une app du Studio : la facon dont elle s'ouvre. Chaque
 * vue montre les memes fiches, presentees selon l'usage de l'app.
 */
public enum VueApp {

    /** Un tableur : chaque case se modifie sur place (materiel, cotisations). */
    GRILLE("Tableur", "▦"),
    /** Un calendrier du mois, d'apres le premier champ date (agenda, stages). */
    CALENDRIER("Calendrier", "📅"),
    /** Une carte par fiche, avec boutons appeler, e-mail, WhatsApp (contacts). */
    CARTES("Cartes", "🪪"),
    /** La liste avec recherche. */
    LISTE("Liste", "☰");

    private final String libelle;
    private final String icone;

    /**
     * @param libelle le nom de la vue, affiche sur son onglet
     * @param icone   un petit symbole devant le nom
     */
    VueApp(String libelle, String icone) {
        this.libelle = libelle;
        this.icone = icone;
    }

    /** @return le nom de la vue (« Calendrier ») */
    public String getLibelle() {
        return libelle;
    }

    /** @return le symbole de la vue */
    public String getIcone() {
        return icone;
    }

    /** @return la fin de l'adresse de la vue (« calendrier » → /studio/apps/12/calendrier) */
    public String getChemin() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
