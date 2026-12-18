package fr.erpmaison.service;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.OrganisationDepot;
import fr.erpmaison.depot.SiteDepot;
import fr.erpmaison.depot.SiteImageDepot;
import fr.erpmaison.depot.SitePageDepot;
import fr.erpmaison.depot.StudioAppDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SiteImage;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.TypeBloc;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Le site public : ce que voit un visiteur a l'adresse /s/&lt;slug&gt;, sans
 * etre connecte. Ce service prepare chaque page a afficher (menu, blocs prets
 * pour le gabarit) et recoit les envois des formulaires.
 *
 * <p>Un site non publie n'existe que pour ses editeurs (apercu) : pour tous
 * les autres, son adresse repond « introuvable ».</p>
 */
@Service
public class SitePublicService {

    private static final String INTROUVABLE = "Ce site n'existe pas, ou n'est pas encore publié.";

    private final OrganisationDepot organisations;
    private final SiteDepot sites;
    private final SitePageDepot pages;
    private final SiteImageDepot images;
    private final StudioAppDepot apps;
    private final UtilisateurDepot utilisateurs;
    private final MembreDepot membres;
    private final SiteService siteService;
    private final BlocsService blocsService;
    private final StudioService studio;

    /**
     * Un bloc pret a afficher. Selon sa sorte, seules certaines parties sont remplies.
     *
     * @param index       sa place dans la page (pour les formulaires)
     * @param bloc        le bloc tel qu'enregistre (ses cases)
     * @param paragraphes TEXTE : les paragraphes, chacun en lignes
     * @param lignes      HORAIRES : les lignes, chacune en colonnes (« Lundi | 18h | Enfants »)
     * @param lien        BOUTON : l'adresse du bouton ; CONTACT : le lien « carte »
     * @param image       IMAGE : l'adresse de l'image
     * @param formulaire  FORMULAIRE : les champs a remplir (avec les erreurs apres un refus)
     * @param liste       LISTE : les fiches a afficher
     * @param erreur      FORMULAIRE : le message general apres un refus, sinon null
     * @param images      GALERIE : les adresses des photos, dans l'ordre
     */
    public record BlocAffiche(int index, BlocsService.Bloc bloc, List<List<String>> paragraphes,
                              List<List<String>> lignes, String lien, String image,
                              List<StudioService.ChampSaisi> formulaire, StudioService.Liste liste, String erreur,
                              List<String> images) {

        /**
         * Un bloc sans liste d'images (toutes les sortes sauf la galerie).
         *
         * @param index       sa place dans la page
         * @param bloc        le bloc tel qu'enregistre
         * @param paragraphes TEXTE, CONTACT, BANNIERE : les paragraphes
         * @param lignes      HORAIRES, CARTES, CHIFFRES : les lignes, en colonnes
         * @param lien        BOUTON, BANNIERE : le bouton ; CONTACT : la carte ; VIDEO, PLAN : l'adresse a integrer
         * @param image       IMAGE, BANNIERE : l'adresse de l'image
         * @param formulaire  FORMULAIRE : les champs
         * @param liste       LISTE : les fiches
         * @param erreur      FORMULAIRE : le message apres un refus
         */
        public BlocAffiche(int index, BlocsService.Bloc bloc, List<List<String>> paragraphes,
                           List<List<String>> lignes, String lien, String image,
                           List<StudioService.ChampSaisi> formulaire, StudioService.Liste liste, String erreur) {
            this(index, bloc, paragraphes, lignes, lien, image, formulaire, liste, erreur, null);
        }

        /** @return la sorte du bloc */
        public TypeBloc type() {
            return bloc.type();
        }
    }

    /**
     * Une page du site prete a afficher.
     *
     * @param site    le site
     * @param page    la page affichee
     * @param menu    les pages du menu, dans l'ordre
     * @param blocs   ses blocs prets a afficher (les blocs incomplets n'y sont pas)
     * @param adresse le debut des adresses du site (« /s/aiki-jutsu-ciney »)
     * @param apercu  true si le site n'est pas publie (seul un editeur le voit)
     * @param sections    les sections de la page, avec leurs blocs et leurs styles
     * @param theme       les variables CSS du theme (couleurs, polices...)
     * @param classeTheme la classe du style des boutons du theme
     * @param polices     l'adresse de la feuille des polices du theme
     */
    public record PagePublique(Site site, SitePage page, List<SitePage> menu, List<BlocAffiche> blocs,
                               String adresse, boolean apercu, List<SectionAffichee> sections, String theme,
                               String classeTheme, String polices) {
    }

