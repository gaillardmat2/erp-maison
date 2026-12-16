package fr.erpmaison;

import fr.erpmaison.depot.AppInstalleeDepot;
import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.AppInstallee;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.AppService;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.OrganisationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

/**
 * Les promesses du socle, verifiees a chaque poussee par GitHub Actions :
 * <ul>
 *   <li>une organisation ne voit jamais les donnees d'une autre, meme en
 *       trafiquant un identifiant dans l'adresse ;</li>
 *   <li>un simple membre n'ouvre pas les pages d'administration ;</li>
 *   <li>seul le super-administrateur ouvre la plateforme ;</li>
 *   <li>une organisation garde toujours un proprietaire ;</li>
 *   <li>chaque page s'affiche (un gabarit casse ferait echouer le test).</li>
 * </ul>
 * Chaque test est annule a la fin (@Transactional) : ils ne se genent pas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class IsolationEtDroitsTest {

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membreService;
    @Autowired private AppService appService;
    @Autowired private MembreDepot membres;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private AppInstalleeDepot apps;

    private OrganisationService.Creation clubA;
    private Membre proprietaireA;
    private Membre proprietaireB;
    private Membre simpleMembreA;
    private AppInstallee appDeB;

    @BeforeEach
    void deuxOrganisations() {
        clubA = organisations.creer("Club A", "alice@test.local", "Alice", "admin@test.local");
        OrganisationService.Creation clubB = organisations.creer("Club B", "bob@test.local", "Bob", "admin@test.local");
        proprietaireA = membreDe(clubA, "alice@test.local");
        proprietaireB = membreDe(clubB, "bob@test.local");
        appDeB = appService.ajouter(proprietaireB, "Planning secret de B", null, "https://b.example", null);
        simpleMembreA = membreService.ajouter(proprietaireA, "marc@test.local", "Marc", RoleOrganisation.MEMBRE).membre();
        // Sans cela, l'accueil renverrait vers « Mon compte » pour changer le mot de passe.
        for (String email : new String[] {"alice@test.local", "bob@test.local", "marc@test.local"}) {
            Utilisateur u = utilisateurs.findByEmail(email).orElseThrow();
            u.setMotDePasseProvisoire(false);
        }
    }

    @Test
    void sansConnexionOnArriveSurLaPageDeConnexion() throws Exception {
        mvc.perform(get("/")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/connexion"));
    }

    @Test
    void uneInvitationAccepteePermetDeSeConnecter() throws Exception {
        // Pendant les tests, l'envoi d'e-mails n'est pas configure : le lien est rendu a l'administrateur.
        String lien = clubA.invitation().lienATransmettre();
        String jeton = lien.substring(lien.lastIndexOf('/') + 1);
        mvc.perform(post("/invitation/" + jeton).with(csrf())
                        .param("motDePasse", "un-mot-de-passe-solide").param("confirmation", "un-mot-de-passe-solide"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/connexion*"));
        mvc.perform(formLogin("/connexion").userParameter("email").passwordParam("motDePasse")
                        .user("alice@test.local").password("un-mot-de-passe-solide"))
                .andExpect(authenticated().withUsername("alice@test.local"));
    }

    @Test
    void laccueilNeMontreQueLesAppsDeSonOrganisation() throws Exception {
        mvc.perform(get("/").with(user(compte("alice@test.local"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Club A")))
                .andExpect(content().string(not(containsString("Planning secret de B"))));
    }

    @Test
    void unIdentifiantDuneAutreOrganisationNeMeneARien() throws Exception {
        mvc.perform(post("/apps/" + appDeB.getId() + "/retrait").with(csrf()).with(user(compte("alice@test.local"))))
                .andExpect(status().isNotFound());
        assertThat(apps.existsById(appDeB.getId())).isTrue();

        mvc.perform(post("/membres/" + proprietaireB.getId() + "/retrait").with(csrf()).with(user(compte("alice@test.local"))))
                .andExpect(status().isNotFound());
        assertThat(membres.existsById(proprietaireB.getId())).isTrue();
    }

    @Test
    void unSimpleMembreNOuvrePasLAdministration() throws Exception {
        for (String page : new String[] {"/membres", "/apps", "/journal"}) {
            mvc.perform(get(page).with(user(compte("marc@test.local")))).andExpect(status().isForbidden());
        }
    }

    @Test
    void seulLeSuperAdministrateurOuvreLaPlateforme() throws Exception {
        mvc.perform(get("/organisations").with(user(compte("alice@test.local")))).andExpect(status().isForbidden());
        mvc.perform(get("/organisations").with(user(compte("admin@test.local")))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Club B")));
    }

    @Test
    void uneOrganisationGardeToujoursUnProprietaire() {
        assertThatThrownBy(() -> membreService.changerRole(proprietaireA, proprietaireA.getId(), RoleOrganisation.ADMIN))
                .isInstanceOf(ErreurMetier.class);
        assertThatThrownBy(() -> membreService.changerRole(simpleMembreA, proprietaireA.getId(), RoleOrganisation.MEMBRE))
                .isInstanceOf(ErreurMetier.class);
    }

    @Test
    void deuxOrganisationsDuMemeNomOntDesIdentifiantsDifferents() {
        OrganisationService.Creation autre = organisations.creer("Club A", "carla@test.local", "Carla", "admin@test.local");
        assertThat(autre.organisation().getSlug()).isEqualTo("club-a-2");
    }

    @Test
    void chaquePageSAffiche() throws Exception {
        for (String page : new String[] {"/", "/membres", "/apps", "/journal", "/compte"}) {
            mvc.perform(get(page).with(user(compte("alice@test.local")))).andExpect(status().isOk());
        }
        for (String page : new String[] {"/organisations", "/organisations/nouvelle"}) {
            mvc.perform(get(page).with(user(compte("admin@test.local")))).andExpect(status().isOk());
        }
        mvc.perform(get("/connexion")).andExpect(status().isOk());
    }

    @Test
    void uneErreurRameneALaPagePrecedenteAvecUneFenetre() throws Exception {
        mvc.perform(post("/membres").with(csrf()).with(user(compte("alice@test.local")))
                        .header("Referer", "http://localhost/membres")
                        .param("email", "marc@test.local").param("nom", "Marc").param("role", "MEMBRE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/membres*"));
    }

    private CompteConnecte compte(String email) {
        return new CompteConnecte(utilisateurs.findByEmail(email).orElseThrow());
    }

    private Membre membreDe(OrganisationService.Creation creation, String email) {
        return membres.findByOrganisationAndUtilisateur(creation.organisation(),
                utilisateurs.findByEmail(email).orElseThrow()).orElseThrow();
    }
}
