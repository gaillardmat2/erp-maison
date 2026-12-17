package fr.erpmaison;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.OrganisationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La connexion unique (etape 3), vue comme Presences la verra :
 * <ul>
 *   <li>l'ERP publie sa configuration OpenID Connect ;</li>
 *   <li>une personne non connectee passe par la page de connexion de l'ERP ;</li>
 *   <li>une personne connectee recoit un code, renvoye a l'adresse de Presences ;</li>
 *   <li>le code s'echange contre un badge qui contient l'adresse e-mail ;</li>
 *   <li>un autre site ne peut pas se faire envoyer de code.</li>
 * </ul>
 */
@SpringBootTest(properties = {
        "erp.adresse-publique=https://erp.test",
        "erp.presences.adresse=https://presences.test",
        "erp.presences.secret=secret-de-test"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConnexionUniqueTest {

    private static final String RETOUR = "https://presences.test/login/oauth2/code/erp";

    @Autowired private MockMvc mvc;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private ObjectMapper json;
    @Autowired private OrganisationService organisations;

    /**
     * L'adresse /.well-known/openid-configuration decrit l'ERP aux apps, avec la bonne adresse.
     *
     * @throws Exception si MockMvc echoue a executer la requete
     */
    @Test
    void laConfigurationEstPubliee() throws Exception {
        mvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"issuer\":\"https://erp.test\"")));
    }

    /**
     * Sans etre connecte a l'ERP, on est envoye sur sa page de connexion.
     *
     * @throws Exception si MockMvc echoue a executer la requete
     */
    @Test
    void sansConnexionOnPasseParLaPageDeConnexion() throws Exception {
        mvc.perform(demandeDeCode(RETOUR).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/connexion"));
    }

    /**
     * Une personne connectee est renvoyee vers Presences avec un code, puis le code donne son badge.
     *
     * @throws Exception si MockMvc echoue a executer une requete, ou si la reponse n'est pas du JSON
     */
    @Test
    void leCodeSEchangeContreUnBadgeAvecLAdresseEmail() throws Exception {
        JsonNode contenu = badgePour(admin());
        assertThat(contenu.get("email").asText()).isEqualTo("admin@test.local");
        assertThat(contenu.get("email_verified").asBoolean()).isTrue();
        assertThat(contenu.get("iss").asText()).isEqualTo("https://erp.test");
    }

    /**
     * Une adresse jamais prouvee (invitation non partie par e-mail : son lien a
     * ete montre a l'administrateur) est marquee « non verifiee » dans le badge.
     * Presences refuse alors la connexion.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void uneAdresseNonProuveeEstSignaleeDansLeBadge() throws Exception {
        // Noms uniques : cette classe de test n'annule pas ses ecritures en base.
        String suffixe = Long.toString(System.nanoTime());
        String email = "sam-" + suffixe + "@test.local";
        organisations.creer("Club SSO " + suffixe, email, "Sam", "admin@test.local");
        Utilisateur sam = utilisateurs.findByEmail(email).orElseThrow();

        JsonNode contenu = badgePour(new CompteConnecte(sam));

        assertThat(contenu.get("email").asText()).isEqualTo(email);
        assertThat(contenu.get("email_verified").asBoolean()).isFalse();
    }

    /**
     * Fait tout le parcours (code, puis echange du code) pour une personne
     * deja connectee a l'ERP, et lit le contenu du badge obtenu.
     *
     * @param personne la personne connectee a l'ERP
     * @return le contenu du badge d'identite (les « claims » du jeton)
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    private JsonNode badgePour(CompteConnecte personne) throws Exception {
        String redirection = mvc.perform(demandeDeCode(RETOUR).with(user(personne)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern(RETOUR + "?code=*"))
                .andReturn().getResponse().getRedirectedUrl();
        String code = UriComponentsBuilder.fromUriString(redirection).build().getQueryParams().getFirst("code");

        String reponse = mvc.perform(post("/oauth2/token")
                        .with(httpBasic("presences", "secret-de-test"))
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", RETOUR))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Un jeton JWT, c'est trois morceaux separes par des points ; le deuxieme est le contenu.
        String badge = json.readTree(reponse).get("id_token").asText();
        return json.readTree(new String(
                Base64.getUrlDecoder().decode(badge.split("\\.")[1]), StandardCharsets.UTF_8));
    }

    /**
     * Un site qui n'est pas Presences ne peut pas se faire envoyer le code d'une personne.
     *
     * @throws Exception si MockMvc echoue a executer la requete
     */
    @Test
    void uneAdresseDeRetourInconnueEstRefusee() throws Exception {
        mvc.perform(demandeDeCode("https://pirate.test/vol").with(user(admin())))
                .andExpect(status().isBadRequest());
    }

    /**
     * Un mauvais secret ne permet pas d'obtenir de badge.
     *
     * @throws Exception si MockMvc echoue a executer la requete
     */
    @Test
    void unMauvaisSecretEstRefuse() throws Exception {
        mvc.perform(post("/oauth2/token")
                        .with(httpBasic("presences", "pas-le-bon"))
                        .param("grant_type", "authorization_code")
                        .param("code", "nimporte-quoi")
                        .param("redirect_uri", RETOUR))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Apres une deconnexion de Presences : sans session ERP, retour direct a
     * Presences ; avec une session ERP, la page propose de la fermer aussi.
     * Une app inconnue ne peut pas servir a renvoyer ailleurs.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void laFinDeSessionRenvoieSeulementVersPresences() throws Exception {
        mvc.perform(get("/fin-de-session").param("app", "presences"))
                .andExpect(redirectedUrl("https://presences.test/login?deconnecte"));
        mvc.perform(get("/fin-de-session").param("app", "presences").with(user(admin())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Se déconnecter aussi de l'ERP")));
        mvc.perform(get("/fin-de-session").param("app", "pirate"))
                .andExpect(redirectedUrl("/connexion"));
        // « Se deconnecter aussi de l'ERP » ramene a Presences ; une app inconnue, a l'ERP.
        mvc.perform(post("/deconnexion").with(csrf()).with(user(admin())).param("app", "presences"))
                .andExpect(redirectedUrl("https://presences.test/login?deconnecte"));
        mvc.perform(post("/deconnexion").with(csrf()).with(user(admin())).param("app", "pirate"))
                .andExpect(redirectedUrl("/connexion?sortie"));
    }

    /**
     * La demande de code que Presences fait ouvrir au navigateur.
     *
     * <p>Les parametres doivent etre DANS l'adresse (?response_type=code&amp;...),
     * comme dans un vrai navigateur : le serveur d'autorisation de Spring les lit
     * la, et pas ailleurs. Passes a part avec .param(), ils sont invisibles pour
     * lui (« invalid_request : response_type »). L'adresse est donc fabriquee
     * deja encodee, puis donnee a MockMvc sous forme d'URI, qu'il ne re-encode pas.</p>
     *
     * @param retour l'adresse ou l'ERP doit renvoyer la personne
     * @return la requete GET /oauth2/authorize, prete a etre envoyee
     */
    private static MockHttpServletRequestBuilder demandeDeCode(String retour) {
        String adresse = "/oauth2/authorize?response_type=code&client_id=presences"
                + "&scope=" + URLEncoder.encode("openid email profile", StandardCharsets.UTF_8).replace("+", "%20")
                + "&state=etat-de-test"
                + "&redirect_uri=" + URLEncoder.encode(retour, StandardCharsets.UTF_8);
        return get(URI.create(adresse));
    }

    /**
     * Le super-administrateur cree au demarrage des tests (application-test.yml).
     *
     * @return la personne connectee, telle que Spring Security la voit
     */
    private CompteConnecte admin() {
        return new CompteConnecte(utilisateurs.findByEmail("admin@test.local").orElseThrow());
    }
}
