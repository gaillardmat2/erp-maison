package fr.erpmaison;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.NiveauAcces;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SiteImage;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeBloc;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.erreur.AccesRefuse;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.BlocsService;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.OrganisationService;
import fr.erpmaison.service.SiteService;
import fr.erpmaison.service.StudioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Le site web d'un club (etape 6) : Olga (proprietaire) cree le site, le
 * remplit de blocs et le publie ; un visiteur sans compte le voit et envoie
 * le formulaire « Cours d'essai », qui devient une fiche du Studio.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SiteTest {

    /** Les premiers octets d'une vraie image PNG (sa « signature »), suivis de quelques octets. */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private SiteService sites;
    @Autowired private BlocsService blocs;
    @Autowired private StudioService studio;
    @Autowired private StudioChampDepot champs;
    @Autowired private StudioFicheDepot fiches;
    @Autowired private AccesStudioService acces;

    private Membre olga;
    private Membre max;
    private String slug;

    /** Prepare un club « Club Site » : Olga (proprietaire) et Max (simple membre). */
    @BeforeEach
    void unClub() {
        OrganisationService.Creation club = organisations.creer("Club Site", "olga@site.test", "Olga",
                "admin@test.local");
        slug = club.organisation().getSlug();
        olga = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@site.test").orElseThrow()).orElseThrow();
        max = membres.ajouter(olga, "max@site.test", "Max", RoleOrganisation.MEMBRE).membre();
    }

    /** Le site est cree au premier passage d'un administrateur, avec une page d'accueil. */
    @Test
    void leSiteEstCreeAvecSaPageDAccueil() {
        Site site = sites.ouvrir(olga);
        assertThat(site.isPublie()).isFalse();
        List<SitePage> pages = sites.pagesDe(site);
        assertThat(pages).extracting(SitePage::getChemin).containsExactly("accueil");
        assertThat(blocs.blocs(pages.get(0))).extracting(BlocsService.Bloc::type)
                .containsExactly(TypeBloc.TITRE, TypeBloc.TEXTE);
    }

    /** Un simple membre ne modifie pas le site, sauf s'il est choisi comme editeur. */
    @Test
    void lesEditeursChoisis() {
        assertThatThrownBy(() -> sites.ouvrir(max)).isInstanceOf(AccesRefuse.class);
        sites.ouvrir(olga);
        sites.choisirEditeur(olga, max.getId(), true);
        assertThat(sites.peutModifier(max)).isTrue();
        assertThat(sites.ajouterPage(max, "Nos horaires").getChemin()).isEqualTo("nos-horaires");
        // Un editeur choisi ne publie pas le site.
        assertThatThrownBy(() -> sites.publier(max, true)).isInstanceOf(AccesRefuse.class);
        sites.choisirEditeur(olga, max.getId(), false);
        assertThat(sites.peutModifier(max)).isFalse();
    }

    /** Deux pages au meme titre ont deux adresses ; les adresses reservees sont evitees. */
    @Test
    void lesAdressesDesPages() {
        sites.ouvrir(olga);
        assertThat(sites.ajouterPage(olga, "Stages").getChemin()).isEqualTo("stages");
        assertThat(sites.ajouterPage(olga, "Stages").getChemin()).isEqualTo("stages-2");
        assertThat(sites.ajouterPage(olga, "Images").getChemin()).isEqualTo("page-images");
    }

    /**
     * Les regles des cases : obligatoire, adresse permise (jamais « javascript: »),
     * page du site, image de la galerie, nombre borne.
     */
    @Test
    void lesBlocsSontVerifies() {
        Site site = sites.ouvrir(olga);
        Long accueil = sites.pagesDe(site).get(0).getId();
        int bouton = blocs.ajouter(olga, accueil, TypeBloc.BOUTON);

        assertThatThrownBy(() -> blocs.modifier(olga, accueil, bouton,
                Map.of("texte", "Clique", "lien", "javascript:alert(1)")))
                .isInstanceOfSatisfying(BlocsService.BlocInvalide.class,
                        refus -> assertThat(refus.getErreurs()).containsKey("lien"));
        assertThatThrownBy(() -> blocs.modifier(olga, accueil, bouton, Map.of("lien", "accueil")))
                .isInstanceOfSatisfying(BlocsService.BlocInvalide.class,
                        refus -> assertThat(refus.getErreurs()).containsKey("texte"));
        blocs.modifier(olga, accueil, bouton, Map.of("texte", "Accueil", "lien", "/accueil"));
        blocs.modifier(olga, accueil, bouton, Map.of("texte", "Facebook", "lien", "https://facebook.com/club"));

        int image = blocs.ajouter(olga, accueil, TypeBloc.IMAGE);
        assertThatThrownBy(() -> blocs.modifier(olga, accueil, image, Map.of("image", "999999")))
                .isInstanceOf(BlocsService.BlocInvalide.class);
        SiteImage photo = sites.ajouterImage(olga, "dojo.png", PNG);
        blocs.modifier(olga, accueil, image, Map.of("image", photo.getId().toString()));

        int liste = blocs.ajouter(olga, accueil, TypeBloc.LISTE);
        assertThatThrownBy(() -> blocs.modifier(olga, accueil, liste, Map.of("app", "1", "nombre", "500")))
                .isInstanceOf(BlocsService.BlocInvalide.class);
    }

    /**
     * Un editeur choisi qui ne fait que consulter une app peut l'afficher en
     * liste, mais pas y faire arriver les envois d'un formulaire public.
     */
    @Test
    void unFormulaireExigeLeDroitDeModifierLApp() {
        StudioApp stages = studio.creerApp(olga, "Stages", null, null);
        studio.ajouterChamp(olga, stages.getId(), "Stage", TypeChamp.TEXTE, true, null, null);
        acces.changerNiveauGeneral(olga, stages.getId(), NiveauAcces.VOIR);
        Site site = sites.ouvrir(olga);
        sites.choisirEditeur(olga, max.getId(), true);
        Long accueil = sites.pagesDe(site).get(0).getId();

        int liste = blocs.ajouter(max, accueil, TypeBloc.LISTE);
        blocs.modifier(max, accueil, liste, Map.of("app", stages.getId().toString()));
        int formulaire = blocs.ajouter(max, accueil, TypeBloc.FORMULAIRE);
        assertThatThrownBy(() -> blocs.modifier(max, accueil, formulaire, Map.of("app", stages.getId().toString())))
                .isInstanceOfSatisfying(BlocsService.BlocInvalide.class,
                        refus -> assertThat(refus.getErreurs()).containsKey("app"));
    }

    /** Seules les vraies images sont acceptees : le contenu compte, pas le nom. */
    @Test
    void lesImagesSontVerifieesSurLeurContenu() {
        sites.ouvrir(olga);
        assertThatThrownBy(() -> sites.ajouterImage(olga, "faux.png", "<svg onload=alert(1)>".getBytes()))
                .isInstanceOf(ErreurMetier.class);
        assertThat(sites.ajouterImage(olga, "vrai.png", PNG).getTypeMime()).isEqualTo("image/png");
    }

    /**
     * Le parcours complet : un site non publie est introuvable pour un
     * visiteur (mais visible en apercu par Olga) ; une fois publie, le
     * visiteur voit la page, l'image, et envoie le formulaire, qui cree une fiche.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void unVisiteurVoitLeSiteEtEnvoieLeFormulaire() throws Exception {
        CompteConnecte compteOlga = new CompteConnecte(olga.getUtilisateur());
        StudioApp essais = studio.creerApp(olga, "Cours d'essai", null, null);
        studio.ajouterChamp(olga, essais.getId(), "Nom", TypeChamp.TEXTE, true, null, null);
        studio.ajouterChamp(olga, essais.getId(), "E-mail", TypeChamp.EMAIL, true, null, null);
        List<StudioChamp> champsEssai = champs.findByAppOrderByOrdreAscIdAsc(essais);
        String nom = "c" + champsEssai.get(0).getId();
        String email = "c" + champsEssai.get(1).getId();

        // Olga ouvre la gestion du site (il est cree), ajoute un formulaire et une image.
        mvc.perform(get("/site").with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Aperçu")));
        Site site = sites.ouvrir(olga);
        Long accueil = sites.pagesDe(site).get(0).getId();
        int formulaire = blocs.ajouter(olga, accueil, TypeBloc.FORMULAIRE);
        blocs.modifier(olga, accueil, formulaire, Map.of("app", essais.getId().toString(),
                "titre", "Réservez un cours d'essai", "merci", "À bientôt sur le tatami !"));
        mvc.perform(multipart("/site/images").file(new MockMultipartFile("fichier", "dojo.png", "image/png", PNG))
                        .with(csrf()).with(user(compteOlga)))
                .andExpect(status().is3xxRedirection());
        Long image = sites.galerie(site).get(0).getId();
        mvc.perform(get("/site/pages/" + accueil).with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ajouter un bloc")));

        // Pas encore publie : introuvable pour un visiteur, apercu pour Olga.
        mvc.perform(get("/s/" + slug)).andExpect(status().isNotFound());
        mvc.perform(get("/s/" + slug + "/images/" + image)).andExpect(status().isNotFound());
        mvc.perform(get("/s/" + slug).with(user(compteOlga))).andExpect(status().isOk())
                .andExpect(content().string(containsString("pas encore publié")));

        // Publie : le visiteur voit la page, son formulaire, et l'image.
        mvc.perform(post("/site/publication").with(csrf()).with(user(compteOlga)).param("publie", "true"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/s/" + slug)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bienvenue !")))
                .andExpect(content().string(containsString("Réservez un cours d")))
                .andExpect(content().string(not(containsString("pas encore publié"))));
        mvc.perform(get("/s/" + slug + "/images/" + image)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        // Un envoi incomplet revient avec le message sous le champ ; rien n'est enregistre.
        String envoi = "/s/" + slug + "/accueil/formulaire/" + formulaire;
        mvc.perform(post(envoi).with(csrf()).param(nom, "Léa").param(email, "pas-une-adresse"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Adresse e-mail invalide")));
        assertThat(fiches.countByApp(essais)).isZero();

        // Un robot remplit la case piege : on lui dit merci, sans rien enregistrer.
        mvc.perform(post(envoi).with(csrf()).param(nom, "Robot").param(email, "robot@spam.test")
                        .param("site_web", "http://spam.test"))
                .andExpect(status().is3xxRedirection());
        assertThat(fiches.countByApp(essais)).isZero();

        // Un vrai envoi : une fiche dans l'app « Cours d'essai », signee par le site.
        mvc.perform(post(envoi).with(csrf()).param(nom, "Léa").param(email, "lea@exemple.be"))
                .andExpect(status().is3xxRedirection());
        assertThat(fiches.countByApp(essais)).isEqualTo(1);
        assertThat(fiches.findByAppOrderByIdAsc(essais).get(0).getCreePar()).startsWith("site : ");

        // Une page qui n'existe pas, un club qui n'existe pas : introuvables.
        mvc.perform(get("/s/" + slug + "/n-existe-pas")).andExpect(status().isNotFound());
        mvc.perform(get("/s/club-inconnu")).andExpect(status().isNotFound());
    }

    /**
     * Les pages de gestion : un simple membre non choisi n'y entre pas, et un
     * editeur choisi n'ouvre pas la page des editeurs.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesPagesDeGestionSontProtegees() throws Exception {
        CompteConnecte compteMax = new CompteConnecte(max.getUtilisateur());
        sites.ouvrir(olga);
        mvc.perform(get("/site").with(user(compteMax))).andExpect(status().isForbidden());
        sites.choisirEditeur(olga, max.getId(), true);
        mvc.perform(get("/site").with(user(compteMax))).andExpect(status().isOk());
        mvc.perform(get("/site/editeurs").with(user(compteMax))).andExpect(status().isForbidden());
        mvc.perform(get("/").with(user(compteMax))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Site web")));
    }
}
