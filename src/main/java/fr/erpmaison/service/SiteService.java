package fr.erpmaison.service;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.SiteDepot;
import fr.erpmaison.depot.SiteEditeurDepot;
import fr.erpmaison.depot.SiteImageDepot;
import fr.erpmaison.depot.SitePageDepot;
import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SiteEditeur;
import fr.erpmaison.domaine.SiteImage;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.erreur.AccesRefuse;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Le site web d'une organisation : ses reglages, ses pages, ses images et ses
 * editeurs. Le contenu des pages (les blocs) est dans {@link BlocsService} ;
 * l'affichage public dans {@link SitePublicService}.
 *
 * <p>Qui peut quoi :</p>
 * <ul>
 *   <li>proprietaires et administrateurs : tout (creer le site, le publier,
 *       choisir les editeurs, modifier les pages) ;</li>
 *   <li>editeurs choisis : modifier les reglages, les pages et les images ;</li>
 *   <li>les autres membres : rien (le site public, eux aussi le voient une fois publie).</li>
 * </ul>
 */
@Service
public class SiteService {

    /** Le nombre d'images permis par site (elles sont gardees en base). */
    static final int IMAGES_PAR_SITE = 60;
    /** La taille maximale d'une image : 2 Mo. */
    static final int TAILLE_IMAGE_MAX = 2 * 1024 * 1024;
    /** Le nombre de pages permis par site. */
    static final int PAGES_PAR_SITE = 20;
    /** Des fins d'adresse reservees aux images et aux formulaires du site public. */
    private static final Set<String> CHEMINS_RESERVES = Set.of("images", "formulaire");

    private final SiteDepot sites;
    private final SitePageDepot pages;
    private final SiteImageDepot images;
    private final SiteEditeurDepot editeurs;
    private final MembreDepot membres;
    private final JournalService journal;

    /**
     * Un simple membre, sur la page des editeurs.
     *
     * @param membre  le membre
     * @param editeur true s'il est editeur choisi du site
     */
    public record Candidat(Membre membre, boolean editeur) {
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param sites    les sites
     * @param pages    leurs pages
     * @param images   leurs images
     * @param editeurs leurs editeurs choisis
     * @param membres  les membres des organisations
     * @param journal  pour noter les changements importants
     */
    public SiteService(SiteDepot sites, SitePageDepot pages, SiteImageDepot images, SiteEditeurDepot editeurs,
                       MembreDepot membres, JournalService journal) {
        this.sites = sites;
        this.pages = pages;
        this.images = images;
        this.editeurs = editeurs;
        this.membres = membres;
        this.journal = journal;
    }

    // ============================================================= droits

    /**
     * Dit si une personne peut modifier le site de son organisation.
     *
     * @param moi le membre (peut etre null : personne de connecte)
     * @return true pour un proprietaire, un administrateur ou un editeur choisi
     */
    @Transactional(readOnly = true)
    public boolean peutModifier(Membre moi) {
        if (moi == null) {
            return false;
        }
        if (moi.peutAdministrer()) {
            return true;
        }
        return sites.findByOrganisation(moi.getOrganisation())
                .flatMap(site -> editeurs.findBySiteAndMembre(site, moi))
                .isPresent();
    }

    /**
     * Le site de la personne, pour le modifier. Pour un proprietaire ou un
     * administrateur, le site est cree au premier passage, avec une page
     * d'accueil prete a remplir.
     *
     * @param moi le membre connecte
     * @return le site de son organisation
     * @throws AccesRefuse si la personne ne peut pas modifier le site
     */
    @Transactional
    public Site ouvrir(Membre moi) {
        if (!peutModifier(moi)) {
            throw new AccesRefuse("Seuls les administrateurs et les éditeurs choisis modifient le site.");
        }
        Optional<Site> existant = sites.findByOrganisation(moi.getOrganisation());
        if (existant.isPresent()) {
            return existant.get();
        }
        Organisation organisation = moi.getOrganisation();
        // Le titre du site fait 80 caracteres au plus ; le nom d'une organisation peut etre plus long.
        String titre = organisation.getNom().length() > 80 ? organisation.getNom().substring(0, 80)
                : organisation.getNom();
        Site site = sites.save(new Site(organisation, titre, Couleurs.BLEU));
        SitePage accueil = new SitePage(site, "Accueil", "accueil", 0);
        accueil.setBlocs(BlocsService.ACCUEIL_DE_DEPART);
        pages.save(accueil);
        journal.noter(organisation, moi.getUtilisateur().getEmail(), "Site créé", null);
        return site;
    }

