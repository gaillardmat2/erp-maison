package fr.erpmaison.service;

import fr.erpmaison.depot.SiteCodeAppDepot;
import fr.erpmaison.depot.SiteCodeDepot;
import fr.erpmaison.depot.StudioAppDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.SiteCode;
import fr.erpmaison.domaine.SiteCodeApp;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.erreur.AccesRefuse;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Les sites codes : des sites developpes a part, que les administrateurs
 * d'une organisation inscrivent dans l'ERP pour qu'ils puissent s'en servir
 * (connexion des membres, apps du Studio, annuaire).
 *
 * <p>A l'inscription, le site recoit un identifiant (« site-k3x9... ») et une
 * cle secrete tiree au hasard. La cle n'est montree qu'une fois : l'ERP n'en
 * garde que l'empreinte BCrypt, comme pour un mot de passe. Perdue, on en
 * fabrique une nouvelle (l'ancienne cesse alors de fonctionner).</p>
 *
 * <p>Seuls les proprietaires et administrateurs gerent les sites codes de leur
 * organisation.</p>
 */
@Service
public class SiteCodeService {

    /** Le nombre de sites codes permis par organisation. */
    static final int SITES_PAR_ORGANISATION = 10;

    private static final String LETTRES = "abcdefghijklmnopqrstuvwxyz0123456789";

    private final SiteCodeDepot sitesCodes;
    private final SiteCodeAppDepot droits;
    private final StudioAppDepot apps;
    private final PasswordEncoder chiffreur;
    private final JournalService journal;
    private final SecureRandom hasard = new SecureRandom();

    /**
     * Le resultat d'une inscription ou d'un changement de cle : la cle en
     * clair, a montrer une seule fois.
     *
     * @param siteCode le site code
     * @param secret   sa cle secrete, en clair
     */
    public record Cle(SiteCode siteCode, String secret) {

        /**
         * Le texte de ce resultat, sans la cle : si un jour il est ecrit dans
         * les journaux, la cle n'y apparait pas.
         *
         * @return « Cle[site-k3x9..., secret masque] »
         */
        @Override
        public String toString() {
            return "Cle[" + siteCode.getClientId() + ", secret masqué]";
        }
    }

    /**
     * Les droits d'un site code sur une app du Studio, pour l'ecran.
     *
     * @param app    l'app
     * @param lire   true s'il peut lire ses fiches
     * @param ecrire true s'il peut en creer
     */
    public record DroitApp(StudioApp app, boolean lire, boolean ecrire) {
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param sitesCodes les sites codes
     * @param droits     leurs droits sur les apps du Studio
     * @param apps       les apps du Studio
     * @param chiffreur  pour chiffrer les cles secretes (BCrypt)
     * @param journal    pour noter les changements importants
     */
    public SiteCodeService(SiteCodeDepot sitesCodes, SiteCodeAppDepot droits, StudioAppDepot apps,
                           PasswordEncoder chiffreur, JournalService journal) {
        this.sitesCodes = sitesCodes;
        this.droits = droits;
        this.apps = apps;
        this.chiffreur = chiffreur;
        this.journal = journal;
    }

    // ===================================================== administration

    /**
     * Les sites codes de l'organisation de l'administrateur.
     *
     * @param admin le proprietaire ou administrateur
     * @return ses sites codes, par nom
     * @throws AccesRefuse si la personne n'est pas administrateur
     */
    @Transactional(readOnly = true)
    public List<SiteCode> liste(Membre admin) {
        verifierAdministrateur(admin);
        return sitesCodes.findByOrganisationOrderByNomAsc(admin.getOrganisation());
    }

    /**
     * Un site code de l'organisation de l'administrateur.
     *
     * @param admin le proprietaire ou administrateur
     * @param id    le numero du site code
     * @return le site code
     * @throws AccesRefuse si la personne n'est pas administrateur
     * @throws Introuvable si le site n'est pas de son organisation
     */
    @Transactional(readOnly = true)
    public SiteCode siteCode(Membre admin, Long id) {
        verifierAdministrateur(admin);
        return sitesCodes.findByIdAndOrganisation(id, admin.getOrganisation())
                .orElseThrow(() -> new Introuvable("Ce site codé n'existe pas, ou n'est pas de votre organisation."));
    }

    /**
     * Inscrit un site code et lui fabrique sa cle secrete.
     *
     * @param admin le proprietaire ou administrateur
     * @param nom   le nom du site (« Site du club »)
     * @return le site et sa cle en clair (a montrer une seule fois)
     * @throws AccesRefuse  si la personne n'est pas administrateur
     * @throws ErreurMetier si le nom est vide ou trop long, ou s'il y a deja trop de sites
     */
    @Transactional
    public Cle inscrire(Membre admin, String nom) {
        verifierAdministrateur(admin);
        String propre = verifierNom(nom);
        if (sitesCodes.findByOrganisationOrderByNomAsc(admin.getOrganisation()).size() >= SITES_PAR_ORGANISATION) {
            throw new ErreurMetier("Une organisation inscrit " + SITES_PAR_ORGANISATION + " sites codés au plus.");
        }
        String secret = nouveauSecret();
        SiteCode site = sitesCodes.save(new SiteCode(admin.getOrganisation(), propre, nouvelIdentifiant(),
                chiffreur.encode(secret)));
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Site codé inscrit", propre);
        return new Cle(site, secret);
    }

    /**
     * Change les reglages d'un site code.
     *
     * @param admin           le proprietaire ou administrateur
     * @param id              le numero du site code
     * @param nom             son nom
     * @param adresseRetour   l'adresse de retour apres la connexion des membres
     *                        (vide : pas de connexion des membres)
     * @param pageDeconnexion la page apres la deconnexion (facultative)
     * @param annuaire        true s'il peut lire l'annuaire des membres
     * @throws AccesRefuse  si la personne n'est pas administrateur
     * @throws Introuvable  si le site n'est pas de son organisation
     * @throws ErreurMetier si le nom ou une adresse ne convient pas
     */
    @Transactional
    public void regler(Membre admin, Long id, String nom, String adresseRetour, String pageDeconnexion,
                       boolean annuaire) {
        SiteCode site = siteCode(admin, id);
        site.regler(verifierNom(nom), adresse(adresseRetour, "L'adresse de retour"),
                adresse(pageDeconnexion, "La page après déconnexion"), annuaire);
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Site codé modifié", site.getNom());
    }

    /**
     * Fabrique une nouvelle cle secrete. L'ancienne cesse aussitot de fonctionner.
     *
     * @param admin le proprietaire ou administrateur
     * @param id    le numero du site code
     * @return le site et sa nouvelle cle en clair (a montrer une seule fois)
     * @throws AccesRefuse si la personne n'est pas administrateur
     * @throws Introuvable si le site n'est pas de son organisation
     */
    @Transactional
    public Cle changerCle(Membre admin, Long id) {
        SiteCode site = siteCode(admin, id);
        String secret = nouveauSecret();
        site.setSecretChiffre(chiffreur.encode(secret));
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Clé de site codé changée",
                site.getNom());
        return new Cle(site, secret);
    }

    /**
     * Desinscrit un site code : il ne peut plus rien faire dans l'ERP.
     *
     * @param admin le proprietaire ou administrateur
     * @param id    le numero du site code
     * @throws AccesRefuse si la personne n'est pas administrateur
     * @throws Introuvable si le site n'est pas de son organisation
     */
    @Transactional
    public void supprimer(Membre admin, Long id) {
        SiteCode site = siteCode(admin, id);
        // Ses droits sur les apps (site_code_app) partent avec lui : on delete cascade.
        sitesCodes.delete(site);
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Site codé supprimé", site.getNom());
    }

    /**
     * Les droits d'un site code sur chaque app du Studio de l'organisation.
     *
     * @param admin le proprietaire ou administrateur
     * @param id    le numero du site code
     * @return une ligne par app de l'organisation (sans droit : lire et ecrire a false)
     * @throws AccesRefuse si la personne n'est pas administrateur
     * @throws Introuvable si le site n'est pas de son organisation
     */
    @Transactional(readOnly = true)
    public List<DroitApp> droitsApps(Membre admin, Long id) {
        SiteCode site = siteCode(admin, id);
        Map<Long, SiteCodeApp> existants = new HashMap<>();
        for (SiteCodeApp droit : droits.findBySiteCode(site)) {
            existants.put(droit.getApp().getId(), droit);
        }
        List<DroitApp> lignes = new ArrayList<>();
        for (StudioApp app : apps.findByOrganisationAndBrouillonFalseOrderByNomAsc(admin.getOrganisation())) {
            SiteCodeApp droit = existants.get(app.getId());
            lignes.add(new DroitApp(app, droit != null && droit.isLire(), droit != null && droit.isEcrire()));
        }
        return lignes;
    }

    /**
     * Change les droits d'un site code sur une app du Studio.
     *
     * @param admin  le proprietaire ou administrateur
     * @param id     le numero du site code
     * @param appId  le numero de l'app
     * @param lire   true s'il peut lire les fiches
     * @param ecrire true s'il peut en creer
     * @throws AccesRefuse si la personne n'est pas administrateur
     * @throws Introuvable si le site ou l'app n'est pas de son organisation
     */
    @Transactional
    public void changerDroits(Membre admin, Long id, Long appId, boolean lire, boolean ecrire) {
        SiteCode site = siteCode(admin, id);
        StudioApp app = apps.findByIdAndOrganisation(appId, admin.getOrganisation())
                .orElseThrow(() -> new Introuvable("Cette app n'existe pas, ou n'est pas de votre organisation."));
        Optional<SiteCodeApp> existant = droits.findBySiteCodeAndApp(site, app);
        if (!lire && !ecrire) {
            existant.ifPresent(droits::delete);
        } else if (existant.isPresent()) {
            existant.get().changer(lire, ecrire);
        } else {
            droits.save(new SiteCodeApp(site, app, lire, ecrire));
        }
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Droits de site codé modifiés",
                site.getNom() + " / " + app.getNom() + " : lire " + (lire ? "oui" : "non")
                        + ", créer " + (ecrire ? "oui" : "non"));
    }

    // ========================================================== pour l'API

    /**
     * Le site code qui porte cet identifiant (celui de la personne connectee a l'API).
     *
     * @param clientId l'identifiant
     * @return le site code, ou vide (Presences, par exemple, n'est pas un site code)
     */
    @Transactional(readOnly = true)
    public Optional<SiteCode> parIdentifiant(String clientId) {
        return sitesCodes.findByClientId(clientId);
    }

    /**
     * Une app du Studio que le site code a le droit de lire, ou de remplir.
     *
     * @param site   le site code
     * @param appId  le numero de l'app
     * @param ecrire true pour le droit de creer des fiches, false pour celui de les lire
     * @return l'app
     * @throws Introuvable si l'app n'est pas de son organisation ou s'il n'a pas
     *                     ce droit (sans dire laquelle des deux : on ne revele rien)
     */
    @Transactional(readOnly = true)
    public StudioApp appPermise(SiteCode site, Long appId, boolean ecrire) {
        return apps.findByIdAndOrganisation(appId, site.getOrganisation())
                .filter(app -> !app.isBrouillon()) // un brouillon de l'Atelier IA n'est ouvert a aucun site
                .flatMap(app -> droits.findBySiteCodeAndApp(site, app))
                .filter(droit -> ecrire ? droit.isEcrire() : droit.isLire())
                .map(SiteCodeApp::getApp)
                .orElseThrow(() -> new Introuvable("Cette app n'existe pas, ou ce site n'y a pas accès."));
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
     * Verifie le nom d'un site code.
     *
     * @param nom le nom tape
     * @return le nom sans espaces autour
     * @throws ErreurMetier s'il est vide ou fait plus de 80 caracteres
     */
    private static String verifierNom(String nom) {
        String propre = nom == null ? "" : nom.trim();
        if (propre.isEmpty() || propre.length() > 80) {
            throw new ErreurMetier("Donnez un nom au site (80 caractères au plus).");
        }
        return propre;
    }

    /**
     * Verifie une adresse donnee pour un site code. Elle est analysee en
     * entier (java.net.URI), pas seulement sur son debut :
     * <ul>
     *   <li>https:// obligatoire (le code de connexion y voyage), sauf
     *       http://127.0.0.1 pour essayer sur son poste (Spring refuse le mot
     *       « localhost » dans une adresse de retour : il faut ecrire 127.0.0.1) ;</li>
     *   <li>un vrai nom de serveur, sans « identifiant@ » devant (une adresse
     *       comme https://club.be@pirate.be menerait chez pirate.be) ;</li>
     *   <li>pas de « # », 300 caracteres au plus.</li>
     * </ul>
     *
     * @param valeur ce qui a ete tape (peut etre vide)
     * @param quoi   le nom de la case, pour le message d'erreur
     * @return l'adresse, ou null si la case est vide
     * @throws ErreurMetier si l'adresse ne convient pas
     */
    static String adresse(String valeur, String quoi) {
        String propre = valeur == null ? "" : valeur.trim();
        if (propre.isEmpty()) {
            return null;
        }
        String refus = quoi + " doit être une adresse complète qui commence par https:// "
                + "(ou http://127.0.0.1 pour un essai), sans « # », 300 caractères au plus.";
        if (propre.length() > 300) {
            throw new ErreurMetier(refus);
        }
        URI uri;
        try {
            uri = new URI(propre);
        } catch (URISyntaxException illisible) {
            throw new ErreurMetier(refus);
        }
        String schema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        boolean serveurPermis = "https".equals(schema)
                || ("http".equals(schema) && "127.0.0.1".equals(uri.getHost()));
        if (!uri.isAbsolute() || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getFragment() != null || !serveurPermis) {
            throw new ErreurMetier(refus);
        }
        return propre;
    }

    /**
     * Un nouvel identifiant de site code, tire au hasard (« site-k3x9q2... »).
     *
     * @return un identifiant que personne n'utilise encore
     */
    private String nouvelIdentifiant() {
        String identifiant;
        do {
            StringBuilder lettres = new StringBuilder("site-");
            for (int i = 0; i < 12; i++) {
                lettres.append(LETTRES.charAt(hasard.nextInt(LETTRES.length())));
            }
            identifiant = lettres.toString();
        } while (sitesCodes.findByClientId(identifiant).isPresent());
        return identifiant;
    }

    /**
     * Une nouvelle cle secrete : 32 octets tires au hasard, ecrits en lettres
     * et chiffres (environ 43 caracteres).
     *
     * @return la cle, en clair
     */
    private String nouveauSecret() {
        byte[] octets = new byte[32];
        hasard.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }
}
