package fr.erpmaison;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioAccesDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.NiveauAcces;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.erreur.AccesRefuse;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.OrganisationService;
import fr.erpmaison.service.StudioService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Les droits par app du Studio : un club cree l'app « Cotisations », cachee
 * aux membres, et l'ouvre a Tom, le tresorier (simple membre).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccesStudioTest {

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private StudioService studio;
    @Autowired private AccesStudioService acces;
    @Autowired private StudioChampDepot champs;
    @Autowired private StudioAccesDepot accesEnBase;
    @Autowired private EntityManager memoireJpa;

    private Membre proprietaire;
    private Membre tom;
    private Membre lea;
    private StudioApp cotisations;
    private StudioChamp nom;

    /**
     * Prepare un club : Olga (proprietaire), Tom et Lea (simples membres), et
     * l'app « Cotisations » avec un champ « Nom ».
     */
    @BeforeEach
    void unClubEtSesCotisations() {
        OrganisationService.Creation club = organisations.creer("Club Droits", "olga@droits.test", "Olga",
                "admin@test.local");
        proprietaire = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@droits.test").orElseThrow()).orElseThrow();
        tom = membres.ajouter(proprietaire, "tom@droits.test", "Tom", RoleOrganisation.MEMBRE).membre();
        lea = membres.ajouter(proprietaire, "lea@droits.test", "Léa", RoleOrganisation.MEMBRE).membre();
        cotisations = studio.creerApp(proprietaire, "Cotisations", null, null);
        studio.ajouterChamp(proprietaire, cotisations.getId(), "Nom", TypeChamp.TEXTE, true, null, null);
        nom = champs.findByAppOrderByOrdreAscIdAsc(cotisations).get(0);
    }

    /** Sans reglage, rien ne change par rapport a avant : tout membre modifie. */
    @Test
    void parDefautToutLeMondeModifie() {
        assertThat(cotisations.getAccesMembres()).isEqualTo(NiveauAcces.MODIFIER);
        assertThat(acces.niveau(lea, cotisations)).isEqualTo(NiveauAcces.MODIFIER);
        assertThat(acces.pourModifier(lea, cotisations.getId())).isNotNull();
    }

    /**
     * App cachee aux membres et ouverte au seul tresorier : Lea ne la voit
     * pas (introuvable), Tom la modifie, Olga (proprietaire) aussi.
     */
    @Test
    void uneAppCacheeOuverteAuTresorier() {
        acces.changerNiveauGeneral(proprietaire, cotisations.getId(), NiveauAcces.AUCUN);
        acces.changerAccesParticulier(proprietaire, cotisations.getId(), tom.getId(), NiveauAcces.MODIFIER);

        assertThat(acces.numerosVisibles(lea)).doesNotContain(cotisations.getId());
        assertThatThrownBy(() -> acces.pourVoir(lea, cotisations.getId())).isInstanceOf(Introuvable.class);

        assertThat(acces.visibles(tom)).contains(new AccesStudioService.AppVisible(cotisations, NiveauAcces.MODIFIER));
        assertThat(acces.pourModifier(tom, cotisations.getId())).isNotNull();
        assertThat(acces.niveau(proprietaire, cotisations)).isEqualTo(NiveauAcces.MODIFIER);

        // Retirer l'acces particulier de Tom : il suit de nouveau le reglage general.
        acces.changerAccesParticulier(proprietaire, cotisations.getId(), tom.getId(), null);
        assertThat(acces.niveau(tom, cotisations)).isEqualTo(NiveauAcces.AUCUN);
    }

    /** En consultation, on voit mais on ne modifie pas. */
    @Test
    void enConsultationOnNeModifiePas() {
        acces.changerNiveauGeneral(proprietaire, cotisations.getId(), NiveauAcces.VOIR);

        assertThat(acces.pourVoir(lea, cotisations.getId())).isNotNull();
        assertThatThrownBy(() -> acces.pourModifier(lea, cotisations.getId())).isInstanceOf(AccesRefuse.class);
    }

    /**
     * Un acces particulier ne donne que plus ; et un administrateur n'en a
     * pas besoin (il a deja tout).
     */
    @Test
    void lesAccesParticuliersOntDesLimites() {
        acces.changerNiveauGeneral(proprietaire, cotisations.getId(), NiveauAcces.MODIFIER);
        acces.changerAccesParticulier(proprietaire, cotisations.getId(), lea.getId(), NiveauAcces.VOIR);
        // Le reglage general (modifier) reste le plus fort : Lea modifie toujours.
        assertThat(acces.niveau(lea, cotisations)).isEqualTo(NiveauAcces.MODIFIER);

        assertThatThrownBy(() -> acces.changerAccesParticulier(proprietaire, cotisations.getId(), lea.getId(),
                NiveauAcces.AUCUN)).isInstanceOf(ErreurMetier.class);
        assertThatThrownBy(() -> acces.changerAccesParticulier(proprietaire, cotisations.getId(),
                proprietaire.getId(), NiveauAcces.VOIR)).isInstanceOf(ErreurMetier.class);
    }

    /**
     * Un champ « lien » vers une app cachee ne revele rien : la liste affiche
     * « (app cachée) », le formulaire ne propose aucune fiche, et
     * l'enregistrement garde la valeur existante meme si on en envoie une autre.
     */
    @Test
    void unLienVersUneAppCacheeNeRevelePasSesFiches() {
        Long dupont = studio.enregistrer(proprietaire, cotisations, null, Map.of("c" + nom.getId(), "Famille Dupont"));
        Long autre = studio.enregistrer(proprietaire, cotisations, null, Map.of("c" + nom.getId(), "Famille Martin"));
        StudioApp stages = studio.creerApp(proprietaire, "Stages", null, null);
        studio.ajouterChamp(proprietaire, stages.getId(), "Stage", TypeChamp.TEXTE, true, null, null);
        studio.ajouterChamp(proprietaire, stages.getId(), "Payé par", TypeChamp.LIEN, false, null, cotisations.getId());
        List<StudioChamp> champsStage = champs.findByAppOrderByOrdreAscIdAsc(stages);
        StudioChamp stage = champsStage.get(0);
        StudioChamp payePar = champsStage.get(1);
        Long ete = studio.enregistrer(proprietaire, stages, null,
                Map.of("c" + stage.getId(), "Stage d'été", "c" + payePar.getId(), dupont.toString()));
        acces.changerNiveauGeneral(proprietaire, cotisations.getId(), NiveauAcces.AUCUN);

        StudioService.Cellule casePayePar = studio.liste(lea, stages, "").lignes().get(0).cellules().get(1);
        assertThat(casePayePar.texte()).isEqualTo("(app cachée)");
        assertThat(casePayePar.lien()).isNull();
        assertThat(studio.liste(lea, stages, "Dupont").lignes()).isEmpty();

        StudioService.ChampSaisi champCache = studio.formulaire(lea, stages, ete).get(1);
        assertThat(champCache.cache()).isTrue();
        assertThat(champCache.options()).isEmpty();

        // Lea envoie quand meme une autre fiche : la valeur ne change pas.
        studio.enregistrer(lea, stages, ete,
                Map.of("c" + stage.getId(), "Stage d'été", "c" + payePar.getId(), autre.toString()));
        assertThat(studio.formulaire(proprietaire, stages, ete).get(1).valeur()).isEqualTo(dupont.toString());
    }

    /** Retirer Tom de l'organisation efface aussi son acces particulier (on delete cascade). */
    @Test
    void retirerUnMembreEffaceSesAcces() {
        acces.changerAccesParticulier(proprietaire, cotisations.getId(), tom.getId(), NiveauAcces.MODIFIER);
        memoireJpa.flush();
        memoireJpa.clear();

        membres.retirer(membresEnBase.findById(proprietaire.getId()).orElseThrow(), tom.getId());
        memoireJpa.flush();
        memoireJpa.clear();

        assertThat(accesEnBase.findAll()).noneMatch(a -> a.getMembre().getId().equals(tom.getId()));
    }

    /**
     * Les pages : Lea ne trouve pas l'app cachee ; en consultation, elle voit
     * la fiche grisee, sans bouton, et le serveur refuse ses envois ; seuls
     * les administrateurs ouvrent la page « Qui a acces ».
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesPages() throws Exception {
        CompteConnecte compteLea = new CompteConnecte(lea.getUtilisateur());
        CompteConnecte compteOlga = new CompteConnecte(proprietaire.getUtilisateur());
        Long fiche = studio.enregistrer(proprietaire, cotisations, null, Map.of("c" + nom.getId(), "Famille Dupont"));
        String base = "/studio/apps/" + cotisations.getId();

        // Cachee : ni dans le Studio, ni a son adresse.
        mvc.perform(post(base + "/acces").with(csrf()).with(user(compteOlga)).param("niveau", "AUCUN"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/studio").with(user(compteLea))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Cotisations"))));
        mvc.perform(get(base).with(user(compteLea))).andExpect(status().isNotFound());

        // En consultation : la fiche s'affiche grisee, sans « Enregistrer ».
        mvc.perform(post(base + "/acces").with(csrf()).with(user(compteOlga)).param("niveau", "VOIR"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get(base).with(user(compteLea))).andExpect(status().isOk())
                .andExpect(content().string(containsString("pas les modifier")))
                .andExpect(content().string(not(containsString("Nouvelle fiche"))));
        mvc.perform(get(base + "/fiches/" + fiche).with(user(compteLea))).andExpect(status().isOk())
                .andExpect(content().string(containsString("disabled=\"disabled\"")))
                .andExpect(content().string(not(containsString("Enregistrer"))));
        mvc.perform(post(base + "/fiches/" + fiche).with(csrf()).with(user(compteLea))
                        .param("c" + nom.getId(), "Pirate"))
                .andExpect(status().isForbidden());
        mvc.perform(get(base + "/fiches/nouvelle").with(user(compteLea))).andExpect(status().isForbidden());

        // L'acces particulier, par la page : Lea recoit « modifier ».
        mvc.perform(post(base + "/acces/" + lea.getId()).with(csrf()).with(user(compteOlga))
                        .param("niveau", "MODIFIER"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get(base + "/fiches/" + fiche).with(user(compteLea))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Enregistrer")));

        // « Reglage general » (valeur vide) retire l'acces particulier.
        mvc.perform(post(base + "/acces/" + lea.getId()).with(csrf()).with(user(compteOlga)).param("niveau", ""))
                .andExpect(status().is3xxRedirection());
        assertThat(acces.niveau(lea, cotisations)).isEqualTo(NiveauAcces.VOIR);

        // La page « Qui a acces » et ses envois : les administrateurs seulement.
        mvc.perform(get(base + "/acces").with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tom")));
        mvc.perform(get(base + "/acces").with(user(compteLea))).andExpect(status().isForbidden());
        mvc.perform(post(base + "/acces").with(csrf()).with(user(compteLea)).param("niveau", "MODIFIER"))
                .andExpect(status().isForbidden());
        mvc.perform(post(base + "/acces/" + lea.getId()).with(csrf()).with(user(compteLea))
                        .param("niveau", "MODIFIER"))
                .andExpect(status().isForbidden());

        // Une valeur inconnue : 400. Un membre d'une autre organisation : introuvable.
        mvc.perform(post(base + "/acces").with(csrf()).with(user(compteOlga)).param("niveau", "XYZ"))
                .andExpect(status().isBadRequest());
        OrganisationService.Creation autreClub = organisations.creer("Autre club", "zoe@droits.test", "Zoé",
                "admin@test.local");
        Membre zoe = membresEnBase.findByOrganisationAndUtilisateur(autreClub.organisation(),
                utilisateurs.findByEmail("zoe@droits.test").orElseThrow()).orElseThrow();
        mvc.perform(post(base + "/acces/" + zoe.getId()).with(csrf()).with(user(compteOlga))
                        .param("niveau", "VOIR"))
                .andExpect(status().isNotFound());
    }
}
