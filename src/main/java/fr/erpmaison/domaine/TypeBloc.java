package fr.erpmaison.domaine;

import java.util.List;

/**
 * Les sortes de blocs d'une page de site, et pour chacune les cases a remplir
 * dans l'editeur. L'editeur (gabarit site/page.html) et la verification
 * (BlocsService) lisent cette liste : ajouter une case ici suffit pour
 * qu'elle apparaisse et soit verifiee.
 */
public enum TypeBloc {

    TITRE("Titre", "Un grand titre de section",
            new Case("texte", "Titre", Sorte.LIGNE, true)),
    TEXTE("Texte", "Un ou plusieurs paragraphes",
            new Case("texte", "Texte (une ligne vide sépare deux paragraphes)", Sorte.ZONE, true)),
    IMAGE("Image", "Une photo ou un logo envoyé sur le site",
            new Case("image", "Image", Sorte.IMAGE, true),
            new Case("legende", "Légende", Sorte.LIGNE, false)),
    BOUTON("Bouton", "Un bouton vers une page du site ou une autre adresse",
            new Case("texte", "Texte du bouton", Sorte.LIGNE, true),
            new Case("lien", "Vers (une page du site, ou une adresse https://…)", Sorte.LIEN, true)),
    HORAIRES("Horaires", "Les jours et heures d'entraînement",
            new Case("titre", "Titre", Sorte.LIGNE, false),
            new Case("lignes", "Une ligne par cours : Jour | Heure | Groupe", Sorte.ZONE, true)),
    CONTACT("Contact", "Adresse de la salle, téléphone, e-mail, carte",
            new Case("adresse", "Adresse", Sorte.ZONE, false),
            new Case("telephone", "Téléphone", Sorte.TELEPHONE, false),
            new Case("email", "E-mail", Sorte.EMAIL, false),
            new Case("carte", "Lien « Voir sur la carte »", Sorte.CASE, false)),
    FORMULAIRE("Formulaire", "Chaque envoi devient une fiche d'une app du Studio",
            new Case("app", "App du Studio qui reçoit les envois", Sorte.APP, true),
            new Case("titre", "Titre", Sorte.LIGNE, false),
            new Case("bouton", "Texte du bouton (« Envoyer »)", Sorte.LIGNE, false),
            new Case("merci", "Message après l'envoi", Sorte.LIGNE, false)),
    LISTE("Liste", "Les fiches d'une app du Studio, affichées publiquement",
            new Case("app", "App du Studio à afficher", Sorte.APP, true),
            new Case("titre", "Titre", Sorte.LIGNE, false),
            new Case("nombre", "Nombre de fiches affichées (1 à 50)", Sorte.NOMBRE, false));

    /**
     * La sorte d'une case de l'editeur : elle choisit le champ de saisie
     * affiche et la regle verifiee.
     */
    public enum Sorte {
        /** Une ligne de texte (200 caracteres au plus). */
        LIGNE,
        /** Une zone de texte (4000 caracteres au plus). */
        ZONE,
        /** Le choix d'une image du site. */
        IMAGE,
        /** Une page du site ou une adresse https://, mailto: ou tel:. */
        LIEN,
        /** Un numero de telephone. */
        TELEPHONE,
        /** Une adresse e-mail. */
        EMAIL,
        /** Une case a cocher (oui / non). */
        CASE,
        /** Le choix d'une app du Studio. */
        APP,
        /** Un nombre entier. */
        NOMBRE
    }

    /**
     * Une case a remplir dans l'editeur.
     *
     * @param nom         son nom dans le JSON du bloc (« texte »)
     * @param libelle     le texte affiche a cote de la case
     * @param sorte       sa sorte (champ de saisie et regle)
     * @param obligatoire true si le bloc ne s'affiche pas sans elle
     */
    public record Case(String nom, String libelle, Sorte sorte, boolean obligatoire) {
    }

    private final String libelle;
    private final String aide;
    private final List<Case> cases;

    /**
     * @param libelle le nom de la sorte de bloc, affiche dans l'editeur
     * @param aide    une phrase qui dit a quoi sert le bloc
     * @param cases   les cases a remplir
     */
    TypeBloc(String libelle, String aide, Case... cases) {
        this.libelle = libelle;
        this.aide = aide;
        this.cases = List.of(cases);
    }

    /** @return le nom de la sorte de bloc (« Horaires ») */
    public String getLibelle() {
        return libelle;
    }

    /** @return une phrase qui dit a quoi sert le bloc */
    public String getAide() {
        return aide;
    }

    /** @return les cases a remplir, dans l'ordre de l'editeur */
    public List<Case> getCases() {
        return cases;
    }
}
