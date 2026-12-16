package fr.erpmaison;

import fr.erpmaison.depot.JetonCompteDepot;
import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.JetonCompte;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.TypeJeton;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.service.JetonService;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.OrganisationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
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

    /** Un mot de passe assez long pour etre accepte. */
    private static final String SOLIDE = "un-mot-de-passe-solide";

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private JetonService jetons;
    @Autowired private JetonCompteDepot jetonsEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;

    private Utilisateur clara;

    /**
     * Avant chaque test : cree le « Club C » et sa proprietaire Clara, qui n'a
     * pas encore de mot de passe a elle (compte en attente d'invitation).
     * {@code @Transactional} sur la classe annule tout a la fin de chaque test.
     */
    @BeforeEach
    void uneOrganisation() {
        organisations.creer("Club C", "clara@test.local", "Clara", "admin@test.local");
        clara = utilisateurs.findByEmail("clara@test.local").orElseThrow();
    }

    /** Verifie que les trois pages ouvertes depuis un e-mail s'affichent sans etre connecte. */
    @Test
    void lesPagesSAffichentSansConnexion() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.INVITATION);
        mvc.perform(get("/invitation/" + jeton)).andExpect(status().isOk());
        mvc.perform(get("/mot-de-passe-oublie")).andExpect(status().isOk());
        mvc.perform(get("/reinitialisation/" + jetons.emettre(clara, TypeJeton.REINITIALISATION)))
                .andExpect(status().isOk());
    }

    /**
     * Verifie qu'un lien d'invitation utilise une fois repond ensuite « 410 Gone »,
     * aussi bien pour l'envoi du formulaire que pour l'affichage de la page.
     */
    @Test
    void unLienNeSertQuUneFois() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.INVITATION);
        choisir("/invitation/" + jeton).andExpect(status().is3xxRedirection());
        choisir("/invitation/" + jeton).andExpect(status().isGone());
        mvc.perform(get("/invitation/" + jeton)).andExpect(status().isGone());
    }

    /** Verifie qu'un lien dont la date d'expiration est passee repond « 410 Gone ». */
    @Test
    void unLienPerimeNeSertPlus() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.REINITIALISATION);
        JetonCompte enBase = jetonsEnBase.findFirstByUtilisateurAndTypeOrderByCreeLeDesc(clara,
                TypeJeton.REINITIALISATION).orElseThrow();
        enBase.setExpireLe(Instant.now().minusSeconds(1));
        mvc.perform(get("/reinitialisation/" + jeton)).andExpect(status().isGone());
    }

    /** Verifie que seul le dernier lien d'invitation envoye fonctionne. */
    @Test
    void unNouveauLienRendLAncienInutilisable() throws Exception {
        String ancien = jetons.emettre(clara, TypeJeton.INVITATION);
        String nouveau = jetons.emettre(clara, TypeJeton.INVITATION);
        mvc.perform(get("/invitation/" + ancien)).andExpect(status().isGone());
        mvc.perform(get("/invitation/" + nouveau)).andExpect(status().isOk());
    }

    /**
     * Verifie que « Mot de passe oublie » renvoie la meme reponse pour une
     * adresse inscrite et pour une adresse inconnue.
     */
    @Test
    void motDePasseOublieRepondLaMemeChoseAvecOuSansCompte() throws Exception {
        mvc.perform(post("/mot-de-passe-oublie").with(csrf()).param("email", "clara@test.local"))
                .andExpect(redirectedUrl("/mot-de-passe-oublie?envoye"));
        mvc.perform(post("/mot-de-passe-oublie").with(csrf()).param("email", "personne@test.local"))
                .andExpect(redirectedUrl("/mot-de-passe-oublie?envoye"));
    }

    /**
     * Verifie qu'apres une reinitialisation, Clara se connecte avec son
     * nouveau mot de passe et n'a plus de mot de passe provisoire.
     */
    @Test
    void laReinitialisationChangeLeMotDePasse() throws Exception {
        String jeton = jetons.emettre(clara, TypeJeton.REINITIALISATION);
        choisir("/reinitialisation/" + jeton).andExpect(redirectedUrl("/connexion?reinitialise"));
        mvc.perform(formLogin("/connexion").userParameter("email").passwordParam("motDePasse")
                        .user("clara@test.local").password(SOLIDE))
                .andExpect(authenticated());
        assertThat(clara.isMotDePasseProvisoire()).isFalse();
    }

    /**
     * Verifie qu'un mot de passe trop court est refuse (400), que le lien
     * marche encore ensuite, et que ce mot de passe ne permet pas de se connecter.
     */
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

    /**
     * Envoie le formulaire de choix du mot de passe (avec le jeton CSRF que
     * Spring Security exige) en tapant deux fois {@link #SOLIDE}.
     *
     * @param adresse l'adresse du lien, par exemple « /invitation/abc »
     * @return le resultat de la requete, sur lequel le test fait ses verifications
     * @throws Exception si MockMvc echoue a executer la requete
     */
    private ResultActions choisir(String adresse) throws Exception {
        return mvc.perform(post(adresse).with(csrf()).param("motDePasse", SOLIDE).param("confirmation", SOLIDE));
    }

    /**
     * L'adresse n'est tenue pour verifiee que si le lien suivi etait
     * reellement parti par e-mail. C'est ce qui protege la connexion unique.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void seulUnLienPartiParEmailVerifieLAdresse() throws Exception {
        // Lien montre a l'administrateur (pas d'e-mail) : l'adresse reste non verifiee.
        String montre = jetons.emettre(clara, TypeJeton.INVITATION);
        choisir("/invitation/" + montre).andExpect(status().is3xxRedirection());
        assertThat(utilisateurs.findByEmail("clara@test.local").orElseThrow().isEmailVerifie()).isFalse();

        // Lien parti par e-mail : le suivre prouve l'adresse.
        String recu = jetons.emettre(clara, TypeJeton.REINITIALISATION);
        jetons.noterEnvoiParEmail(recu, TypeJeton.REINITIALISATION);
        choisir("/reinitialisation/" + recu).andExpect(status().is3xxRedirection());
        assertThat(utilisateurs.findByEmail("clara@test.local").orElseThrow().isEmailVerifie()).isTrue();
    }

    /**
     * Clara a ete invitee dans « Club C » mais n'a jamais suivi son lien. Si un
     * autre club l'ajoute, elle doit recevoir une nouvelle invitation : sans
     * elle, elle ne pourrait jamais se connecter.
     */
    @Test
    void unCompteJamaisActiveEstReinviteParUnAutreClub() {
        OrganisationService.Creation clubD = organisations.creer("Club D", "dora@test.local", "Dora", "admin@test.local");
        Utilisateur dora = utilisateurs.findByEmail("dora@test.local").orElseThrow();
        Membre proprietaireD = membresEnBase.findByOrganisationAndUtilisateur(clubD.organisation(), dora).orElseThrow();

        MembreService.Ajout ajout = membres.ajouter(proprietaireD, "clara@test.local", "Clara", RoleOrganisation.MEMBRE);

        assertThat(ajout.invitation()).isNotNull();
        assertThat(ajout.invitation().email()).isEqualTo("clara@test.local");
    }
}
