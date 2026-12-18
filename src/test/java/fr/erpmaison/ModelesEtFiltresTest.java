package fr.erpmaison;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.domaine.VueApp;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.OrganisationService;
import fr.erpmaison.service.StudioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Les modeles d'apps (etape 8c) et les filtres / totaux des vues (etape 8b) :
 * Olga (proprietaire) cree « Inscriptions » puis « Cotisations » depuis les
 * modeles ; les cotisations se relient d'elles-memes aux inscriptions.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ModelesEtFiltresTest {

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private StudioService studio;
    @Autowired private StudioChampDepot champs;
    @Autowired private StudioFicheDepot fiches;

    private Membre olga;
    private CompteConnecte compteOlga;
    private CompteConnecte compteMax;

    /** Prepare un club : Olga (proprietaire) et Max (simple membre). */
    @BeforeEach
    void unClub() {
        OrganisationService.Creation club = organisations.creer("Club Modèles", "olga@modeles.test", "Olga",
                "admin@test.local");
        olga = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@modeles.test").orElseThrow()).orElseThrow();
        Membre max = membres.ajouter(olga, "max@modeles.test", "Max", RoleOrganisation.MEMBRE).membre();
        compteOlga = new CompteConnecte(olga.getUtilisateur());
        compteMax = new CompteConnecte(max.getUtilisateur());
    }

    /**
     * Retrouve une app du club par son nom.
     *
     * @param nom le nom de l'app
     * @return l'app
     */
    private StudioApp app(String nom) {
        return studio.appsDe(olga.getOrganisation()).stream().filter(a -> a.getNom().equals(nom)).findFirst()
                .orElseThrow();
    }

    /**
     * Les modeles : proposes aux administrateurs seulement ; une app creee avec
     * ses champs, sa vue et ses exemples ; le lien vers les inscriptions ; un
     * nom deja pris ; un modele inconnu.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesModeles() throws Exception {
        mvc.perform(get("/studio").with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("/studio/modeles/cotisations")));
        mvc.perform(get("/studio").with(user(compteMax))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/studio/modeles/"))));
        mvc.perform(post("/studio/modeles/agenda").with(csrf()).with(user(compteMax)))
                .andExpect(status().isForbidden());

        // « Cotisations » sans app « Inscriptions » ni « Contacts » : le membre est un simple texte,
        // et les 3 exemples sont crees avec le nom tape.
        mvc.perform(post("/studio/modeles/cotisations").param("avecExemples", "true").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        StudioApp seules = app("Cotisations");
        assertThat(champs.findByAppOrderByOrdreAscIdAsc(seules).get(0).getType()).isEqualTo(TypeChamp.TEXTE);
        assertThat(fiches.countByApp(seules)).isEqualTo(3);

        // « Inscriptions » avec ses exemples : 9 champs, le tableur, 3 fiches.
        mvc.perform(post("/studio/modeles/inscriptions").param("avecExemples", "true").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        StudioApp inscriptions = app("Inscriptions");
        assertThat(champs.findByAppOrderByOrdreAscIdAsc(inscriptions)).hasSize(9);
        assertThat(inscriptions.getVue()).isEqualTo(VueApp.GRILLE);
        assertThat(fiches.countByApp(inscriptions)).isEqualTo(3);

        // Les cotisations, encore : « Cotisations (2) », dont le « Membre » pointe vers les inscriptions,
        // et le 1er exemple vers la fiche « Léa Dupont ».
        mvc.perform(post("/studio/modeles/cotisations").param("avecExemples", "true").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        StudioApp cotisations = app("Cotisations (2)");
        StudioChamp membre = champs.findByAppOrderByOrdreAscIdAsc(cotisations).get(0);
        assertThat(membre.getType()).isEqualTo(TypeChamp.LIEN);
        assertThat(membre.getAppLiee()).isEqualTo(inscriptions.getId());
        assertThat(fiches.countByApp(cotisations)).isEqualTo(3);
        mvc.perform(get("/studio/apps/" + cotisations.getId() + "/donnees").with(user(compteOlga))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[0].cases.c" + membre.getId() + ".texte").value("Léa Dupont"));

        // « Agenda » sans exemple : le calendrier, aucune fiche ; le second s'appelle « Agenda (2) ».
        mvc.perform(post("/studio/modeles/agenda").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/studio/modeles/agenda").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        assertThat(app("Agenda").getVue()).isEqualTo(VueApp.CALENDRIER);
        assertThat(fiches.countByApp(app("Agenda"))).isZero();
        assertThat(app("Agenda (2)")).isNotNull();

        // Un modele inconnu n'existe pas.
        mvc.perform(post("/studio/modeles/inconnu").with(csrf()).with(user(compteOlga)))
                .andExpect(status().isNotFound());
    }

    /**
     * Les filtres et les totaux : les zones sont dans les pages des vues, et la
     * liste (dessinee par le serveur) porte le numero de chaque fiche pour
     * que le script puisse cacher celles qui ne passent pas les filtres.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesFiltresEtLesTotaux() throws Exception {
        mvc.perform(post("/studio/modeles/materiel").param("avecExemples", "true").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        StudioApp materiel = app("Matériel");
        List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(materiel);
        assertThat(sesChamps.get(2).getType()).isEqualTo(TypeChamp.NOMBRE);
        String base = "/studio/apps/" + materiel.getId();

        mvc.perform(get(base + "/grille").with(user(compteMax))).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"vue-filtres\"")))
                .andExpect(content().string(containsString("id=\"vue-totaux\"")));
        mvc.perform(get(base + "/liste").with(user(compteMax))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-fiche=\"")))
                .andExpect(content().string(containsString("/js/studio-liste.js")))
                .andExpect(content().string(containsString("id=\"vue-filtres\"")));
        // Les donnees lues par les filtres : les quantites des exemples (40, 12, 8), telles qu'enregistrees.
        mvc.perform(get(base + "/donnees").with(user(compteMax)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.colonnes[2].type").value("NOMBRE"))
                .andExpect(jsonPath("$.lignes[0].cases.c" + sesChamps.get(2).getId() + ".valeur").value("40"));
    }
}