    /**
     * Une section de la page, prete a afficher.
     *
     * @param id       son identifiant (ancre « #s-... »)
     * @param libre    true en placement libre, false en colonnes
     * @param css      ses classes et ses variables CSS (fond, marges...), plus la
     *                 grille des colonnes (--colonnes) ou la hauteur de la zone libre
     * @param colonnes COLONNES : les colonnes et leurs blocs
     * @param elements LIBRE : les blocs, du haut vers le bas
     */
    public record SectionAffichee(String id, boolean libre, StylesSite.Css css, List<List<ElementAffiche>> colonnes,
                                  List<ElementAffiche> elements) {
    }

    /**
     * Un bloc pret a afficher, avec son style.
     *
     * @param bloc le bloc et ce qu'il faut pour l'afficher
     * @param css  ses classes et ses variables CSS (plus sa position en placement libre)
     */
    public record ElementAffiche(BlocAffiche bloc, StylesSite.Css css) {
    }

    /**
     * Les champs d'un formulaire a reafficher apres un refus.
     *
     * @param index   la place du bloc formulaire dans la page
     * @param champs  les champs, avec ce qui a ete tape et les messages
     * @param message le message general
     */
    public record Refus(int index, List<StudioService.ChampSaisi> champs, String message) {
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param organisations les organisations (on les cherche par leur slug)
     * @param sites         les sites
     * @param pages         leurs pages
     * @param images        leurs images
     * @param apps          les apps du Studio (blocs formulaire et liste)
     * @param utilisateurs  les comptes (pour reconnaitre un editeur connecte)
     * @param membres       les membres (idem)
     * @param siteService   les droits sur le site
     * @param blocsService  la lecture des blocs
     * @param studio        les formulaires et listes du Studio
     */
    public SitePublicService(OrganisationDepot organisations, SiteDepot sites, SitePageDepot pages,
                             SiteImageDepot images, StudioAppDepot apps, UtilisateurDepot utilisateurs,
                             MembreDepot membres, SiteService siteService, BlocsService blocsService,
                             StudioService studio) {
        this.organisations = organisations;
        this.sites = sites;
        this.pages = pages;
        this.images = images;
        this.apps = apps;
        this.utilisateurs = utilisateurs;
        this.membres = membres;
        this.siteService = siteService;
        this.blocsService = blocsService;
        this.studio = studio;
    }

    // ============================================================ lecture

