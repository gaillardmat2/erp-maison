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
            new Case("nombre", "Nombre de fiches affichées (1 à 50)", Sorte.NOMBRE, false)),

    // --- Etape 9b : des blocs pour un site moderne ---
    BANNIERE("Bannière", "Le haut de page : un grand titre, une phrase d'accroche, un bouton (et une image à côté)",
            new Case("titre", "Grand titre", Sorte.LIGNE, true),
            new Case("accroche", "Phrase d'accroche", Sorte.ZONE, false),
            new Case("bouton", "Texte du bouton", Sorte.LIGNE, false),
            new Case("lien", "Le bouton mène vers (une page du site, ou https://…)", Sorte.LIEN, false),
            new Case("image", "Image à côté du texte", Sorte.IMAGE, false)),
    GALERIE("Galerie", "Plusieurs photos : en grille, en mosaïque ou en carrousel qui défile",
            new Case("images", "Photos (touchez-les dans l'ordre voulu)", Sorte.IMAGES, true),
            new Case("affichage", "Affichage", Sorte.CHOIX, false, List.of("Grille", "Mosaïque", "Carrousel")),
            new Case("titre", "Titre", Sorte.LIGNE, false)),
    CARTES("Cartes", "Des cartes avec une icône : vos disciplines, vos tarifs, vos valeurs…",
            new Case("lignes", "Une ligne par carte : Icône | Titre | Texte (ex. 🥋 | Aiki-jutsu | Dès 6 ans)",
                    Sorte.ZONE, true),
            new Case("colonnes", "Cartes par ligne", Sorte.CHOIX, false, List.of("2", "3", "4"))),
    CHIFFRES("Chiffres clés", "Des nombres qui défilent quand on arrive dessus : 120 élèves, 15 ans…",
            new Case("lignes", "Une ligne par chiffre : Nombre | Libellé (ex. 120 | élèves)", Sorte.ZONE, true)),
    VIDEO("Vidéo", "Une vidéo YouTube (démonstration, compétition…)",
            new Case("adresse", "Adresse de la vidéo YouTube", Sorte.VIDEO, true),
            new Case("legende", "Légende", Sorte.LIGNE, false)),
    PLAN("Plan", "Un plan pour venir à la salle (il s'affiche quand le visiteur le demande)",
            new Case("adresse", "Adresse de la salle", Sorte.ZONE, true)),
    SEPARATEUR("Séparateur", "Une forme entre deux sections : vague, pointes, courbe (sa couleur : onglet Style)",
            new Case("forme", "Forme", Sorte.CHOIX, true, List.of("Vague", "Vagues douces", "Pointes", "Courbe", "Ligne")),
            new Case("retourne", "À l'envers (pointe vers le haut)", Sorte.CASE, false));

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
        NOMBRE,
        /** Plusieurs images du site, dans l'ordre (« 12,15,18 »). */
        IMAGES,
        /** Une valeur parmi une liste (les « choix » de la case). */
        CHOIX,
        /** L'adresse d'une video YouTube (on n'en garde que le numero). */
        VIDEO
    }

    /**
     * Une case a remplir dans l'editeur.
     *
     * @param nom         son nom dans le JSON du bloc (« texte »)
     * @param libelle     le texte affiche a cote de la case
     * @param sorte       sa sorte (champ de saisie et regle)
     * @param obligatoire true si le bloc ne s'affiche pas sans elle
     * @param choix       CHOIX : les valeurs permises ; vide pour les autres sortes
     */
    public record Case(String nom, String libelle, Sorte sorte, boolean obligatoire, List<String> choix) {

        /**
         * Une case sans liste de choix (toutes les sortes sauf CHOIX).
         *
         * @param nom         son nom dans le JSON du bloc
         * @param libelle     le texte affiche a cote de la case
         * @param sorte       sa sorte
         * @param obligatoire true si le bloc ne s'affiche pas sans elle
         */
        public Case(String nom, String libelle, Sorte sorte, boolean obligatoire) {
            this(nom, libelle, sorte, obligatoire, List.of());
        }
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
