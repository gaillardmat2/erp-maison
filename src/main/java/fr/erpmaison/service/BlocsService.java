package fr.erpmaison.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.domaine.TypeBloc;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Le contenu des pages d'un site : des sections, et dans chacune des blocs
 * (titre, texte, image...), construits avec l'editeur visuel.
 *
 * <p>La mise en page d'une page ({@link MiseEnPage}) est rangee en JSON dans
 * la colonne {@code blocs} de la page. Chaque bloc a une sorte
 * ({@link TypeBloc}), ses cases (« valeurs ») et ses reglages de style :</p>
 * <pre>{"sections":[{"id":"a1","mode":"COLONNES","style":{"fond":"degrade"},"colonnes":[{"taille":1,
 *   "elements":[{"id":"b2","type":"TITRE","valeurs":{"texte":"Bienvenue"},"style":{"animation":"fondu"}}]}]}]}</pre>
 *
 * <p>Les pages faites avant l'editeur visuel (une simple liste
 * {@code [{"type":"TITRE","texte":"Bienvenue"}]}) restent lisibles : elles sont
 * lues comme une section d'une colonne.</p>
 *
 * <p>Chaque case est verifiee selon sa sorte ({@link TypeBloc.Sorte}) avant
 * d'etre enregistree. Les droits (qui modifie le site) sont verifies par
 * {@link SiteService#page}.</p>
 */
@Service
public class BlocsService {

    /**
     * La page d'accueil d'un site tout neuf : une grande banniere en degrade,
     * avec le titre et le texte de presentation qui apparaissent en douceur.
     */
    static final String ACCUEIL_DE_DEPART = "{\"sections\":[{\"id\":\"accueil\",\"mode\":\"COLONNES\","
            + "\"hauteur\":0,\"style\":{\"fond\":\"degrade\",\"fondCouleur\":\"#6c47ff\","
            + "\"fondCouleur2\":\"#db2777\",\"angle\":\"135\",\"marge\":\"120\",\"hauteur\":\"grande\","
            + "\"alignVertical\":\"centre\",\"couleurTexte\":\"#ffffff\"},\"colonnes\":[{\"taille\":1,"
            + "\"elements\":[{\"id\":\"titre\",\"type\":\"TITRE\",\"valeurs\":{\"texte\":\"Bienvenue !\"},"
            + "\"style\":{\"align\":\"centre\",\"taille\":\"xxl\",\"animation\":\"monte\"},"
            + "\"x\":0,\"y\":0,\"l\":100},{\"id\":\"presentation\",\"type\":\"TEXTE\",\"valeurs\":"
            + "{\"texte\":\"Présentez ici votre club : ce que vous pratiquez, pour qui, et comment venir "
            + "essayer.\"},\"style\":{\"align\":\"centre\",\"taille\":\"l\",\"animation\":\"fondu\","
            + "\"delai\":\"300\"},\"x\":0,\"y\":0,\"l\":100}]}],\"elements\":[]}]}";

    /** Le nombre de photos permis dans une galerie. */
    static final int IMAGES_PAR_BLOC = 24;

    /**
     * Une adresse YouTube : le numero de la video (11 caracteres) est pris apres
     * « v= », « youtu.be/ », « /shorts/ » ou « /embed/ » ; un numero seul est aussi accepte.
     */
    private static final java.util.regex.Pattern VIDEO_YOUTUBE = java.util.regex.Pattern.compile(
            "(?:https?://)?(?:www\\.|m\\.)?(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/)|youtu\\.be/)"
                    + "([A-Za-z0-9_-]{11})(?:[?&#].*)?|([A-Za-z0-9_-]{11})");

    /** Le nombre de blocs permis sur une page. */
    static final int BLOCS_PAR_PAGE = 80;

    /** Le nombre de sections permis sur une page. */
    static final int SECTIONS_PAR_PAGE = 30;

    /** La taille maximale d'une page en JSON (la colonne en base en garde 200 000). */
    static final int TAILLE_MAXIMALE = 190_000;

    /** Le tirage au sort des identifiants de sections et de blocs. */
    private static final java.security.SecureRandom HASARD = new java.security.SecureRandom();

    private static final String EMAIL = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
    private static final String TELEPHONE = "^[+0-9 ./()-]{6,25}$";

    private final SiteService sites;
    private final AccesStudioService acces;
    private final ObjectMapper json;

    /**
     * Un bloc d'une page.
     *
     * @param type    sa sorte
     * @param valeurs ses cases remplies (nom de la case → valeur) ; une case
     *                vide n'y est pas
     */
    public record Bloc(TypeBloc type, Map<String, String> valeurs) {

        /**
         * La valeur d'une case.
         *
         * @param nom le nom de la case (« texte »)
         * @return sa valeur, ou une chaine vide si elle n'est pas remplie
         */
        public String valeur(String nom) {
            return valeurs.getOrDefault(nom, "");
        }

        /** @return true si toutes les cases obligatoires sont remplies */
        public boolean complet() {
            return type.getCases().stream().noneMatch(c -> c.obligatoire() && valeur(c.nom()).isEmpty());
        }
    }

    /**
     * Ce qu'un bloc peut designer dans le site : sert a verifier les cases
     * « image », « lien » et « app ».
     *
     * @param images       les numeros des images du site
     * @param chemins      les fins d'adresse des pages du site
     * @param apps         les numeros des apps du Studio que la personne peut voir
     *                     (bloc « liste »)
     * @param appsModifiables celles ou elle peut ajouter des fiches (bloc
     *                     « formulaire » : elle ne peut pas ouvrir au public plus
     *                     qu'elle ne peut faire elle-meme)
     */
    public record Contexte(Set<Long> images, Set<String> chemins, Set<Long> apps, Set<Long> appsModifiables) {
    }

    /**
     * Refus d'enregistrer un bloc : l'editeur reaffiche ce bloc avec ce qui a
     * ete tape et un message sous chaque case fautive.
     */
    public static class BlocInvalide extends ErreurMetier {

        private final int index;
        private final transient Map<String, String> saisie;
        private final transient Map<String, String> erreurs;

        /**
         * Cree le refus.
         *
         * @param index   la place du bloc dans la page
         * @param saisie  ce qui a ete tape (nom de la case → valeur)
         * @param erreurs nom de la case → message d'erreur
         */
        public BlocInvalide(int index, Map<String, String> saisie, Map<String, String> erreurs) {
            super("Le bloc n'est pas enregistré : corrigez les cases signalées.");
            this.index = index;
            this.saisie = saisie;
            this.erreurs = erreurs;
        }

        /** @return la place du bloc dans la page */
        public int getIndex() {
            return index;
        }

        /** @return ce qui a ete tape */
        public Map<String, String> getSaisie() {
            return saisie;
        }

        /** @return nom de la case → message d'erreur */
        public Map<String, String> getErreurs() {
            return erreurs;
        }
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param sites les regles du site (droits, pages, images)
     * @param acces pour savoir quelles apps du Studio la personne peut choisir
     * @param json  pour lire et ecrire les blocs
     */
    public BlocsService(SiteService sites, AccesStudioService acces, ObjectMapper json) {
        this.sites = sites;
        this.acces = acces;
        this.json = json;
    }

    // ============================================================ lecture

    /**
     * Un bloc de la page avec sa place dans la mise en page.
     *
     * @param element le bloc tel que range (style, position)
     * @param bloc    son contenu (sorte et cases)
     */
    public record Place(MiseEnPage.Element element, Bloc bloc) {
    }

    /**
     * La mise en page d'une page. Les pages faites avant l'editeur visuel
     * (une simple liste de blocs) sont lues comme une seule section d'une
     * colonne : rien n'est perdu.
     *
     * @param page la page
     * @return sa mise en page
     */
    public MiseEnPage miseEnPage(SitePage page) {
        try {
            JsonNode lu = json.readTree(page.getBlocs());
            if (lu.isArray()) {
                return ancienFormat(lu);
            }
            MiseEnPage miseEnPage = json.treeToValue(lu, MiseEnPage.class);
            return miseEnPage.sections() == null ? new MiseEnPage(new ArrayList<>()) : miseEnPage;
        } catch (JsonProcessingException illisible) {
            throw new IllegalStateException("Blocs illisibles pour la page " + page.getId(), illisible);
        }
    }

    /**
     * Lit l'ancien format (une liste de blocs) comme une section d'une colonne.
     *
     * @param liste la liste JSON des blocs
     * @return la mise en page equivalente
     */
    private MiseEnPage ancienFormat(JsonNode liste) {
        List<MiseEnPage.Element> elements = new ArrayList<>();
        for (JsonNode objet : liste) {
            Map<String, String> valeurs = new LinkedHashMap<>();
            objet.fields().forEachRemaining(paire -> valeurs.put(paire.getKey(), paire.getValue().asText()));
            String type = valeurs.remove("type");
            elements.add(new MiseEnPage.Element(nouvelId(), type, valeurs, new LinkedHashMap<>(), 0, 0, 100));
        }
        List<MiseEnPage.Section> sections = new ArrayList<>();
        sections.add(new MiseEnPage.Section(nouvelId(), MiseEnPage.COLONNES, 0, new LinkedHashMap<>(),
                new ArrayList<>(List.of(new MiseEnPage.Colonne(1, elements))), new ArrayList<>()));
        return new MiseEnPage(sections);
    }

    /**
     * Les blocs d'une page, dans l'ordre de lecture, avec leur place.
     * Un bloc d'une sorte inconnue (retiree du code) est ignore. La place
     * dans cette liste est le « numero » du bloc (formulaires du site public).
     *
     * @param miseEnPage la mise en page
     * @return les blocs connus, dans l'ordre
     */
    public List<Place> places(MiseEnPage miseEnPage) {
        List<Place> places = new ArrayList<>();
        for (MiseEnPage.Element element : miseEnPage.elementsDansLOrdre()) {
            Bloc bloc = bloc(element);
            if (bloc != null) {
                places.add(new Place(element, bloc));
            }
        }
        return places;
    }

    /**
     * Le contenu d'un element range.
     *
     * @param element l'element
     * @return son bloc, ou null si sa sorte est inconnue
     */
    static Bloc bloc(MiseEnPage.Element element) {
        try {
            return new Bloc(TypeBloc.valueOf(element.type()),
                    element.valeurs() == null ? Map.of() : element.valeurs());
        } catch (IllegalArgumentException | NullPointerException sorteInconnue) {
            return null;
        }
    }

    /**
     * Les blocs d'une page, dans l'ordre de lecture.
     *
     * @param page la page
     * @return ses blocs ; un bloc d'une sorte inconnue est ignore
     */
    public List<Bloc> blocs(SitePage page) {
        return places(miseEnPage(page)).stream().map(Place::bloc).toList();
    }

    /**
     * Ce que les blocs d'une page peuvent designer, pour une personne donnee.
     *
     * @param moi  la personne qui modifie
     * @param page la page
     * @return les images, pages et apps du Studio permises
     */
    @Transactional(readOnly = true)
    public Contexte contexte(Membre moi, SitePage page) {
        Set<String> chemins = sites.pagesDe(page.getSite()).stream().map(SitePage::getChemin)
                .collect(Collectors.toSet());
        Set<Long> visibles = new HashSet<>();
        Set<Long> modifiables = new HashSet<>();
        for (AccesStudioService.AppVisible visible : acces.visibles(moi)) {
            visibles.add(visible.app().getId());
            if (visible.niveau().peutModifier()) {
                modifiables.add(visible.app().getId());
            }
        }
        return new Contexte(sites.numerosImages(page.getSite()), chemins, visibles, modifiables);
    }

    // ========================================== enregistrement (editeur visuel)

    /**
     * Ce que l'editeur visuel recoit apres un enregistrement.
     *
     * @param erreurs pour chaque bloc (par son identifiant) qui a une case
     *                fautive : nom de la case → message. Ces cases n'ont pas
     *                ete gardees ; tout le reste est enregistre.
     */
    public record Enregistrement(Map<String, Map<String, String>> erreurs) {
    }

    /**
     * Enregistre toute la mise en page construite dans l'editeur visuel.
     *
     * <p>Tout est verifie et nettoye : nombre de sections et de blocs, formes,
     * positions, styles (seules les valeurs connues sont gardees, voir
     * {@link StylesSite}), cases des blocs. L'editeur enregistre tout seul,
     * pendant qu'on tape : une case obligatoire encore vide est donc acceptee
     * (le bloc n'apparait simplement pas sur le site tant qu'il est incomplet),
     * et une case fautive est laissee de cote, avec son message.</p>
     *
     * @param moi        la personne qui modifie (administrateur ou editeur choisi)
     * @param pageId     le numero de la page
     * @param proposee   la mise en page envoyee par l'editeur
     * @return les cases refusees, par bloc
     * @throws ErreurMetier si la page a trop de sections ou de blocs, ou devient trop longue
     */
    @Transactional
    public Enregistrement enregistrer(Membre moi, Long pageId, MiseEnPage proposee) {
        SitePage page = sites.page(moi, pageId);
        Contexte contexte = contexte(moi, page);
        List<MiseEnPage.Section> donnees = proposee == null || proposee.sections() == null ? List.of()
                : proposee.sections();
        if (donnees.size() > SECTIONS_PAR_PAGE) {
            throw new ErreurMetier("Une page a " + SECTIONS_PAR_PAGE + " sections au plus.");
        }
        Map<String, Map<String, String>> erreurs = new LinkedHashMap<>();
        Set<String> idsVus = new HashSet<>();
        int nombreDeBlocs = 0;
        List<MiseEnPage.Section> sections = new ArrayList<>();
        for (MiseEnPage.Section section : donnees) {
            if (section == null) {
                continue;
            }
            boolean libre = MiseEnPage.LIBRE.equals(section.mode());
            List<MiseEnPage.Colonne> colonnes = new ArrayList<>();
            List<MiseEnPage.Element> libres = new ArrayList<>();
            if (libre) {
                for (MiseEnPage.Element element : liste(section.elements())) {
                    MiseEnPage.Element propre = nettoyer(element, true, contexte, erreurs, idsVus);
                    if (propre != null) {
                        libres.add(propre);
                    }
                }
                // Ranges du haut vers le bas : c'est l'ordre de lecture (et sur telephone).
                libres.sort(java.util.Comparator.comparingDouble(MiseEnPage.Element::y)
                        .thenComparingDouble(MiseEnPage.Element::x));
                nombreDeBlocs += libres.size();
            } else {
                List<MiseEnPage.Colonne> donneesColonnes = liste(section.colonnes());
                for (MiseEnPage.Colonne colonne : donneesColonnes.subList(0, Math.min(4, donneesColonnes.size()))) {
                    if (colonne == null) {
                        continue;
                    }
                    List<MiseEnPage.Element> elements = new ArrayList<>();
                    for (MiseEnPage.Element element : liste(colonne.elements())) {
                        MiseEnPage.Element propre = nettoyer(element, false, contexte, erreurs, idsVus);
                        if (propre != null) {
                            elements.add(propre);
                        }
                    }
                    nombreDeBlocs += elements.size();
                    colonnes.add(new MiseEnPage.Colonne(borne(colonne.taille(), 1, 3), elements));
                }
                if (colonnes.isEmpty()) {
                    colonnes.add(new MiseEnPage.Colonne(1, new ArrayList<>()));
                }
            }
            sections.add(new MiseEnPage.Section(idValide(section.id(), idsVus),
                    libre ? MiseEnPage.LIBRE : MiseEnPage.COLONNES,
                    libre ? borne(section.hauteur(), 120, 2000) : 0,
                    StylesSite.verifierSection(section.style(), contexte.images()), colonnes, libres));
        }
        if (nombreDeBlocs > BLOCS_PAR_PAGE) {
            throw new ErreurMetier("Une page a " + BLOCS_PAR_PAGE + " blocs au plus : partagez-la en deux pages.");
        }
        ecrire(page, new MiseEnPage(sections));
        return new Enregistrement(erreurs);
    }

    /**
     * Verifie et nettoie un bloc envoye par l'editeur.
     *
     * @param element  le bloc envoye
     * @param libre    true s'il est dans une section en placement libre (sa position compte)
     * @param contexte ce que ses cases peuvent designer
     * @param erreurs  les cases refusees (on y ajoute celles de ce bloc)
     * @param idsVus   les identifiants deja pris dans la page (pour eviter les doublons)
     * @return le bloc propre, ou null s'il est d'une sorte inconnue
     */
    private MiseEnPage.Element nettoyer(MiseEnPage.Element element, boolean libre, Contexte contexte,
                                        Map<String, Map<String, String>> erreurs, Set<String> idsVus) {
        if (element == null) {
            return null;
        }
        TypeBloc type;
        try {
            type = TypeBloc.valueOf(element.type());
        } catch (IllegalArgumentException | NullPointerException inconnue) {
            return null;
        }
        String id = idValide(element.id(), idsVus);
        Map<String, String> saisie = element.valeurs() == null ? Map.of() : element.valeurs();
        Map<String, String> valeurs = new LinkedHashMap<>();
        Map<String, String> fautes = new LinkedHashMap<>();
        for (TypeBloc.Case c : type.getCases()) {
            String brut = saisie.get(c.nom());
            if (brut == null || brut.isBlank()) {
                continue; // une case vide est permise pendant la construction
            }
            try {
                String propre = verifier(type, c, brut, contexte);
                if (!propre.isEmpty()) {
                    valeurs.put(c.nom(), propre);
                }
            } catch (ErreurMetier refus) {
                fautes.put(c.nom(), refus.getMessage());
            }
        }
        if (!fautes.isEmpty()) {
            erreurs.put(id, fautes);
        }
        return new MiseEnPage.Element(id, type.name(), valeurs,
                StylesSite.verifierBloc(element.style(), contexte.images()),
                libre ? borne(element.x(), 0, 95) : 0, libre ? borne(element.y(), 0, 2000) : 0,
                libre ? borne(element.l(), 5, 100) : 100);
    }

    // ======================================================= modification

    /**
     * Ajoute un bloc vide a la fin de la page (dans la derniere section).
     *
     * @param moi    la personne qui modifie (administrateur ou editeur choisi)
     * @param pageId le numero de la page
     * @param type   la sorte de bloc
     * @return la place du nouveau bloc dans la page
     * @throws ErreurMetier si la page a deja trop de blocs
     */
    @Transactional
    public int ajouter(Membre moi, Long pageId, TypeBloc type) {
        SitePage page = sites.page(moi, pageId);
        MiseEnPage miseEnPage = modifiable(miseEnPage(page));
        if (places(miseEnPage).size() >= BLOCS_PAR_PAGE) {
            throw new ErreurMetier("Une page a " + BLOCS_PAR_PAGE + " blocs au plus.");
        }
        if (miseEnPage.sections().isEmpty()) {
            miseEnPage.sections().add(new MiseEnPage.Section(nouvelId(), MiseEnPage.COLONNES, 0,
                    new LinkedHashMap<>(), new ArrayList<>(List.of(new MiseEnPage.Colonne(1, new ArrayList<>()))),
                    new ArrayList<>()));
        }
        MiseEnPage.Section derniere = miseEnPage.sections().get(miseEnPage.sections().size() - 1);
        MiseEnPage.Element nouveau = new MiseEnPage.Element(nouvelId(), type.name(), new LinkedHashMap<>(),
                new LinkedHashMap<>(), 5, derniere.hauteur() > 80 ? derniere.hauteur() - 80 : 0, 40);
        if (MiseEnPage.LIBRE.equals(derniere.mode())) {
            derniere.elements().add(nouveau);
        } else {
            derniere.colonnes().get(derniere.colonnes().size() - 1).elements().add(nouveau);
        }
        ecrire(page, miseEnPage);
        // Sa place : on la cherche par son identifiant (en placement libre, les blocs sont
        // ranges du haut vers le bas, le nouveau n'est donc pas forcement le dernier).
        List<Place> places = places(miseEnPage(page));
        for (int i = 0; i < places.size(); i++) {
            if (places.get(i).element().id().equals(nouveau.id())) {
                return i;
            }
        }
        return places.size() - 1;
    }

    /**
     * Remplace les cases d'un bloc (verification stricte : une case
     * obligatoire vide ou une valeur fautive refuse tout le bloc).
     *
     * @param moi    la personne qui modifie
     * @param pageId le numero de la page
     * @param index  la place du bloc dans la page
     * @param saisie ce qui a ete tape (nom de la case → valeur)
     * @throws BlocInvalide si une case est refusee (avec le message de chacune)
     * @throws Introuvable  si le bloc n'existe plus
     */
    @Transactional
    public void modifier(Membre moi, Long pageId, int index, Map<String, String> saisie) {
        SitePage page = sites.page(moi, pageId);
        MiseEnPage miseEnPage = modifiable(miseEnPage(page));
        Place place = place(places(miseEnPage), index);
        Contexte contexte = contexte(moi, page);
        Map<String, String> valeurs = new LinkedHashMap<>();
        Map<String, String> erreurs = new HashMap<>();
        Map<String, String> tape = new HashMap<>();
        for (TypeBloc.Case c : place.bloc().type().getCases()) {
            String brut = saisie.get(c.nom());
            tape.put(c.nom(), brut == null ? "" : brut);
            try {
                String propre = verifier(place.bloc().type(), c, brut, contexte);
                if (!propre.isEmpty()) {
                    valeurs.put(c.nom(), propre);
                }
            } catch (ErreurMetier refus) {
                erreurs.put(c.nom(), refus.getMessage());
            }
        }
        if (!erreurs.isEmpty()) {
            throw new BlocInvalide(index, tape, erreurs);
        }
        place.element().valeurs().clear();
        place.element().valeurs().putAll(valeurs);
        ecrire(page, miseEnPage);
    }

    /**
     * Retire un bloc de la page.
     *
     * @param moi    la personne qui modifie
     * @param pageId le numero de la page
     * @param index  la place du bloc dans la page
     * @throws Introuvable si le bloc n'existe plus
     */
    @Transactional
    public void supprimer(Membre moi, Long pageId, int index) {
        SitePage page = sites.page(moi, pageId);
        MiseEnPage miseEnPage = modifiable(miseEnPage(page));
        MiseEnPage.Element cible = place(places(miseEnPage), index).element();
        for (MiseEnPage.Section section : miseEnPage.sections()) {
            section.elements().remove(cible);
            section.colonnes().forEach(colonne -> colonne.elements().remove(cible));
        }
        ecrire(page, miseEnPage);
    }

    /**
     * Une copie de la mise en page dont toutes les listes et cases peuvent
     * etre modifiees (celles lues du JSON ne le sont pas toujours).
     *
     * @param lue la mise en page lue
     * @return la copie modifiable
     */
    private static MiseEnPage modifiable(MiseEnPage lue) {
        List<MiseEnPage.Section> sections = new ArrayList<>();
        for (MiseEnPage.Section s : liste(lue.sections())) {
            List<MiseEnPage.Colonne> colonnes = new ArrayList<>();
            for (MiseEnPage.Colonne c : liste(s.colonnes())) {
                colonnes.add(new MiseEnPage.Colonne(c.taille(), copie(c.elements())));
            }
            sections.add(new MiseEnPage.Section(s.id(), s.mode(), s.hauteur(),
                    new LinkedHashMap<>(s.style() == null ? Map.of() : s.style()), colonnes, copie(s.elements())));
        }
        return new MiseEnPage(sections);
    }

    /**
     * Copie modifiable d'une liste de blocs.
     *
     * @param elements les blocs (peut etre null)
     * @return la copie
     */
    private static List<MiseEnPage.Element> copie(List<MiseEnPage.Element> elements) {
        List<MiseEnPage.Element> copie = new ArrayList<>();
        for (MiseEnPage.Element e : liste(elements)) {
            copie.add(new MiseEnPage.Element(e.id(), e.type(),
                    new LinkedHashMap<>(e.valeurs() == null ? Map.of() : e.valeurs()),
                    new LinkedHashMap<>(e.style() == null ? Map.of() : e.style()), e.x(), e.y(), e.l()));
        }
        return copie;
    }

    // ======================================================== verification

    /**
     * Verifie une case selon sa sorte.
     *
     * @param type     la sorte du bloc (pour une case « app » : liste ou formulaire)
     * @param c        la case
     * @param brut     ce qui a ete tape (peut etre null)
     * @param contexte ce que le bloc peut designer dans le site
     * @return la valeur a enregistrer ; vide si la case est vide (et facultative)
     * @throws ErreurMetier si la valeur ne convient pas, ou si la case est
     *                      obligatoire et vide
     */
    String verifier(TypeBloc type, TypeBloc.Case c, String brut, Contexte contexte) {
        String valeur = brut == null ? "" : brut.trim();
        if (c.sorte() == TypeBloc.Sorte.CASE) {
            return "true".equals(valeur) ? "true" : "";
        }
        if (valeur.isEmpty()) {
            if (c.obligatoire()) {
                throw new ErreurMetier("Cette case est obligatoire.");
            }
            return "";
        }
        return switch (c.sorte()) {
            case LIGNE -> limite(valeur, 200);
            case ZONE -> limite(valeur, 4000);
            case TELEPHONE -> {
                if (!valeur.matches(TELEPHONE)) {
                    throw new ErreurMetier("Numéro de téléphone invalide.");
                }
                yield valeur;
            }
            case EMAIL -> {
                if (valeur.length() > 160 || !valeur.matches(EMAIL)) {
                    throw new ErreurMetier("Adresse e-mail invalide.");
                }
                yield valeur;
            }
            case IMAGE -> numeroParmi(valeur, contexte.images(), "Choisissez une image de la galerie.");
            case APP -> type == TypeBloc.FORMULAIRE
                    ? numeroParmi(valeur, contexte.appsModifiables(),
                            "Choisissez une app du Studio dont vous pouvez ajouter les fiches.")
                    : numeroParmi(valeur, contexte.apps(), "Choisissez une app du Studio de la liste.");
            case NOMBRE -> {
                try {
                    int nombre = Integer.parseInt(valeur);
                    if (nombre < 1 || nombre > 50) {
                        throw new ErreurMetier("Un nombre de 1 à 50.");
                    }
                    yield Integer.toString(nombre);
                } catch (NumberFormatException pasUnNombre) {
                    throw new ErreurMetier("Un nombre de 1 à 50.");
                }
            }
            case LIEN -> lien(valeur, contexte.chemins());
            case CASE -> valeur; // deja traite plus haut ; present pour que le compilateur voie tous les cas
            case IMAGES -> images(valeur, contexte.images());
            case CHOIX -> {
                if (!c.choix().contains(valeur)) {
                    throw new ErreurMetier("Choisissez parmi : " + String.join(", ", c.choix()) + ".");
                }
                yield valeur;
            }
            case VIDEO -> video(valeur);
        };
    }

    /**
     * Verifie la destination d'un bouton : une page du site (« contact »,
     * « /contact ») ou une adresse qui commence par https://, http://, mailto:
     * ou tel:. Tout le reste est refuse, notamment « javascript: », qui
     * executerait du code chez le visiteur.
     *
     * @param valeur  ce qui a ete tape
     * @param chemins les fins d'adresse des pages du site
     * @return la fin d'adresse de la page, ou l'adresse complete
     * @throws ErreurMetier si ce n'est ni une page du site ni une adresse permise
     */
    private static String lien(String valeur, Set<String> chemins) {
        String page = valeur.startsWith("/") ? valeur.substring(1) : valeur;
        if (chemins.contains(page)) {
            return page;
        }
        String minuscules = valeur.toLowerCase(java.util.Locale.ROOT);
        boolean permise = minuscules.startsWith("https://") || minuscules.startsWith("http://")
                || minuscules.startsWith("mailto:") || minuscules.startsWith("tel:");
        if (!permise || valeur.length() > 300 || valeur.contains(" ")) {
            throw new ErreurMetier("Indiquez une page du site (" + String.join(", ", chemins)
                    + ") ou une adresse qui commence par https://");
        }
        return valeur;
    }

    /**
     * Verifie une liste d'images (« 12,15,18 ») : chacune doit etre une image du site.
     *
     * @param valeur les numeros, separes par des virgules
     * @param permis les numeros des images du site
     * @return les numeros propres, dans l'ordre, sans doublon (24 au plus)
     * @throws ErreurMetier si une image n'est pas du site, ou s'il y en a trop
     */
    private static String images(String valeur, Set<Long> permis) {
        java.util.LinkedHashSet<String> numeros = new java.util.LinkedHashSet<>();
        for (String morceau : valeur.split(",")) {
            if (!morceau.isBlank()) {
                numeros.add(numeroParmi(morceau.trim(), permis, "Choisissez des images de la galerie."));
            }
        }
        if (numeros.size() > IMAGES_PAR_BLOC) {
            throw new ErreurMetier(IMAGES_PAR_BLOC + " photos au plus dans une galerie.");
        }
        return String.join(",", numeros);
    }

    /**
     * Garde le numero d'une video YouTube, a partir de son adresse (ou du numero lui-meme).
     * Ainsi, le site n'affiche jamais qu'une video YouTube, jamais une autre page.
     *
     * @param valeur l'adresse collee (youtube.com/watch?v=…, youtu.be/…, /shorts/…) ou le numero
     * @return le numero de la video (11 caracteres)
     * @throws ErreurMetier si ce n'est pas une adresse YouTube reconnue
     */
    static String video(String valeur) {
        java.util.regex.Matcher m = VIDEO_YOUTUBE.matcher(valeur.trim());
        if (m.matches()) {
            return m.group(1) != null ? m.group(1) : m.group(2);
        }
        throw new ErreurMetier("Collez l'adresse d'une vidéo YouTube (https://www.youtube.com/watch?v=… ou https://youtu.be/…).");
    }

    /**
     * Verifie qu'une valeur est un numero qui fait partie d'une liste permise.
     *
     * @param valeur  ce qui a ete choisi
     * @param permis  les numeros permis
     * @param message le message si ce n'est pas le cas
     * @return le numero, en texte
     * @throws ErreurMetier si ce n'est pas un numero permis
     */
    private static String numeroParmi(String valeur, Set<Long> permis, String message) {
        try {
            Long numero = Long.valueOf(valeur);
            if (permis.contains(numero)) {
                return numero.toString();
            }
        } catch (NumberFormatException pasUnNumero) {
            // meme message ci-dessous
        }
        throw new ErreurMetier(message);
    }

    /**
     * Verifie la longueur d'un texte.
     *
     * @param valeur le texte
     * @param max    le nombre de caracteres permis
     * @return le texte, s'il n'est pas trop long
     * @throws ErreurMetier s'il l'est
     */
    private static String limite(String valeur, int max) {
        if (valeur.length() > max) {
            throw new ErreurMetier(max + " caractères au plus (" + valeur.length() + " tapés).");
        }
        return valeur;
    }

    // ============================================================== theme

    /**
     * Le theme d'un site (couleurs, polices, coins, boutons), complet et verifie.
     *
     * @param site le site
     * @return le theme : nom du reglage → valeur
     */
    public Map<String, String> theme(Site site) {
        Map<String, String> lu = null;
        if (site.getTheme() != null) {
            try {
                lu = json.readValue(site.getTheme(), new TypeReference<Map<String, String>>() { });
            } catch (JsonProcessingException illisible) {
                lu = null; // theme abime : on repart du theme de depart
            }
        }
        return StylesSite.verifierTheme(lu, site.getCouleur());
    }

    /**
     * Change le theme du site (editeurs choisis compris : c'est de la mise en forme).
     *
     * @param moi   la personne qui modifie
     * @param theme les reglages envoyes ; un « modele » (« ocean ») remplit tout,
     *              les autres reglages le personnalisent
     * @return le theme enregistre, complet
     */
    @Transactional
    public Map<String, String> changerTheme(Membre moi, Map<String, String> theme) {
        Site site = sites.ouvrir(moi);
        Map<String, String> propre = StylesSite.verifierTheme(theme, site.getCouleur());
        try {
            site.setTheme(json.writeValueAsString(propre));
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException("Theme impossible a ecrire", impossible);
        }
        return propre;
    }

    // ============================================================= outils

    /**
     * Le bloc a une place donnee.
     *
     * @param places les blocs de la page
     * @param index  la place demandee
     * @return le bloc
     * @throws Introuvable si cette place n'existe pas (page modifiee entre-temps)
     */
    private static Place place(List<Place> places, int index) {
        if (index < 0 || index >= places.size()) {
            throw new Introuvable("Ce bloc n'existe plus : la page a peut-être été modifiée entre-temps.");
        }
        return places.get(index);
    }

    /**
     * Une liste, ou une liste vide si elle manque (JSON incomplet).
     *
     * @param liste la liste (peut etre null)
     * @param <T>   le type des elements
     * @return la liste, jamais null
     */
    private static <T> List<T> liste(List<T> liste) {
        return liste == null ? List.of() : liste;
    }

    /**
     * Ramene un nombre entre deux bornes.
     *
     * @param valeur le nombre
     * @param min    la plus petite valeur permise
     * @param max    la plus grande valeur permise
     * @return le nombre borne (arrondi a l'entier pour les nombres a virgule)
     */
    private static int borne(double valeur, int min, int max) {
        if (Double.isNaN(valeur)) {
            return min;
        }
        return (int) Math.max(min, Math.min(max, Math.round(valeur)));
    }

    /**
     * Un identifiant de section ou de bloc : celui donne s'il est correct et
     * pas deja pris, sinon un nouveau.
     *
     * @param id     l'identifiant envoye (peut etre null)
     * @param idsVus les identifiants deja pris dans la page (on y ajoute celui-ci)
     * @return l'identifiant retenu
     */
    private static String idValide(String id, Set<String> idsVus) {
        String retenu = id != null && id.matches("[a-z0-9]{1,20}") && !idsVus.contains(id) ? id : nouvelId();
        idsVus.add(retenu);
        return retenu;
    }

    /**
     * Un nouvel identifiant court et aleatoire (« k3f9a2 »).
     *
     * @return l'identifiant
     */
    static String nouvelId() {
        String caracteres = "abcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder id = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            id.append(caracteres.charAt(HASARD.nextInt(caracteres.length())));
        }
        return id.toString();
    }

    /**
     * Range la mise en page dans la page, en JSON.
     *
     * @param page       la page
     * @param miseEnPage sa nouvelle mise en page
     * @throws ErreurMetier si la page devient trop longue
     */
    private void ecrire(SitePage page, MiseEnPage miseEnPage) {
        String enJson;
        try {
            enJson = json.writeValueAsString(miseEnPage);
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException("Mise en page impossible a ecrire", impossible);
        }
        if (enJson.length() > TAILLE_MAXIMALE) {
            throw new ErreurMetier("Cette page est trop longue : partagez son contenu en deux pages.");
        }
        page.setBlocs(enJson);
    }
}