    /**
     * Prepare une page du site pour l'affichage.
     *
     * @param slug          le slug de l'organisation (debut de l'adresse)
     * @param chemin        la fin de l'adresse de la page, ou null pour l'accueil
     * @param utilisateurId la personne connectee, ou null pour un visiteur
     * @param refus         un formulaire a reafficher avec ses erreurs, ou null
     * @return la page prete a afficher
     * @throws Introuvable si le site n'existe pas, n'est pas publie (et la
     *                     personne n'en est pas editrice), ou si la page n'existe pas
     */
    @Transactional(readOnly = true)
    public PagePublique page(String slug, String chemin, Long utilisateurId, Refus refus) {
        Site site = siteVisible(slug, utilisateurId);
        List<SitePage> toutes = pages.findBySiteOrderByOrdreAscIdAsc(site);
        SitePage page = chemin == null ? (toutes.isEmpty() ? null : toutes.get(0))
                : toutes.stream().filter(p -> p.getChemin().equals(chemin)).findFirst().orElse(null);
        if (page == null) {
            throw new Introuvable("Cette page n'existe pas.");
        }
        String adresse = "/s/" + site.getOrganisation().getSlug();
        List<BlocAffiche> affiches = new ArrayList<>();
        // Les numeros des images, lus une fois sans leur contenu (projection).
        Set<Long> imagesDuSite = siteService.numerosImages(site);
        List<SectionAffichee> sections = new ArrayList<>();
        // Le numero d'un bloc : sa place dans l'ordre de lecture (comme BlocsService.places).
        int[] compteur = {0};
        for (MiseEnPage.Section section : blocsService.miseEnPage(page).sections()) {
            boolean libre = MiseEnPage.LIBRE.equals(section.mode());
            // Le style est reverifie ici aussi : seules des valeurs connues deviennent du CSS, et une
            // image de fond retiree de la galerie entre-temps est simplement ignoree.
            StylesSite.Css cssSection = StylesSite.cssSection(
                    StylesSite.verifierSection(section.style(), imagesDuSite), adresse);
            List<List<ElementAffiche>> colonnes = new ArrayList<>();
            List<ElementAffiche> elements = new ArrayList<>();
            String disposition;
            if (libre) {
                for (MiseEnPage.Element element : section.dansLOrdre()) {
                    ajouter(elements, element, true, site, adresse, imagesDuSite, compteur, refus, affiches);
                }
                disposition = "--hauteur-libre:" + section.hauteur() + "px;";
            } else {
                StringBuilder grille = new StringBuilder();
                for (MiseEnPage.Colonne colonne : section.colonnes() == null ? List.<MiseEnPage.Colonne>of()
                        : section.colonnes()) {
                    if (colonne == null) {
                        continue; // JSON abime : on saute (meme regle que MiseEnPage.dansLOrdre)
                    }
                    List<ElementAffiche> dedans = new ArrayList<>();
                    for (MiseEnPage.Element element : colonne.elements() == null ? List.<MiseEnPage.Element>of()
                            : colonne.elements()) {
                        ajouter(dedans, element, false, site, adresse, imagesDuSite, compteur, refus, affiches);
                    }
                    colonnes.add(dedans);
                    grille.append(Math.max(1, Math.min(3, colonne.taille()))).append("fr ");
                }
                disposition = "--colonnes:" + (grille.isEmpty() ? "1fr" : grille.toString().trim()) + ";";
            }
            sections.add(new SectionAffichee(section.id(), libre,
                    new StylesSite.Css(cssSection.classes(), cssSection.css() + disposition), colonnes, elements));
        }
        List<SitePage> menu = toutes.stream().filter(SitePage::isDansMenu).toList();
        Map<String, String> theme = blocsService.theme(site);
        return new PagePublique(site, page, menu, affiches, adresse, !site.isPublie(), sections,
                StylesSite.cssTheme(theme), StylesSite.classeTheme(theme), StylesSite.adressePolices(theme, false));
    }

    /**
     * Prepare un bloc de la mise en page et l'ajoute a sa section, s'il est
     * d'une sorte connue et complet.
     *
     * @param dans         la liste ou l'ajouter (une colonne, ou la zone libre)
     * @param element      le bloc tel que range
     * @param libre        true en placement libre (sa position est ajoutee au CSS)
     * @param site         le site
     * @param adresse      le debut des adresses du site
     * @param imagesDuSite les numeros des images du site
     * @param compteur     le numero du prochain bloc (augmente ici)
     * @param refus        un formulaire a reafficher avec ses erreurs, ou null
     * @param affiches     tous les blocs affiches de la page (on y ajoute celui-ci)
     */
    private void ajouter(List<ElementAffiche> dans, MiseEnPage.Element element, boolean libre, Site site,
                         String adresse, Set<Long> imagesDuSite, int[] compteur, Refus refus,
                         List<BlocAffiche> affiches) {
        BlocsService.Bloc bloc = BlocsService.bloc(element);
        if (bloc == null) {
            return; // sorte inconnue : elle ne compte pas dans les numeros
        }
        int index = compteur[0]++;
        BlocAffiche affiche = preparer(site, adresse, imagesDuSite, index, bloc,
                refus != null && refus.index() == index ? refus : null);
        if (affiche == null) {
            return; // bloc incomplet : il n'apparait pas
        }
        affiches.add(affiche);
        StylesSite.Css css = StylesSite.cssBloc(StylesSite.verifierBloc(element.style(), imagesDuSite), adresse);
        String position = libre ? "--x:" + (int) element.x() + "%;--y:" + (int) element.y() + "px;--l:"
                + (int) element.l() + "%;" : "";
        dans.add(new ElementAffiche(affiche, new StylesSite.Css(css.classes(), css.css() + position)));
    }

