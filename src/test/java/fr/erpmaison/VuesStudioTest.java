package fr.erpmaison;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.NiveauAcces;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.domaine.VueApp;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.AccesStudioService;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Les vues des apps du Studio (etape 8) : l'app « Stages » (nom obligatoire,
 * date) s'ouvre en tableur ; on modifie une case, on ajoute et supprime une
 * ligne, puis on passe au calendrier et aux cartes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class VuesStudioTest {

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private StudioService studio;
    @Autowired private AccesStudioService acces;
    @Autowired private StudioChampDepot champs;
    @Autowired private StudioFicheDepot fiches;

    private Membre olga;
    private Membre max;
    private StudioApp stages;
    private StudioChamp nom;
    private StudioChamp date;
    private String base;

    /** Prepare un club : Olga (proprietaire), Max (membre), et l'app « Stages » avec une fiche. */
    @BeforeEach
    void unClub() {
        OrganisationService.Creation club = organisations.creer("Club Vues", "olga@vues.test", "Olga",
                "admin@test.local");
        olga = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@vues.test").orElseThrow()).orElseThrow();
        max = membres.ajouter(olga, "max@vues.test", "Max", RoleOrganisation.MEMBRE).membre();
        stages = studio.creerApp(olga, "Stages", null, null);
        studio.ajouterChamp(olga, stages.getId(), "Nom", TypeChamp.TEXTE, true, null, null);
        studio.ajouterChamp(olga, stages.getId(), "Date", TypeChamp.DATE, false, null, null);
        List<StudioChamp> liste = champs.findByAppOrderByOrdreAscIdAsc(stages);
        nom = liste.get(0);
        date = liste.get(1);
        studio.enregistrer(olga, stages, null, Map.of("c" + nom.getId(), "Stage d'été"));
        base = "/studio/apps/" + stages.getId();
    }

    /**
     * Le tableur : la page, les donnees en JSON, une case modifiee (et une
     * date fausse refusee en JSON), une ligne ajoutee puis supprimee.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void leTableur() throws Exception {
        CompteConnecte compteMax = new CompteConnecte(max.getUtilisateur());
        Long fiche = fiches.findByAppOrderByIdAsc(stages).get(0).getId();

        mvc.perform(get(base).with(user(compteMax))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-vue=\"grille\"")))
                .andExpect(content().string(containsString("/js/studio-grille.js")));
        mvc.perform(get(base + "/donnees").with(user(compteMax)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peutModifier").value(true))
                .andExpect(jsonPath("$.colonnes[1].type").value("DATE"))
                .andExpect(jsonPath("$.lignes[0].cases.c" + nom.getId() + ".texte").value("Stage d'été"));

        mvc.perform(post(base + "/cases").with(csrf()).with(user(compteMax)).accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ficheId\":" + fiche + ",\"champId\":" + date.getId() + ",\"valeur\":\"2026-07-14\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cases.c" + date.getId() + ".texte").value("14/07/2026"));
        mvc.perform(post(base + "/cases").with(csrf()).with(user(compteMax)).accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ficheId\":" + fiche + ",\"champId\":" + date.getId() + ",\"valeur\":\"pas une date\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Date invalide."));
        // Vider un champ obligatoire est refuse.
        mvc.perform(post(base + "/cases").with(csrf()).with(user(compteMax)).accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ficheId\":" + fiche + ",\"champId\":" + nom.getId() + ",\"valeur\":\"\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post(base + "/lignes").with(csrf()).with(user(compteMax)).accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"c" + date.getId() + "\":\"2026-08-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.champs.c" + nom.getId()).value("Ce champ est obligatoire."));
        String reponse = mvc.perform(post(base + "/lignes").with(csrf()).with(user(compteMax))
                        .accept(MediaType.APPLICATION_JSON).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"c" + nom.getId() + "\":\"Stage d'automne\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(fiches.countByApp(stages)).isEqualTo(2);
        Long nouvelle = Long.valueOf(reponse.replaceAll("^\\{\"id\":(\\d+).*$", "$1"));
        mvc.perform(post(base + "/lignes/" + nouvelle + "/suppression").with(csrf()).with(user(compteMax))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());
        assertThat(fiches.countByApp(stages)).isEqualTo(1);
    }

    /**
     * En consultation, on lit les donnees mais on ne modifie aucune case.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void enConsultationLeTableurEstEnLectureSeule() throws Exception {
        acces.changerNiveauGeneral(olga, stages.getId(), NiveauAcces.VOIR);
        CompteConnecte compteMax = new CompteConnecte(max.getUtilisateur());
        Long fiche = fiches.findByAppOrderByIdAsc(stages).get(0).getId();
        mvc.perform(get(base + "/donnees").with(user(compteMax)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peutModifier").value(false));
        mvc.perform(post(base + "/cases").with(csrf()).with(user(compteMax)).accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ficheId\":" + fiche + ",\"champId\":" + nom.getId() + ",\"valeur\":\"Pirate\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").exists());
    }

    /**
     * La vue principale se choisit ; le calendrier demande un champ date ; le
     * « + » d'un jour pre-remplit la date de la nouvelle fiche.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void laVuePrincipaleEtLeCalendrier() throws Exception {
        CompteConnecte compteOlga = new CompteConnecte(olga.getUtilisateur());
        StudioApp sansDate = studio.creerApp(olga, "Matériel", null, null);
        assertThatThrownBy(() -> studio.changerVue(olga, sansDate.getId(), VueApp.CALENDRIER))
                .isInstanceOf(ErreurMetier.class);
        assertThat(studio.vuesPossibles(sansDate)).doesNotContain(VueApp.CALENDRIER);

        mvc.perform(post(base + "/vue").with(csrf()).with(user(compteOlga)).param("vue", "CALENDRIER"))
                .andExpect(status().is3xxRedirection());
        assertThat(stages.getVue()).isEqualTo(VueApp.CALENDRIER);
        mvc.perform(get(base).with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-vue=\"calendrier\"")));
        mvc.perform(get(base + "/cartes").with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("/js/studio-cartes.js")));
        mvc.perform(get(base + "/liste").with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Stage d")));
        mvc.perform(get(base + "/fiches/nouvelle").param("c" + date.getId(), "2026-12-24").with(user(compteOlga)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"2026-12-24\"")));
        // Un simple membre ne change pas la vue principale.
        mvc.perform(post(base + "/vue").with(csrf()).with(user(new CompteConnecte(max.getUtilisateur())))
                        .param("vue", "GRILLE"))
                .andExpect(status().isForbidden());
    }
}
