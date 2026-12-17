package fr.erpmaison;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.OrganisationService;
import fr.erpmaison.service.SiteCodeService;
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
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Les sites codes (etape 7) : le « Club Code » inscrit son site, lui permet
 * l'app « Stages » (lecture) et « Inscriptions » (creation) ; le site lit,
 * cree des fiches, lit l'annuaire et fait se connecter les membres du club.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SiteCodeTest {

    private static final String RETOUR = "https://club.test/login/oauth2/code/erp";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private SiteCodeService sitesCodes;
    @Autowired private StudioService studio;
    @Autowired private StudioChampDepot champs;
    @Autowired private StudioFicheDepot fiches;

    private Membre olga;
    private Membre max;
    private String slug;
    private StudioApp stages;
    private StudioApp inscriptions;
    private StudioChamp nom;
    private StudioChamp email;

    /**
     * Prepare le club : Olga (proprietaire), Max (membre), l'app « Stages »
     * (un champ) et l'app « Inscriptions » (nom obligatoire, e-mail).
     */
    @BeforeEach
    void unClub() {
        OrganisationService.Creation club = organisations.creer("Club Code", "olga@code.test", "Olga",
                "admin@test.local");
        slug = club.organisation().getSlug();
        olga = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@code.test").orElseThrow()).orElseThrow();
        max = membres.ajouter(olga, "max@code.test", "Max", RoleOrganisation.MEMBRE).membre();
        stages = studio.creerApp(olga, "Stages", null, null);
        studio.ajouterChamp(olga, stages.getId(), "Stage", TypeChamp.TEXTE, true, null, null);
        studio.enregistrer(olga, stages, null,
                java.util.Map.of("c" + champs.findByAppOrderByOrdreAscIdAsc(stages).get(0).getId(), "Stage d'été"));
        inscriptions = studio.creerApp(olga, "Inscriptions", null, null);
        studio.ajouterChamp(olga, inscriptions.getId(), "Nom", TypeChamp.TEXTE, true, null, null);
        studio.ajouterChamp(olga, inscriptions.getId(), "E-mail", TypeChamp.EMAIL, false, null, null);
        List<StudioChamp> liste = champs.findByAppOrderByOrdreAscIdAsc(inscriptions);
        nom = liste.get(0);
        email = liste.get(1);
    }

    /** Les adresses sont analysees en entier : https, ou http://127.0.0.1 ; pas de « identifiant@ ». */
    @Test
    void lesAdressesSontVerifiees() {
        Long id = sitesCodes.inscrire(olga, "Site du club").siteCode().getId();
        for (String mauvaise : List.of("http://club.test/retour", "http://localhost:8080/retour",
                "https://club.test@pirate.test/retour", "https://club.test/retour#x", "javascript:alert(1)",
                "pas une adresse")) {
            assertThatThrownBy(() -> sitesCodes.regler(olga, id, "Site", mauvaise, null, false))
                    .as(mauvaise).isInstanceOf(ErreurMetier.class);
        }
        sitesCodes.regler(olga, id, "Site", RETOUR, "https://club.test/", true);
        sitesCodes.regler(olga, id, "Site", "http://127.0.0.1:8081/login/oauth2/code/erp", null, false);
    }

    /**
     * L'API du Studio : rien sans droit (404), lecture avec le droit « lire »,
     * creation avec le droit « creer » (refus detaille en JSON si une valeur
     * ne convient pas), et jamais l'app d'un autre club.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lApiDuStudioRespecteLesDroits() throws Exception {
        SiteCodeService.Cle cle = sitesCodes.inscrire(olga, "Site du club");
        String id = cle.siteCode().getClientId();
        String lecture = "/api/studio/apps/" + stages.getId() + "/fiches";
        String creation = "/api/studio/apps/" + inscriptions.getId() + "/fiches";

        mvc.perform(get(lecture).with(httpBasic(id, cle.secret()))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erreur").exists());
        mvc.perform(get(lecture).with(httpBasic(id, "pas-la-bonne-cle"))).andExpect(status().isUnauthorized());
        // Une adresse inconnue sous /api repond aussi en JSON, pas par une page.
        mvc.perform(get("/api/n-existe-pas").with(httpBasic(id, cle.secret()))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erreur").exists());

        sitesCodes.changerDroits(olga, cle.siteCode().getId(), stages.getId(), true, false);
        mvc.perform(get(lecture).with(httpBasic(id, cle.secret()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.app.nom").value("Stages"))
                .andExpect(jsonPath("$.fiches[0].valeurs.*").value(org.hamcrest.Matchers.hasItem("Stage d'été")));
        // Lire ne donne pas le droit de creer.
        mvc.perform(post(lecture).with(httpBasic(id, cle.secret())).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());

        sitesCodes.changerDroits(olga, cle.siteCode().getId(), inscriptions.getId(), false, true);
        mvc.perform(post(creation).with(httpBasic(id, cle.secret())).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"c" + email.getId() + "\": \"pas-une-adresse\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.champs.c" + nom.getId()).exists())
                .andExpect(jsonPath("$.champs.c" + email.getId()).value(org.hamcrest.Matchers.startsWith("Adresse e-mail invalide")));
        mvc.perform(post(creation).with(httpBasic(id, cle.secret())).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"c" + nom.getId() + "\": \"Léa\", \"c" + email.getId() + "\": \"lea@exemple.be\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber());
        assertThat(fiches.findByAppOrderByIdAsc(inscriptions).get(0).getCreePar()).isEqualTo("site codé : Site du club");

        // Un autre club ne peut pas donner a son site l'acces a une app de ce club.
        OrganisationService.Creation autre = organisations.creer("Autre Club", "zoe@code.test", "Zoé",
                "admin@test.local");
        Membre zoe = membresEnBase.findByOrganisationAndUtilisateur(autre.organisation(),
                utilisateurs.findByEmail("zoe@code.test").orElseThrow()).orElseThrow();
        Long siteDeZoe = sitesCodes.inscrire(zoe, "Site de Zoé").siteCode().getId();
        assertThatThrownBy(() -> sitesCodes.changerDroits(zoe, siteDeZoe, stages.getId(), true, true))
                .isInstanceOf(Introuvable.class);
    }

    /**
     * L'annuaire : seulement si la case est cochee, et seulement celui de son club.
     * Une nouvelle cle remplace l'ancienne aussitot.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lAnnuaireEtLaCle() throws Exception {
        SiteCodeService.Cle cle = sitesCodes.inscrire(olga, "Site du club");
        String id = cle.siteCode().getClientId();
        String annuaire = "/api/annuaire/organisations/" + slug + "/membres";

        mvc.perform(get(annuaire).with(httpBasic(id, cle.secret()))).andExpect(status().isNotFound());
        sitesCodes.regler(olga, cle.siteCode().getId(), "Site du club", null, null, true);
        mvc.perform(get(annuaire).with(httpBasic(id, cle.secret()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("max@code.test")));
        OrganisationService.Creation autre = organisations.creer("Club Voisin", "ugo@code.test", "Ugo",
                "admin@test.local");
        mvc.perform(get("/api/annuaire/organisations/" + autre.organisation().getSlug() + "/membres")
                        .with(httpBasic(id, cle.secret())))
                .andExpect(status().isNotFound());

        SiteCodeService.Cle nouvelle = sitesCodes.changerCle(olga, cle.siteCode().getId());
        mvc.perform(get(annuaire).with(httpBasic(id, cle.secret()))).andExpect(status().isUnauthorized());
        mvc.perform(get(annuaire).with(httpBasic(id, nouvelle.secret()))).andExpect(status().isOk());
        assertThat(nouvelle.toString()).doesNotContain(nouvelle.secret());
    }

    /**
     * La connexion des membres : un membre du club obtient un badge qui dit
     * son club et son role ; une personne d'un autre club n'obtient rien.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void seulsLesMembresDuClubSeConnectent() throws Exception {
        SiteCodeService.Cle cle = sitesCodes.inscrire(olga, "Espace membres");
        sitesCodes.regler(olga, cle.siteCode().getId(), "Espace membres", RETOUR, null, false);
        String id = cle.siteCode().getClientId();

        String code = code(id, new CompteConnecte(max.getUtilisateur()));
        String reponse = mvc.perform(echange(id, cle.secret(), code)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String badge = json.readTree(reponse).get("id_token").asText();
        JsonNode contenu = json.readTree(new String(Base64.getUrlDecoder().decode(badge.split("\\.")[1]),
                StandardCharsets.UTF_8));
        assertThat(contenu.get("organisation").asText()).isEqualTo(slug);
        assertThat(contenu.get("role").asText()).isEqualTo("MEMBRE");
        assertThat(contenu.get("email").asText()).isEqualTo("max@code.test");

        organisations.creer("Club Etranger", "eve@code.test", "Ève", "admin@test.local");
        CompteConnecte eve = new CompteConnecte(utilisateurs.findByEmail("eve@code.test").orElseThrow());
        mvc.perform(echange(id, cle.secret(), code(id, eve))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_grant"));
    }

    /**
     * Les pages d'administration : un simple membre n'y entre pas ; la cle
     * n'est remise qu'une fois, juste apres l'inscription.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesPagesSontReserveesAuxAdministrateurs() throws Exception {
        CompteConnecte compteOlga = new CompteConnecte(olga.getUtilisateur());
        mvc.perform(get("/sites-codes").with(user(new CompteConnecte(max.getUtilisateur()))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/sites-codes").with(csrf()).with(user(compteOlga)).param("nom", "Site du club"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("cleSecrete"));
        Long id = sitesCodes.liste(olga).get(0).getId();
        mvc.perform(get("/sites-codes/" + id).with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Pour le développeur du site")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Copiez-la maintenant"))));
        mvc.perform(get("/").with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Sites codés")));
    }

    /**
     * Demande un code de connexion pour une personne deja connectee a l'ERP
     * (les parametres dans l'adresse, comme un vrai navigateur).
     *
     * @param clientId l'identifiant du site
     * @param personne la personne connectee
     * @return le code renvoye au site
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    private String code(String clientId, CompteConnecte personne) throws Exception {
        String adresse = "/oauth2/authorize?response_type=code&client_id=" + clientId
                + "&scope=" + URLEncoder.encode("openid email profile", StandardCharsets.UTF_8).replace("+", "%20")
                + "&state=etat&redirect_uri=" + URLEncoder.encode(RETOUR, StandardCharsets.UTF_8);
        String redirection = mvc.perform(get(URI.create(adresse)).with(user(personne)))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        return UriComponentsBuilder.fromUriString(redirection).build().getQueryParams().getFirst("code");
    }

    /**
     * La requete par laquelle le site echange le code contre les jetons.
     *
     * @param clientId l'identifiant du site
     * @param secret   sa cle secrete
     * @param code     le code recu
     * @return la requete POST /oauth2/token
     */
    private static org.springframework.test.web.servlet.RequestBuilder echange(String clientId, String secret,
                                                                                String code) {
        return post("/oauth2/token").with(httpBasic(clientId, secret))
                .param("grant_type", "authorization_code")
                .param("code", code)
                .param("redirect_uri", RETOUR);
    }
}