    /**
     * Une image du site, pour l'envoyer au navigateur.
     *
     * @param slug          le slug de l'organisation
     * @param id            le numero de l'image
     * @param utilisateurId la personne connectee, ou null
     * @return l'image, avec son contenu
     * @throws Introuvable si le site n'est pas visible ou l'image n'en fait pas partie
     */
    @Transactional(readOnly = true)
    public SiteImage image(String slug, Long id, Long utilisateurId) {
        Site site = siteVisible(slug, utilisateurId);
        SiteImage image = images.findByIdAndSite(id, site).orElseThrow(() -> new Introuvable("Image introuvable."));
        image.getOctets(); // charge le contenu tant que la base est ouverte
        return image;
    }

    // ========================================================== formulaire

    /**
     * Recoit l'envoi d'un bloc « formulaire » : une nouvelle fiche dans l'app
     * du Studio choisie par l'editeur.
     *
     * <p>Contre les robots, le formulaire contient une case cachee
     * (« site_web ») qu'un humain ne voit pas et laisse vide : si elle est
     * remplie, on fait comme si tout allait bien, sans rien enregistrer.</p>
     *
     * @param slug          le slug de l'organisation
     * @param chemin        la fin de l'adresse de la page
     * @param index         la place du bloc formulaire dans la page
     * @param saisie        ce que le formulaire a envoye
     * @param utilisateurId la personne connectee, ou null
     * @return le message de remerciement a afficher
     * @throws Introuvable   si le site, la page, le bloc ou l'app n'existe pas
     * @throws StudioService.SaisieInvalide si une valeur ne convient pas
     */
    @Transactional
    public String envoyer(String slug, String chemin, int index, Map<String, String> saisie, Long utilisateurId) {
        Site site = siteVisible(slug, utilisateurId);
        SitePage page = pages.findBySiteAndChemin(site, chemin)
                .orElseThrow(() -> new Introuvable("Cette page n'existe pas."));
        List<BlocsService.Bloc> blocs = blocsService.blocs(page);
        if (index < 0 || index >= blocs.size() || blocs.get(index).type() != TypeBloc.FORMULAIRE
                || !blocs.get(index).complet()) {
            throw new Introuvable("Ce formulaire n'existe plus.");
        }
        BlocsService.Bloc bloc = blocs.get(index);
        String merci = bloc.valeur("merci").isEmpty() ? "Merci ! Votre message a bien été envoyé." : bloc.valeur("merci");
        if (!texte(saisie.get("site_web")).isEmpty()) {
            return merci; // un robot : rien n'est enregistre
        }
        StudioApp app = appDuSite(site, bloc.valeur("app"))
                .orElseThrow(() -> new Introuvable("Ce formulaire n'existe plus."));
        String titre = bloc.valeur("titre").isEmpty() ? page.getTitre() : bloc.valeur("titre");
        String auteur = "site : " + titre;
        studio.enregistrerDepuisSite(app, saisie, auteur.length() > 160 ? auteur.substring(0, 160) : auteur);
        return merci;
    }

    // ============================================================= outils

    /**
     * Le site d'une organisation, s'il peut etre montre a cette personne :
     * publie, ou en apercu pour un de ses editeurs.
     *
     * @param slug          le slug de l'organisation
     * @param utilisateurId la personne connectee, ou null
     * @return le site
     * @throws Introuvable sinon (sans dire pourquoi : on ne revele pas un site non publie)
     */
    private Site siteVisible(String slug, Long utilisateurId) {
        Organisation organisation = organisations.findBySlug(slug).filter(Organisation::isActive)
                .orElseThrow(() -> new Introuvable(INTROUVABLE));
        Site site = sites.findByOrganisation(organisation).orElseThrow(() -> new Introuvable(INTROUVABLE));
        if (!site.isPublie() && !estEditeur(organisation, utilisateurId)) {
            throw new Introuvable(INTROUVABLE);
        }
        return site;
    }