    /**
     * Change le titre, la description et la couleur du site.
     *
     * @param moi         le membre connecte
     * @param titre       le titre du site
     * @param description une phrase de presentation (facultative)
     * @param couleur     la couleur du bandeau (une couleur de la palette)
     * @throws AccesRefuse  si la personne ne peut pas modifier le site
     * @throws ErreurMetier si le titre est vide ou un texte trop long
     */
    @Transactional
    public void regler(Membre moi, String titre, String description, String couleur) {
        Site site = ouvrir(moi);
        String propre = texte(titre);
        if (propre.isEmpty() || propre.length() > 80) {
            throw new ErreurMetier("Donnez un titre au site (80 caractères au plus).");
        }
        String phrase = texte(description);
        if (phrase.length() > 200) {
            throw new ErreurMetier("La description fait 200 caractères au plus.");
        }
        site.regler(propre, phrase.isEmpty() ? null : phrase, Couleurs.valide(couleur));
    }

    /**
     * Publie le site (tout le monde le voit) ou le remet en apercu (seuls les
     * editeurs le voient).
     *
     * @param admin  le proprietaire ou administrateur
     * @param publie true pour publier
     * @throws AccesRefuse si la personne n'est pas administrateur
     */
    @Transactional
    public void publier(Membre admin, boolean publie) {
        verifierAdministrateur(admin);
        Site site = ouvrir(admin);
        if (site.isPublie() != publie) {
            site.setPublie(publie);
            journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(),
                    publie ? "Site publié" : "Site retiré", null);
        }
    }

    // ============================================================== pages

    /**
     * Les pages d'un site, dans l'ordre du menu.
     *
     * @param site le site
     * @return ses pages (la premiere est l'accueil)
     */
    @Transactional(readOnly = true)
    public List<SitePage> pagesDe(Site site) {
        return pages.findBySiteOrderByOrdreAscIdAsc(site);
    }

    /**
     * Une page du site de la personne, pour la modifier.
     *
     * @param moi le membre connecte
     * @param id  le numero de la page
     * @return la page
     * @throws AccesRefuse si la personne ne peut pas modifier le site
     * @throws Introuvable si la page n'est pas de ce site
     */
    @Transactional
    public SitePage page(Membre moi, Long id) {
        Site site = ouvrir(moi);
        return pages.findByIdAndSite(id, site)
                .orElseThrow(() -> new Introuvable("Cette page n'existe pas, ou n'est pas de votre site."));
    }

    /**
     * Ajoute une page a la fin du menu. Son adresse vient de son titre
     * (« Nos horaires » → horaires... /s/club/nos-horaires) et ne change plus.
     *
     * @param moi   le membre connecte
     * @param titre le titre de la page
     * @return la page creee
     * @throws AccesRefuse  si la personne ne peut pas modifier le site
     * @throws ErreurMetier si le titre est vide ou trop long, ou s'il y a trop de pages
     */
    @Transactional
    public SitePage ajouterPage(Membre moi, String titre) {
        Site site = ouvrir(moi);
        String propre = verifierTitrePage(titre);
        List<SitePage> existantes = pagesDe(site);
        if (existantes.size() >= PAGES_PAR_SITE) {
            throw new ErreurMetier("Un site a " + PAGES_PAR_SITE + " pages au plus.");
        }
        int ordre = existantes.isEmpty() ? 0 : existantes.get(existantes.size() - 1).getOrdre() + 1;
        SitePage page = pages.save(new SitePage(site, propre, cheminLibre(site, propre), ordre));
        journal.noter(moi.getOrganisation(), moi.getUtilisateur().getEmail(), "Page de site ajoutée", propre);
        return page;
    }

    /**
     * Change le titre d'une page et sa presence dans le menu.
     *
     * @param moi      le membre connecte
     * @param id       le numero de la page
     * @param titre    son nouveau titre
     * @param dansMenu true pour la montrer dans le menu
     * @throws AccesRefuse  si la personne ne peut pas modifier le site
     * @throws Introuvable  si la page n'est pas de ce site
     * @throws ErreurMetier si le titre est vide ou trop long
     */
    @Transactional
    public void reglerPage(Membre moi, Long id, String titre, boolean dansMenu) {
        SitePage page = page(moi, id);
        page.setTitre(verifierTitrePage(titre));
        page.setDansMenu(dansMenu);
    }

    /**
     * Fait monter une page d'une place dans le menu (la premiere est l'accueil).
     *
     * @param moi le membre connecte
     * @param id  le numero de la page
     * @throws AccesRefuse si la personne ne peut pas modifier le site
     * @throws Introuvable si la page n'est pas de ce site
     */
    @Transactional
    public void monterPage(Membre moi, Long id) {
        SitePage page = page(moi, id);
        List<SitePage> liste = new ArrayList<>(pagesDe(page.getSite()));
        int place = liste.indexOf(page);
        if (place > 0) {
            liste.remove(place);
            liste.add(place - 1, page);
            // On renumerote tout : l'ordre reste propre (0, 1, 2...).
            for (int i = 0; i < liste.size(); i++) {
                liste.get(i).setOrdre(i);
            }
        }
    }

