package fr.erpmaison.service;

import fr.erpmaison.depot.AppInstalleeDepot;
import fr.erpmaison.domaine.AppInstallee;
import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Les apps codees du lanceur : les ajouter, les retirer.
 * Meme principe que MembreService : l'organisation vient de l'auteur.
 */
@Service
public class AppService {

    private final AppInstalleeDepot apps;
    private final JournalService journal;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param apps    le depot des apps installees
     * @param journal pour noter chaque ajout et retrait
     */
    public AppService(AppInstalleeDepot apps, JournalService journal) {
        this.apps = apps;
        this.journal = journal;
    }

    /**
     * Les apps du lanceur d'une organisation.
     *
     * @param organisation l'organisation
     * @return ses apps, par ordre alphabetique de nom ; vide s'il n'y en a aucune
     */
    public List<AppInstallee> appsDe(Organisation organisation) {
        return apps.findByOrganisationOrderByNomAsc(organisation);
    }

    /**
     * Ajoute une app au lanceur de l'organisation de l'auteur, et le note
     * dans le journal. Les droits (administrateur) sont verifies avant, par
     * le controleur.
     *
     * @param auteur      le membre qui ajoute l'app ; son organisation est celle
     *                    qui recoit l'app
     * @param nom         le nom affiche sur la tuile
     * @param description une courte phrase ; vide ou null pour aucune
     * @param adresse     l'adresse web de l'app, qui doit commencer par
     *                    http:// ou https://
     * @param couleur     la couleur choisie ; une couleur inconnue est remplacee
     *                    par une couleur autorisee (voir {@link Couleurs#valide})
     * @return l'app enregistree
     * @throws ErreurMetier si l'adresse ne commence pas par http:// ou https://
     */
    @Transactional
    public AppInstallee ajouter(Membre auteur, String nom, String description, String adresse, String couleur) {
        String adresseNette = adresse == null ? "" : adresse.trim();
        if (!adresseNette.startsWith("https://") && !adresseNette.startsWith("http://")) {
            throw new ErreurMetier("L'adresse de l'app doit commencer par https:// (ou http://).");
        }
        String descriptionNette = description == null || description.isBlank() ? null : description.trim();
        AppInstallee app = apps.save(new AppInstallee(auteur.getOrganisation(), nom.trim(),
                descriptionNette, adresseNette, Couleurs.valide(couleur)));
        journal.noter(auteur.getOrganisation(), auteur.getUtilisateur().getEmail(), "App ajoutée",
                app.getNom() + " (" + app.getAdresse() + ")");
        return app;
    }

    /**
     * Retire une app du lanceur, et le note dans le journal.
     *
     * @param auteur le membre qui retire l'app
     * @param appId  l'identifiant de l'app a retirer
     * @throws Introuvable si l'app n'existe pas dans l'organisation de l'auteur
     */
    @Transactional
    public void retirer(Membre auteur, Long appId) {
        AppInstallee app = apps.findByIdAndOrganisation(appId, auteur.getOrganisation())
                .orElseThrow(() -> new Introuvable("Cette app n'existe pas dans "
                        + auteur.getOrganisation().getNom() + "."));
        apps.delete(app);
        journal.noter(auteur.getOrganisation(), auteur.getUtilisateur().getEmail(), "App retirée", app.getNom());
    }
}
