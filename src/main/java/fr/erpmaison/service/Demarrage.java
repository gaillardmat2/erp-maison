package fr.erpmaison.service;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.OrganisationDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Utilisateur;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ce qui se fait une seule fois, au premier demarrage.
 *
 * <ol>
 *   <li>Creer le premier super-administrateur, a partir des variables
 *       ERP_ADMIN_EMAIL et ERP_ADMIN_MOT_DE_PASSE, s'il n'en existe aucun.</li>
 *   <li>Sur le poste de developpement (erp.demo=true), creer une organisation
 *       de demonstration avec une app, pour avoir quelque chose a regarder.</li>
 * </ol>
 */
@Component
public class Demarrage implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(Demarrage.class);

    private final UtilisateurDepot utilisateurs;
    private final OrganisationDepot organisations;
    private final OrganisationService organisationService;
    private final AppService appService;
    private final MembreDepot membres;
    private final PasswordEncoder chiffreur;

    @Value("${erp.admin.email:}")
    private String emailAdmin;

    @Value("${erp.admin.mot-de-passe:}")
    private String motDePasseAdmin;

    @Value("${erp.admin.nom:Administrateur}")
    private String nomAdmin;

    @Value("${erp.demo:false}")
    private boolean demo;

    public Demarrage(UtilisateurDepot utilisateurs, OrganisationDepot organisations,
                     OrganisationService organisationService, AppService appService,
                     MembreDepot membres, PasswordEncoder chiffreur) {
        this.utilisateurs = utilisateurs;
        this.organisations = organisations;
        this.organisationService = organisationService;
        this.appService = appService;
        this.membres = membres;
        this.chiffreur = chiffreur;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        Utilisateur admin = premierSuperAdmin();
        if (demo && admin != null && organisations.count() == 0) {
            organisationDeDemonstration(admin);
        }
    }

    private Utilisateur premierSuperAdmin() {
        if (utilisateurs.existsBySuperAdminTrue()) {
            return utilisateurs.findByEmail(emailAdmin.trim().toLowerCase()).orElse(null);
        }
        if (emailAdmin.isBlank() || motDePasseAdmin.isBlank()) {
            LOG.warn("Aucun super-administrateur : renseignez ERP_ADMIN_EMAIL et ERP_ADMIN_MOT_DE_PASSE.");
            return null;
        }
        Utilisateur admin = utilisateurs.findByEmail(emailAdmin.trim().toLowerCase())
                .orElseGet(() -> new Utilisateur(emailAdmin, nomAdmin, chiffreur.encode(motDePasseAdmin)));
        admin.setSuperAdmin(true);
        LOG.info("Super-administrateur créé : {}", admin.getEmail());
        return utilisateurs.save(admin);
    }

    private void organisationDeDemonstration(Utilisateur admin) {
        OrganisationService.Creation creation = organisationService.creer(
                "Club de démonstration", admin.getEmail(), admin.getNom(), admin.getEmail());
        Membre proprietaire = membres.findByOrganisationAndUtilisateur(creation.organisation(), admin)
                .orElseThrow();
        appService.ajouter(proprietaire, "Présences", "Appel, élèves, moniteurs et comptabilité du club",
                "https://presences-78m8.onrender.com", Couleurs.VERT);
        LOG.info("Organisation de démonstration créée.");
    }
}