    /**
     * Supprime une page. La derniere page d'un site ne peut pas l'etre.
     *
     * @param moi le membre connecte
     * @param id  le numero de la page
     * @throws AccesRefuse  si la personne ne peut pas modifier le site
     * @throws Introuvable  si la page n'est pas de ce site
     * @throws ErreurMetier s'il ne reste que cette page
     */
    @Transactional
    public void supprimerPage(Membre moi, Long id) {
        SitePage page = page(moi, id);
        if (pagesDe(page.getSite()).size() <= 1) {
            throw new ErreurMetier("Un site garde au moins une page.");
        }
        pages.delete(page);
        journal.noter(moi.getOrganisation(), moi.getUtilisateur().getEmail(), "Page de site supprimée",
                page.getTitre());
    }

    // ============================================================= images

    /**
     * La galerie du site, sans le contenu des images.
     *
     * @param site le site
     * @return un resume par image, les plus recentes d'abord
     */
    @Transactional(readOnly = true)
    public List<SiteImageDepot.Resume> galerie(Site site) {
        return images.findBySiteOrderByIdDesc(site);
    }

    /**
     * Garde une image envoyee. Son type est lu dans son contenu (les premiers
     * octets), pas dans son nom : un fichier « photo.jpg » qui n'est pas une
     * image est refuse. Le format SVG est refuse (il peut contenir du code).
     *
     * @param moi    le membre connecte
     * @param nom    le nom du fichier envoye
     * @param octets son contenu
     * @return l'image gardee
     * @throws AccesRefuse  si la personne ne peut pas modifier le site
     * @throws ErreurMetier si le fichier est vide, trop gros, n'est pas une
     *                      image PNG, JPEG, GIF ou WebP, ou si la galerie est pleine
     */
    @Transactional
    public SiteImage ajouterImage(Membre moi, String nom, byte[] octets) {
        Site site = ouvrir(moi);
        if (octets == null || octets.length == 0) {
            throw new ErreurMetier("Choisissez une image à envoyer.");
        }
        if (octets.length > TAILLE_IMAGE_MAX) {
            throw new ErreurMetier("Cette image est trop lourde : 2 Mo au plus.");
        }
        String type = typeReel(octets);
        if (type == null) {
            throw new ErreurMetier("Envoyez une image PNG, JPEG, GIF ou WebP.");
        }
        if (images.countBySite(site) >= IMAGES_PAR_SITE) {
            throw new ErreurMetier("La galerie est pleine (" + IMAGES_PAR_SITE + " images) : supprimez-en une.");
        }
        String propre = texte(nom);
        if (propre.isEmpty()) {
            propre = "image";
        }
        if (propre.length() > 120) {
            propre = propre.substring(0, 120);
        }
        return images.save(new SiteImage(site, propre, type, octets));
    }

    /**
     * Supprime une image. Les blocs « image » qui l'affichaient n'affichent
     * plus rien jusqu'a ce qu'on leur en choisisse une autre.
     *
     * @param moi le membre connecte
     * @param id  le numero de l'image
     * @throws AccesRefuse si la personne ne peut pas modifier le site
     * @throws Introuvable si l'image n'est pas de ce site
     */
    @Transactional
    public void supprimerImage(Membre moi, Long id) {
        Site site = ouvrir(moi);
        images.delete(images.findByIdAndSite(id, site)
                .orElseThrow(() -> new Introuvable("Cette image n'existe pas, ou n'est pas de votre site.")));
    }

    /**
     * Les numeros des images d'un site (pour verifier un bloc « image »).
     *
     * @param site le site
     * @return les numeros de ses images
     */
    @Transactional(readOnly = true)
    public Set<Long> numerosImages(Site site) {
        Set<Long> numeros = new HashSet<>();
        for (SiteImageDepot.Resume image : galerie(site)) {
            numeros.add(image.getId());
        }
        return numeros;
    }

