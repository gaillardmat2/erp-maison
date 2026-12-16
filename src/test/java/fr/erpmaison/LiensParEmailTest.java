package fr.erpmaison;

import fr.erpmaison.depot.JetonCompteDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.JetonCompte;
import fr.erpmaison.domaine.TypeJeton;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.service.JetonService;
import fr.erpmaison.service.OrganisationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Les liens envoyes par e-mail (etape 2) :
 * <ul>
 *   <li>un lien ne sert qu'une fois, et pas apres son expiration ;</li>
 *   <li>un nouveau lien rend le precedent inutilisable ;</li>
 *   <li>« Mot de passe oublie » ne revele pas si une adresse a un compte ;</li>
 *   <li>la reinitialisation change bien le mot de passe ;</li>
 *   <li>un mot de passe trop court est refuse, et le lien reste utilisable.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LiensParEmailTest {

    private static final String SOLIDE = "un-mot-de-passe-solide";

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private JetonService jetons;
    @Autowired private JetonCompteDepot jetonsEnBase;
    @Autowired private UtilisateurDepot utilisateurs;

    private Utilisateur clara;

    @BeforeEach
    void uneOrganisation() {
        organisations.creer("Club C", "clara@test.local", "Clara", "admin@test.local");
        clara = utilisateurs.findByEmail("clara@test.local").orElseThrow();
    }

    @Test
    void lesPagesSAffichentSansConnexion() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.INVITATION);
        mvc.perform(get("/invitation/" + jeton)).andExpect(status().isOk());
        mvc.perform(get("/mot-de-passe-oublie")).andExpect(status().isOk());
        mvc.perform(get("/reinitialisation/" + jetons.emettre(clara, TypeJeton.REINITIALISATION)))
                .andExpect(status().isOk());
    }

    @Test
    void unLienNeSertQuUneFois() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.INVITATION);
        choisir("/invitation/" + jeton).andExpect(status().is3xxRedirection());
        choisir("/invitation/" + jeton).andExpect(status().isGone());
        mvc.perform(get("/invitation/" + jeton)).andExpect(status().isGone());
    }

    @Test
    void unLienPerimeNeSertPlus() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.REINITIALISATION);
        JetonCompte enBase = jetonsEnBase.findFirstByUtilisateurAndTypeOrderByCreeLeDesc(clara,
                TypeJeton.REINITIALISATION).orElseThrow();
        enBase.setExpireLe(Instant.now().minusSeconds(1));
        mvc.perform(get("/reinitialisation/" + jeton)).andExpect(status().isGone());
    }

    @Test
    void unNouveauLienRendLAncienInutilisable() throws Exception {
        String ancien = jetons.emettre(clara, TypeJeton.INVITATION);
        String nouveau = jetons.emettre(clara, TypeJeton.INVITATION);
        mvc.perform(get("/invitation/" + ancien)).andExpect(status().isGone());
        mvc.perform(get("/invitation/" + nouveau)).andExpect(status().isOk());
    }

    @Test
    void motDePasseOublieRepondLaMemeChoseAvecOuSansCompte() throws Exception {
        mvc.perform(post("/mot-de-passe-oublie").with(csrf()).param("email", "clara@test.local"))
                .andExpect(redirectedUrl("/mot-de-passe-oublie?envoye"));
        mvc.perform(post("/mot-de-passe-oublie").with(csrf()).param("email", "personne@test.local"))
                .andExpect(redirectedUrl("/mot-de-passe-oublie?envoye"));
    }

    @Test
    void laReinitialisationChangeLeMotDePasse() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.REINITIALISATION);
        choisir("/reinitialisation/" + jeton).andExpect(redirectedUrl("/connexion?reinitialise"));
        mvc.perform(formLogin("/connexion").userParameter("email").passwordParam("motDePasse")
                        .user("clara@test.local").password(SOLIDE))
                .andExpect(authenticated());
        assertThat(clara.isMotDePasseProvisoire()).isFalse();
    }

    @Test
    void unMotDePasseTropCourtEstRefuseEtLeLienResteValable() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.INVITATION);
        mvc.perform(post("/invitation/" + jeton).with(csrf())
                        .param("motDePasse", "court").param("confirmation", "court"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/invitation/" + jeton)).andExpect(status().isOk());
        mvc.perform(formLogin("/connexion").userParameter("email").passwordParam("motDePasse")
                        .user("clara@test.local").password("court"))
                .andExpect(unauthenticated());
    }

    private org.springframework.test.web.servlet.ResultActions choisir(String adresse) throws Exception {
        return mvc.perform(post(adresse).with(csrf()).param("motDePasse", SOLIDE).param("confirmation", SOLIDE));
    }
}
