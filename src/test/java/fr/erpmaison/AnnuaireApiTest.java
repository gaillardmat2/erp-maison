package fr.erpmaison;

import fr.erpmaison.service.OrganisationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * L'annuaire (etape 4), vu comme Presences le lit : seule une app connue,
 * avec son secret, obtient la liste des membres d'une organisation.
 *
 * <p>Memes reglages que ConnexionUniqueTest : Spring reutilise alors le meme
 * demarrage pour les deux classes de test.</p>
 */
@SpringBootTest(properties = {
        "erp.adresse-publique=https://erp.test",
        "erp.presences.adresse=https://presences.test",
        "erp.presences.secret=secret-de-test"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnnuaireApiTest {

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;

    /**
     * Presences, avec son secret, lit les membres ; le JSON contient l'adresse e-mail.
     * Sans identifiants, avec un mauvais secret ou avec le compte d'une
     * personne : 401. Organisation inconnue : 404.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void seulePresencesAvecSonSecretLitLAnnuaire() throws Exception {
        // Noms uniques : cette classe de test n'annule pas ses ecritures en base.
        String suffixe = Long.toString(System.nanoTime());
        String email = "nora-" + suffixe + "@test.local";
        OrganisationService.Creation club = organisations.creer("Club Annuaire " + suffixe, email, "Nora Petit",
                "admin@test.local");
        String adresse = "/api/annuaire/organisations/" + club.organisation().getSlug() + "/membres";

        mvc.perform(get(adresse).with(httpBasic("presences", "secret-de-test")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"email\":\"" + email + "\"")))
                .andExpect(content().string(containsString("\"role\":\"PROPRIETAIRE\"")));
        mvc.perform(get(adresse))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(adresse).with(httpBasic("presences", "pas-le-bon")))
                .andExpect(status().isUnauthorized());
        // Une personne (le super-administrateur des tests) ne passe pas par l'API :
        // 401, et non 403, sinon /api dirait si son mot de passe est bon.
        mvc.perform(get(adresse).with(httpBasic("admin@test.local", "admin-du-test")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/annuaire/organisations/n-existe-pas/membres")
                        .with(httpBasic("presences", "secret-de-test")))
                .andExpect(status().isNotFound());
    }
}
