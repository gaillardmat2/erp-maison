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

    public AppService(AppInstalleeDepot apps, JournalService journal) {
        this.apps = apps;
        this.journal = journal;
    }

    public List<AppInstallee> appsDe(Organisation organisation) {
        return apps.findByOrganisationOrderByNomAsc(organisation);
    }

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

    @Transactional
    public void retirer(Membre auteur, Long appId) {
        AppInstallee app = apps.findByIdAndOrganisation(appId, auteur.getOrganisation())
                .orElseThrow(() -> new Introuvable("Cette app n'existe pas dans "
                        + auteur.getOrganisation().getNom() + "."));
        apps.delete(app);
        journal.noter(auteur.getOrganisation(), auteur.getUtilisateur().getEmail(), "App retirée", app.getNom());
    }
}
