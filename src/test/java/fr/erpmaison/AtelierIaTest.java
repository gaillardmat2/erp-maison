package fr.erpmaison;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.erpmaison.depot.ConversationIaDepot;
import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioAppDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.ConversationIa;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.VueApp;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.ClientClaude;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.OrganisationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayDeque;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * L'Atelier IA (etape 8e), avec un FAUX Claude : il renvoie des reponses
 * ecrites d'avance (aucun appel a Internet, aucun frais). On verifie que les
 * outils demandes construisent bien le brouillon, qu'une demande fautive est
 * refusee sans rien modifier, que le brouillon reste cache aux membres, puis
 * la publication, les pannes et l'abandon.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AtelierIaTest {

    /**
     * Un faux Claude : il renvoie, dans l'ordre, les reponses preparees par le
     * test, et garde une copie de chaque demande recue pour les verifier.
     */
    static class FauxClaude implements ClientClaude {

        /** Les reponses a renvoyer (null : simuler une panne). */
        final Deque<JsonNode> reponses = new ArrayDeque<>();
        /** Les demandes recues, copiees au moment de l'envoi. */
        final List<JsonNode> demandes = new ArrayList<>();
        /** false pour simuler un serveur sans cle d'API. */
        boolean configure = true;

        /** @return true si le test n'a pas desactive l'IA */
        @Override
        public boolean estConfigure() {
            return configure;
        }

        /**
         * Garde la demande et renvoie la reponse suivante.
         *
         * @param demande la demande de l'Atelier
         * @param attente le temps d'attente permis (ignore ici : la reponse est immediate)
         * @return la reponse preparee
         * @throws ErreurMetier si le test a prepare une panne (reponse vide)
         */
        @Override
        public JsonNode envoyer(ObjectNode demande, Duration attente) {
            demandes.add(demande.deepCopy()); // copie : l'Atelier continue de modifier ses messages
            JsonNode reponse = reponses.poll();
            if (reponse == null || reponse.isMissingNode()) {
                throw new ErreurMetier("Claude est surchargé pour le moment. Réessayez dans un instant.");
            }
            return reponse;
        }
    }

    /** Remplace le vrai client de Claude par le faux, pour ce test seulement. */
    @TestConfiguration
    static class Remplacement {

        /** @return le faux Claude, prioritaire sur le vrai */
        @Bean
        @Primary
        FauxClaude fauxClaude() {
            return new FauxClaude();
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private FauxClaude claude;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private ConversationIaDepot conversations;
    @Autowired private StudioAppDepot apps;
    @Autowired private StudioChampDepot champs;
    @Autowired private StudioFicheDepot fiches;
    @Autowired private AccesStudioService acces;

    private Membre olga;
    private CompteConnecte compteOlga;
    private CompteConnecte compteMax;
    private CompteConnecte compteAda;

    /** Un club : Olga (proprietaire), Ada (administratrice), Max (membre). */
    @BeforeEach
    void unClub() {
        OrganisationService.Creation club = organisations.creer("Club IA", "olga@ia.test", "Olga",
                "admin@test.local");
        olga = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@ia.test").orElseThrow()).orElseThrow();
        Membre max = membres.ajouter(olga, "max@ia.test", "Max", RoleOrganisation.MEMBRE).membre();
        Membre ada = membres.ajouter(olga, "ada@ia.test", "Ada", RoleOrganisation.ADMIN).membre();
        compteOlga = new CompteConnecte(olga.getUtilisateur());
        compteMax = new CompteConnecte(max.getUtilisateur());
        compteAda = new CompteConnecte(ada.getUtilisateur());
        claude.reponses.clear();
        claude.demandes.clear();
        claude.configure = true;
    }

    /** Le faux Claude est partage entre les tests : on le remet en etat apres chacun. */
    @AfterEach
    void remettre() {
        claude.configure = true;
    }

    /**
     * Une reponse de Claude, ecrite en JSON lisible (apostrophes a la place des guillemets).
     *
     * @param texte la reponse, avec ' a la place de "
     * @return la reponse en JSON
     * @throws Exception si le JSON est mal ecrit
     */
    private JsonNode reponse(String texte) throws Exception {
        return json.readTree(texte.replace('\'', '"'));
    }

    /**
     * Commence une conversation (comme le formulaire de l'accueil de l'Atelier).
     *
     * @param compte  qui la commence
     * @param demande la premiere demande
     * @return la conversation creee
     * @throws Exception si MockMvc ne peut pas envoyer la requete
     */
    private ConversationIa commencer(CompteConnecte compte, String demande) throws Exception {
        mvc.perform(post("/atelier").with(csrf()).with(user(compte)).param("demande", demande))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/atelier/*"));
        return conversations.findAll().stream().filter(c -> c.getTitre().equals(demande)).findFirst().orElseThrow();
    }

    /**
     * Envoie un message dans une conversation (comme atelier.js).
     *
     * @param compte qui l'envoie
     * @param id     le numero de la conversation
     * @param texte  le message
     * @return la requete, pour verifier la reponse
     * @throws Exception si MockMvc ne peut pas envoyer la requete
     */
    private ResultActions envoyer(CompteConnecte compte, Long id, String texte)
            throws Exception {
        return mvc.perform(post("/atelier/" + id + "/messages").with(csrf()).with(user(compte))
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("texte", texte))));
    }

    /**
     * Le parcours complet : Claude cree l'app, ses champs, sa vue et ses
     * fiches ; une fiche fautive est refusee (et Claude corrige) ; le brouillon
     * est cache a Max ; Olga publie ; la conversation est alors terminee.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void construirePuisPublier() throws Exception {
        claude.reponses.add(reponse("""
                {'stop_reason':'tool_use','content':[
                  {'type':'text','text':'Je prépare votre app.'},
                  {'type':'tool_use','id':'o1','name':'nommer_app','input':{'nom':'Stages','couleur':'vert'}},
                  {'type':'tool_use','id':'o2','name':'definir_champs','input':{'champs':[
                    {'nom':'Nom','type':'TEXTE','obligatoire':true},
                    {'nom':'Date','type':'DATE'},
                    {'nom':'Places','type':'NOMBRE'}]}}]}"""));
        claude.reponses.add(reponse("""
                {'stop_reason':'tool_use','content':[
                  {'type':'tool_use','id':'o3','name':'choisir_vue','input':{'vue':'CALENDRIER'}},
                  {'type':'tool_use','id':'o4','name':'ajouter_fiches','input':{'fiches':[
                    {'Nom':'Stage judo','Date':'2026-07-14','Places':'12'},
                    {'Nom':'Stage karaté','Date':'pas une date'}]}}]}"""));
        claude.reponses.add(reponse("""
                {'stop_reason':'tool_use','content':[
                  {'type':'tool_use','id':'o5','name':'ajouter_fiches','input':{'fiches':[
                    {'Nom':'Stage judo','Date':'2026-07-14','Places':'12'}]}}]}"""));
        claude.reponses.add(reponse("""
                {'stop_reason':'end_turn','content':[{'type':'text','text':'Voilà votre app des stages.'}]}"""));

        ConversationIa conversation = commencer(compteOlga, "Les stages d'été");
        envoyer(compteOlga, conversation.getId(), "Les stages d'été")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.terminee").value(false))
                .andExpect(jsonPath("$.bulles[0].auteur").value("moi"))
                .andExpect(jsonPath("$.bulles[2].texte").value("App nommée « Stages »"))
                // jsonPath lit la reponse en UTF-8 (content().string la lirait mal : accents abimes).
                .andExpect(jsonPath("$.bulles[*].texte").value(hasItem("Voilà votre app des stages.")));

        StudioApp app = conversations.findById(conversation.getId()).orElseThrow().getApp();
        assertThat(app.isBrouillon()).isTrue();
        assertThat(app.getVue()).isEqualTo(VueApp.CALENDRIER);
        assertThat(champs.findByAppOrderByOrdreAscIdAsc(app)).hasSize(3);
        // La fiche fautive a ete refusee avec son message, et la premiere demande d'ajout n'a RIEN ajoute.
        assertThat(fiches.countByApp(app)).isEqualTo(1);
        JsonNode resultats = claude.demandes.get(2).path("messages");
        JsonNode refus = resultats.get(resultats.size() - 1).path("content").get(1);
        assertThat(refus.path("is_error").asBoolean()).isTrue();
        assertThat(refus.path("content").asText()).contains("Fiche n°2").contains("Date invalide");
        // Les consignes donnent a Claude l'etat du brouillon.
        assertThat(claude.demandes.get(3).path("system").get(0).path("text").asText()).contains("« Stages »");

        // Le brouillon : visible dans l'apercu pour Olga, cache a Max, absent des listes.
        mvc.perform(get("/studio/apps/" + app.getId()).with(user(compteOlga)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Brouillon de l'Atelier IA")));
        mvc.perform(get("/studio/apps/" + app.getId()).with(user(compteMax))).andExpect(status().isNotFound());
        assertThat(acces.visibles(olga)).noneMatch(v -> v.app().getId().equals(app.getId()));
        // L'Atelier est reserve aux administrateurs, et chacun ne voit que ses conversations.
        mvc.perform(get("/atelier").with(user(compteMax))).andExpect(status().isForbidden());
        mvc.perform(get("/atelier/" + conversation.getId()).with(user(compteAda))).andExpect(status().isNotFound());

        mvc.perform(post("/atelier/" + conversation.getId() + "/publication").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/studio/apps/" + app.getId()));
        assertThat(apps.findById(app.getId()).orElseThrow().isBrouillon()).isFalse();
        assertThat(acces.visibles(olga)).anyMatch(v -> v.app().getId().equals(app.getId()));
        envoyer(compteOlga, conversation.getId(), "Encore un changement")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("publiée")));
    }

    /**
     * Une panne de Claude : le message est garde, et le suivant s'y ajoute
     * (l'API veut que chacun parle a son tour). Puis l'abandon efface la
     * conversation et le brouillon.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void panneEtAbandon() throws Exception {
        ConversationIa conversation = commencer(compteOlga, "Le matériel prêté");
        claude.reponses.add(json.missingNode()); // panne au premier envoi
        envoyer(compteOlga, conversation.getId(), "Le matériel prêté")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("surchargé")));
        assertThat(conversations.findById(conversation.getId()).orElseThrow().getMessages())
                .contains("Le matériel prêté");

        claude.reponses.add(reponse("""
                {'stop_reason':'tool_use','content':[
                  {'type':'tool_use','id':'o1','name':'nommer_app','input':{'nom':'Prêts'}},
                  {'type':'tool_use','id':'o2','name':'choisir_vue','input':{'vue':'CALENDRIER'}}]}"""));
        claude.reponses.add(reponse("""
                {'stop_reason':'end_turn','content':[{'type':'text','text':'C\\u2019est noté.'}]}"""));
        envoyer(compteOlga, conversation.getId(), "Réessaie").andExpect(status().isOk());
        // Les deux messages de la personne sont dans le meme tour, et le calendrier sans date est refuse.
        JsonNode premier = claude.demandes.get(1).path("messages").get(0);
        assertThat(premier.path("content").asText()).contains("Le matériel prêté").contains("Réessaie");
        JsonNode resultats = claude.demandes.get(2).path("messages");
        assertThat(resultats.get(resultats.size() - 1).path("content").get(1).path("content").asText())
                .contains("champ DATE");

        StudioApp app = conversations.findById(conversation.getId()).orElseThrow().getApp();
        Long appId = app.getId();
        mvc.perform(post("/atelier/" + conversation.getId() + "/abandon").with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        assertThat(conversations.findById(conversation.getId())).isEmpty();
        assertThat(apps.findById(appId)).isEmpty();
    }

    /**
     * Sans cle d'API : l'Atelier explique comment l'activer, et refuse de commencer.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void sansCle() throws Exception {
        claude.configure = false;
        mvc.perform(get("/atelier").with(user(compteOlga)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ANTHROPIC_API_KEY")));
        mvc.perform(post("/atelier").with(csrf()).with(user(compteOlga)).param("demande", "Une app"))
                .andExpect(status().isBadRequest());
        assertThat(conversations.findAll()).noneMatch(c -> c.getTitre().equals("Une app"));
        assertThat(claude.demandes).isEmpty();
    }
}