    /**
     * Dit si la personne connectee peut modifier le site de cette organisation.
     *
     * @param organisation  l'organisation du site
     * @param utilisateurId la personne connectee, ou null
     * @return true si elle est administrateur ou editeur choisi de ce site
     */
    private boolean estEditeur(Organisation organisation, Long utilisateurId) {
        if (utilisateurId == null) {
            return false;
        }
        return utilisateurs.findById(utilisateurId)
                .flatMap(utilisateur -> membres.findByOrganisationAndUtilisateur(organisation, utilisateur))
                .map(siteService::peutModifier)
                .orElse(false);
    }

    /**
     * L'app du Studio designee par un bloc, si elle est bien de l'organisation du site.
     *
     * @param site   le site
     * @param numero le numero de l'app, en texte
     * @return l'app, ou vide si elle a ete supprimee
     */
    private Optional<StudioApp> appDuSite(Site site, String numero) {
        try {
            // Un brouillon de l'Atelier IA ne s'affiche jamais sur un site public.
            return apps.findByIdAndOrganisation(Long.valueOf(numero), site.getOrganisation())
                    .filter(app -> !app.isBrouillon());
        } catch (NumberFormatException pasUnNumero) {
            return Optional.empty();
        }
    }

    /**
     * Prepare un bloc pour l'affichage.
     *
     * @param site    le site
     * @param adresse le debut des adresses du site
     * @param imagesDuSite les numeros des images du site
     * @param index   la place du bloc
     * @param bloc    le bloc
     * @param refus   le refus a reafficher dans ce bloc formulaire, ou null
     * @return le bloc pret ; null s'il est incomplet ou designe une image ou
     *         une app qui n'existe plus (il n'est alors pas affiche)
     */
    private BlocAffiche preparer(Site site, String adresse, Set<Long> imagesDuSite, int index,
                                 BlocsService.Bloc bloc, Refus refus) {
        if (!bloc.complet()) {
            return null;
        }
        return switch (bloc.type()) {
            case TITRE -> new BlocAffiche(index, bloc, null, null, null, null, null, null, null);
            case TEXTE -> new BlocAffiche(index, bloc, paragraphes(bloc.valeur("texte")),
                    null, null, null, null, null, null);
            case IMAGE -> {
                Long numero = Long.valueOf(bloc.valeur("image"));
                yield !imagesDuSite.contains(numero) ? null
                        : new BlocAffiche(index, bloc, null, null, null, adresse + "/images/" + numero,
                        null, null, null);
            }
            case BOUTON -> new BlocAffiche(index, bloc, null, null, adresseDuLien(adresse, bloc.valeur("lien")),
                    null, null, null, null);
            case HORAIRES -> new BlocAffiche(index, bloc, null, colonnes(bloc.valeur("lignes")), null, null,
                    null, null, null);
            case CONTACT -> new BlocAffiche(index, bloc, paragraphes(bloc.valeur("adresse")), null,
                    "true".equals(bloc.valeur("carte")) && !bloc.valeur("adresse").isEmpty()
                            ? "https://www.openstreetmap.org/search?query="
                            + URLEncoder.encode(bloc.valeur("adresse"), StandardCharsets.UTF_8)
                            : null,
                    null, null, null, null);
            case FORMULAIRE -> appDuSite(site, bloc.valeur("app"))
                    .map(app -> new BlocAffiche(index, bloc, null, null, null, null,
                            refus != null ? refus.champs() : studio.formulairePublic(app), null,
                            refus != null ? refus.message() : null))
                    .orElse(null);
            case LISTE -> appDuSite(site, bloc.valeur("app"))
                    .map(app -> new BlocAffiche(index, bloc, null, null, null, null, null,
                            studio.listePublique(app, nombre(bloc.valeur("nombre"))), null))
                    .orElse(null);
            case BANNIERE -> {
                // L'image est facultative ; une image retiree de la galerie est simplement oubliee.
                String numero = bloc.valeur("image");
                String image = numero.matches("\\d{1,18}") && imagesDuSite.contains(Long.valueOf(numero))
                        ? adresse + "/images/" + numero : null;
                String lien = bloc.valeur("bouton").isEmpty() || bloc.valeur("lien").isEmpty() ? null
                        : adresseDuLien(adresse, bloc.valeur("lien"));
                yield new BlocAffiche(index, bloc, paragraphes(bloc.valeur("accroche")), null, lien, image,
                        null, null, null);
            }
            case GALERIE -> {
                List<String> photos = Arrays.stream(bloc.valeur("images").split(","))
                        .map(String::trim)
                        .filter(n -> n.matches("\\d{1,18}") && imagesDuSite.contains(Long.valueOf(n)))
                        .map(n -> adresse + "/images/" + n).toList();
                yield photos.isEmpty() ? null
                        : new BlocAffiche(index, bloc, null, null, null, null, null, null, null, photos);
            }
            case CARTES, CHIFFRES -> new BlocAffiche(index, bloc, null, colonnes(bloc.valeur("lignes")), null, null,
                    null, null, null);
            // La video : le lecteur « sans cookie » de YouTube, avec le seul numero.
            // Le numero est reverifie ici aussi (11 lettres, chiffres, _ ou -) : par prudence,
            // rien d'autre ne peut se glisser dans l'adresse du lecteur.
            case VIDEO -> bloc.valeur("adresse").matches("[A-Za-z0-9_-]{11}")
                    ? new BlocAffiche(index, bloc, null, null,
                            "https://www.youtube-nocookie.com/embed/" + bloc.valeur("adresse"), null, null, null, null)
                    : null;
            // Le plan : Google Maps, charge seulement quand le visiteur le demande (site.js).
            case PLAN -> new BlocAffiche(index, bloc, paragraphes(bloc.valeur("adresse")), null,
                    "https://maps.google.com/maps?output=embed&q="
                            + URLEncoder.encode(bloc.valeur("adresse").replace('\n', ' '), StandardCharsets.UTF_8),
                    null, null, null, null);
            case SEPARATEUR -> new BlocAffiche(index, bloc, null, null, null, null, null, null, null);
        };
    }