    /**
     * Le type d'une image, lu dans ses premiers octets (la « signature » de
     * chaque format). Pas « private » pour que les tests puissent l'appeler.
     *
     * @param octets le contenu du fichier
     * @return « image/png », « image/jpeg », « image/gif » ou « image/webp » ;
     *         null si ce n'est aucun de ces formats
     */
    static String typeReel(byte[] octets) {
        if (commencePar(octets, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (commencePar(octets, 0, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (commencePar(octets, 0, 'G', 'I', 'F', '8')) {
            return "image/gif";
        }
        if (commencePar(octets, 0, 'R', 'I', 'F', 'F') && commencePar(octets, 8, 'W', 'E', 'B', 'P')) {
            return "image/webp";
        }
        return null;
    }

    /**
     * Dit si des octets contiennent une suite donnee a une position donnee.
     *
     * @param octets  le contenu du fichier
     * @param depart  la position ou la suite doit commencer
     * @param attendu la suite attendue (des valeurs de 0 a 255)
     * @return true si la suite est bien la
     */
    private static boolean commencePar(byte[] octets, int depart, int... attendu) {
        if (octets.length < depart + attendu.length) {
            return false;
        }
        for (int i = 0; i < attendu.length; i++) {
            if ((octets[depart + i] & 0xFF) != attendu[i]) {
                return false;
            }
        }
        return true;
    }

    // =========================================================== editeurs

    /**
     * Les simples membres de l'organisation, chacun avec l'indication
     * « editeur choisi » ou non. Les administrateurs n'y sont pas : ils
     * modifient toujours le site.
     *
     * @param admin le proprietaire ou administrateur
     * @return une ligne par simple membre, par ordre alphabetique
     * @throws AccesRefuse si la personne n'est pas administrateur
     */
    @Transactional
    public List<Candidat> candidats(Membre admin) {
        verifierAdministrateur(admin);
        Site site = ouvrir(admin);
        Set<Long> choisis = new HashSet<>();
        for (SiteEditeur editeur : editeurs.findBySite(site)) {
            choisis.add(editeur.getMembre().getId());
        }
        List<Candidat> liste = new ArrayList<>();
        for (Membre membre : membres.membresDe(admin.getOrganisation())) {
            if (!membre.peutAdministrer()) {
                liste.add(new Candidat(membre, choisis.contains(membre.getId())));
            }
        }
        return liste;
    }

    /**
     * Fait d'un simple membre un editeur du site, ou le lui retire.
     *
     * @param admin    le proprietaire ou administrateur
     * @param membreId le numero du membre
     * @param editeur  true pour en faire un editeur, false pour le retirer
     * @throws AccesRefuse  si la personne n'est pas administrateur
     * @throws Introuvable  si le membre n'est pas de son organisation
     * @throws ErreurMetier si le membre est administrateur (il a deja tout)
     */
    @Transactional
    public void choisirEditeur(Membre admin, Long membreId, boolean editeur) {
        verifierAdministrateur(admin);
        Site site = ouvrir(admin);
        Membre membre = membres.findByIdAndOrganisation(membreId, admin.getOrganisation())
                .orElseThrow(() -> new Introuvable("Ce membre n'est pas de votre organisation."));
        if (membre.peutAdministrer()) {
            throw new ErreurMetier("Les propriétaires et administrateurs modifient toujours le site.");
        }
        Optional<SiteEditeur> existant = editeurs.findBySiteAndMembre(site, membre);
        if (editeur == existant.isPresent()) {
            return; // rien ne change
        }
        if (editeur) {
            editeurs.save(new SiteEditeur(site, membre));
        } else {
            editeurs.delete(existant.get());
        }
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(),
                editeur ? "Éditeur du site ajouté" : "Éditeur du site retiré", membre.getUtilisateur().getEmail());
    }

    // ============================================================= outils

    /**
     * Verifie que la personne est proprietaire ou administrateur.
     *
     * @param admin la personne qui agit
     * @throws AccesRefuse si elle ne l'est pas
     */
    private static void verifierAdministrateur(Membre admin) {
        if (!admin.peutAdministrer()) {
            throw new AccesRefuse("Réservé aux propriétaires et administrateurs.");
        }
    }

    /**
     * Verifie le titre d'une page.
     *
     * @param titre le titre tape
     * @return le titre sans espaces autour
     * @throws ErreurMetier s'il est vide ou fait plus de 60 caracteres
     */
    private static String verifierTitrePage(String titre) {
        String propre = texte(titre);
        if (propre.isEmpty() || propre.length() > 60) {
            throw new ErreurMetier("Donnez un titre à la page (60 caractères au plus).");
        }
        return propre;
    }

    /**
     * Une fin d'adresse libre pour une nouvelle page : tiree du titre
     * (« Nos horaires » → « nos-horaires »), avec -2, -3... si elle est deja prise.
     *
     * @param site  le site
     * @param titre le titre de la page
     * @return une fin d'adresse que personne n'utilise encore dans ce site
     */
    private String cheminLibre(Site site, String titre) {
        String base = Slugs.depuis(titre);
        if (base.length() > 50) {
            base = base.substring(0, 50);
        }
        if (CHEMINS_RESERVES.contains(base)) {
            base = "page-" + base;
        }
        String chemin = base;
        int numero = 2;
        while (pages.findBySiteAndChemin(site, chemin).isPresent()) {
            chemin = base + "-" + numero++;
        }
        return chemin;
    }

    /**
     * Un texte sans espaces autour ; vide s'il est null.
     *
     * @param valeur le texte tape (peut etre null)
     * @return le texte nettoye
     */
    private static String texte(String valeur) {
        return valeur == null ? "" : valeur.trim();
    }
}
