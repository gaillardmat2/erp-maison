package fr.erpmaison.service;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioAccesDepot;
import fr.erpmaison.depot.StudioAppDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.NiveauAcces;
import fr.erpmaison.domaine.StudioAcces;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.erreur.AccesRefuse;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Qui voit et qui modifie les fiches de chaque app du Studio.
 *
 * <p>La regle tient en trois lignes :</p>
 * <ol>
 *   <li>les proprietaires et administrateurs peuvent toujours tout faire ;</li>
 *   <li>les simples membres ont le niveau general de l'app
 *       ({@link StudioApp#getAccesMembres()}) : aucun, voir ou modifier ;</li>
 *   <li>une personne choisie peut recevoir plus que ce niveau general
 *       ({@link StudioAcces}), jamais moins.</li>
 * </ol>
 *
 * <p>Une app cachee repond « introuvable », comme une app qui n'existe pas :
 * on ne revele pas son existence a qui ne doit pas la voir.</p>
 */
@Service
public class AccesStudioService {

    private static final String INTROUVABLE = "Cette app n'existe pas, ou n'est pas de votre organisation.";

    private final StudioAppDepot apps;
    private final StudioAccesDepot acces;
    private final MembreDepot membres;
    private final JournalService journal;

    /**
     * Une ligne de la page « Qui a acces » : un simple membre, son acces
     * particulier eventuel et ce qu'il peut faire au final.
     *
     * @param membre      le membre
     * @param particulier son acces particulier, ou null s'il suit le niveau general
     * @param effectif    ce qu'il peut faire au final (le plus fort des deux)
     */
    public record LigneAcces(Membre membre, NiveauAcces particulier, NiveauAcces effectif) {
    }

    /**
     * Une app que la personne peut voir, avec ce qu'elle peut y faire.
     *
     * @param app    l'app
     * @param niveau VOIR ou MODIFIER
     */
    public record AppVisible(StudioApp app, NiveauAcces niveau) {
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param apps    les apps du Studio
     * @param acces   les acces particuliers
     * @param membres les membres des organisations
     * @param journal pour noter chaque changement de droits
     */
    public AccesStudioService(StudioAppDepot apps, StudioAccesDepot acces, MembreDepot membres,
                              JournalService journal) {
        this.apps = apps;
        this.acces = acces;
        this.membres = membres;
        this.journal = journal;
    }

    // ============================================================ lecture

    /**
     * Ce qu'une personne peut faire dans une app.
     *
     * @param moi le membre connecte
     * @param app l'app (de son organisation)
     * @return son niveau : AUCUN, VOIR ou MODIFIER
     */
    @Transactional(readOnly = true)
    public NiveauAcces niveau(Membre moi, StudioApp app) {
        if (moi.peutAdministrer()) {
            return NiveauAcces.MODIFIER;
        }
        if (app.isBrouillon()) {
            return NiveauAcces.AUCUN; // un brouillon de l'Atelier IA n'est ouvert qu'aux administrateurs
        }
        NiveauAcces particulier = acces.findByAppAndMembre(app, moi).map(StudioAcces::getNiveau).orElse(null);
        return app.getAccesMembres().auMoins(particulier);
    }

    /**
     * Les apps qu'une personne peut voir, avec son niveau dans chacune.
     * On lit ses acces particuliers en une seule requete, pas une par app.
     *
     * @param moi le membre connecte
     * @return les apps visibles avec le niveau de la personne, dans l'ordre
     *         des noms ; les apps cachees et les brouillons de l'Atelier IA n'y sont pas
     */
    @Transactional(readOnly = true)
    public List<AppVisible> visibles(Membre moi) {
        Map<Long, NiveauAcces> particuliers = new HashMap<>();
        if (!moi.peutAdministrer()) {
            for (StudioAcces a : acces.findByMembre(moi)) {
                particuliers.put(a.getApp().getId(), a.getNiveau());
            }
        }
        List<AppVisible> resultat = new ArrayList<>();
        for (StudioApp app : apps.findByOrganisationAndBrouillonFalseOrderByNomAsc(moi.getOrganisation())) {
            NiveauAcces niveau = moi.peutAdministrer() ? NiveauAcces.MODIFIER
                    : app.getAccesMembres().auMoins(particuliers.get(app.getId()));
            if (niveau.peutVoir()) {
                resultat.add(new AppVisible(app, niveau));
            }
        }
        return resultat;
    }

    /**
     * Les numeros des apps qu'une personne peut voir (pour savoir si un
     * champ « lien » pointe vers une app qui lui est cachee).
     *
     * @param moi le membre connecte
     * @return les numeros des apps visibles
     */
    @Transactional(readOnly = true)
    public Set<Long> numerosVisibles(Membre moi) {
        Set<Long> numeros = new HashSet<>();
        for (AppVisible visible : visibles(moi)) {
            numeros.add(visible.app().getId());
        }
        return numeros;
    }

    /**
     * Une app que la personne a le droit de voir.
     *
     * @param moi le membre connecte
     * @param id  le numero de l'app
     * @return l'app
     * @throws Introuvable si elle n'existe pas dans son organisation, ou lui est cachee
     */
    @Transactional(readOnly = true)
    public StudioApp pourVoir(Membre moi, Long id) {
        StudioApp app = apps.findByIdAndOrganisation(id, moi.getOrganisation())
                .orElseThrow(() -> new Introuvable(INTROUVABLE));
        if (!niveau(moi, app).peutVoir()) {
            throw new Introuvable(INTROUVABLE);
        }
        return app;
    }

    /**
     * Une app dont la personne a le droit de modifier les fiches.
     *
     * @param moi le membre connecte
     * @param id  le numero de l'app
     * @return l'app
     * @throws Introuvable si elle n'existe pas dans son organisation, ou lui est cachee
     * @throws AccesRefuse si la personne peut seulement consulter
     */
    @Transactional(readOnly = true)
    public StudioApp pourModifier(Membre moi, Long id) {
        StudioApp app = pourVoir(moi, id);
        if (!niveau(moi, app).peutModifier()) {
            throw new AccesRefuse("Vous pouvez consulter les fiches de cette app, pas les modifier.");
        }
        return app;
    }

    /**
     * Le tableau de la page « Qui a acces » : chaque simple membre de
     * l'organisation, avec son acces particulier et son niveau final. Les
     * proprietaires et administrateurs n'y sont pas : ils ont toujours tout.
     *
     * @param admin le proprietaire ou administrateur (deja verifie)
     * @param app   l'app (de son organisation)
     * @return une ligne par simple membre, par ordre alphabetique
     */
    @Transactional(readOnly = true)
    public List<LigneAcces> tableau(Membre admin, StudioApp app) {
        verifierAdministrateur(admin);
        Map<Long, NiveauAcces> particuliers = new HashMap<>();
        for (StudioAcces a : acces.findByApp(app)) {
            particuliers.put(a.getMembre().getId(), a.getNiveau());
        }
        List<LigneAcces> lignes = new ArrayList<>();
        for (Membre membre : membres.membresDe(admin.getOrganisation())) {
            if (!membre.peutAdministrer()) {
                NiveauAcces particulier = particuliers.get(membre.getId());
                lignes.add(new LigneAcces(membre, particulier, app.getAccesMembres().auMoins(particulier)));
            }
        }
        return lignes;
    }

    // ======================================================= modification

    /**
     * Change le niveau general des simples membres dans une app.
     *
     * @param admin  le proprietaire ou administrateur (deja verifie)
     * @param appId  le numero de l'app
     * @param niveau le nouveau niveau general
     * @throws AccesRefuse  si la personne n'est pas administrateur
     * @throws Introuvable  si l'app n'est pas de son organisation
     * @throws ErreurMetier si aucun niveau n'est donne
     */
    @Transactional
    public void changerNiveauGeneral(Membre admin, Long appId, NiveauAcces niveau) {
        verifierAdministrateur(admin);
        StudioApp app = appDeSonOrganisation(admin, appId);
        if (niveau == null) {
            throw new ErreurMetier("Choisissez ce que peuvent faire les membres.");
        }
        if (niveau == app.getAccesMembres()) {
            return; // rien ne change : rien a noter au journal
        }
        app.setAccesMembres(niveau);
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Accès Studio modifié",
                app.getNom() + " : tous les membres → " + niveau.getLibelle());
    }

    /**
     * Donne a une personne choisie un acces particulier a une app, ou le lui
     * retire (elle suit alors le niveau general).
     *
     * @param admin    le proprietaire ou administrateur (deja verifie)
     * @param appId    le numero de l'app
     * @param membreId le numero du membre choisi
     * @param niveau   VOIR ou MODIFIER ; null pour retirer l'acces particulier
     * @throws AccesRefuse  si la personne n'est pas administrateur
     * @throws Introuvable  si l'app ou le membre n'est pas de son organisation
     * @throws ErreurMetier si le membre est administrateur (il a deja tout),
     *                      si le niveau demande est AUCUN, ou si quelqu'un
     *                      d'autre a change le meme acces au meme instant
     */
    @Transactional
    public void changerAccesParticulier(Membre admin, Long appId, Long membreId, NiveauAcces niveau) {
        verifierAdministrateur(admin);
        StudioApp app = appDeSonOrganisation(admin, appId);
        Membre membre = membres.findByIdAndOrganisation(membreId, admin.getOrganisation())
                .orElseThrow(() -> new Introuvable("Ce membre n'est pas de votre organisation."));
        if (membre.peutAdministrer()) {
            throw new ErreurMetier("Les propriétaires et administrateurs ont toujours accès à tout.");
        }
        if (niveau == NiveauAcces.AUCUN) {
            // Un acces particulier ne peut que donner plus : pour cacher l'app
            // a quelqu'un, on baisse le niveau general.
            throw new ErreurMetier("Un accès particulier donne plus que le réglage général, jamais moins.");
        }
        StudioAcces existant = acces.findByAppAndMembre(app, membre).orElse(null);
        NiveauAcces avant = existant == null ? null : existant.getNiveau();
        if (avant == niveau) {
            return; // rien ne change : rien a noter au journal
        }
        if (niveau == null) {
            acces.delete(existant);
        } else if (existant == null) {
            try {
                // saveAndFlush ecrit tout de suite : si un autre onglet vient de
                // creer la meme ligne, la base refuse (contrainte uk_studio_acces)
                // ICI, ou l'on peut l'attraper, et pas plus tard.
                acces.saveAndFlush(new StudioAcces(app, membre, niveau));
            } catch (DataIntegrityViolationException dejaCree) {
                throw new ErreurMetier("Cet accès vient d'être modifié ailleurs. Rechargez la page et réessayez.");
            }
        } else {
            existant.setNiveau(niveau);
        }
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Accès Studio modifié",
                app.getNom() + " : " + membre.getUtilisateur().getEmail() + " → "
                        + (niveau == null ? "réglage général" : niveau.getLibelle()));
    }

    // ============================================================= outils

    /**
     * Verifie que la personne est proprietaire ou administrateur. Les pages
     * le verifient deja (Droits.administrateur) ; le service le reverifie pour
     * qu'un futur appel oublie ne puisse pas changer les droits.
     *
     * @param admin la personne qui agit
     * @throws AccesRefuse si elle n'est que simple membre
     */
    private static void verifierAdministrateur(Membre admin) {
        if (!admin.peutAdministrer()) {
            throw new AccesRefuse("Seuls les propriétaires et administrateurs règlent les accès.");
        }
    }

    /**
     * Une app de l'organisation de la personne (sans regarder ses droits :
     * l'appelant est administrateur, il voit tout).
     *
     * @param admin la personne qui agit
     * @param appId le numero de l'app
     * @return l'app
     * @throws Introuvable si elle n'est pas de son organisation
     */
    private StudioApp appDeSonOrganisation(Membre admin, Long appId) {
        return apps.findByIdAndOrganisation(appId, admin.getOrganisation())
                .orElseThrow(() -> new Introuvable(INTROUVABLE));
    }
}