    /**
     * L'adresse d'un bouton : une page du site devient « /s/club/contact » ;
     * une adresse complete (https://, mailto:, tel:) reste telle quelle.
     *
     * @param adresse le debut des adresses du site
     * @param lien    la destination enregistree dans le bloc
     * @return l'adresse a mettre dans le bouton
     */
    private static String adresseDuLien(String adresse, String lien) {
        return lien.contains(":") ? lien : adresse + "/" + lien;
    }

    /**
     * Decoupe un texte en paragraphes (separes par une ligne vide), chacun en lignes.
     *
     * @param texte le texte tape
     * @return les paragraphes, chacun en lignes
     */
    static List<List<String>> paragraphes(String texte) {
        List<List<String>> resultat = new ArrayList<>();
        for (String paragraphe : texte.replace("\r", "").split("\n\\s*\n")) {
            List<String> lignes = Arrays.stream(paragraphe.split("\n")).map(String::trim)
                    .filter(l -> !l.isEmpty()).toList();
            if (!lignes.isEmpty()) {
                resultat.add(lignes);
            }
        }
        return resultat;
    }

    /**
     * Decoupe les horaires : une ligne par cours, les colonnes separees par « | ».
     *
     * @param texte les lignes tapees (« Lundi | 18h-19h30 | Enfants »)
     * @return les lignes, chacune en colonnes
     */
    static List<List<String>> colonnes(String texte) {
        List<List<String>> resultat = new ArrayList<>();
        for (String ligne : texte.replace("\r", "").split("\n")) {
            if (!ligne.isBlank()) {
                resultat.add(Arrays.stream(ligne.split("\\|")).map(String::trim).toList());
            }
        }
        return resultat;
    }

    /**
     * Le nombre de fiches d'un bloc « liste ».
     *
     * @param valeur la case « nombre » (vide : 10)
     * @return un nombre de 1 a 50
     */
    private static int nombre(String valeur) {
        try {
            return Math.max(1, Math.min(50, Integer.parseInt(valeur)));
        } catch (NumberFormatException vide) {
            return 10;
        }
    }

    /**
     * Un texte sans espaces autour ; vide s'il est null.
     *
     * @param valeur le texte (peut etre null)
     * @return le texte nettoye
     */
    private static String texte(String valeur) {
        return valeur == null ? "" : valeur.trim();
    }
}
