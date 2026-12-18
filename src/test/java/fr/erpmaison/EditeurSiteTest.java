package fr.erpmaison;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.SitePageDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SiteImage;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.domaine.TypeBloc;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.BlocsService;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.MiseEnPage;
import fr.erpmaison.service.OrganisationService;
import fr.erpmaison.service.SiteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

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
 * L'editeur visuel du site (etape 9a) : la mise en page en sections (colonnes
 * ou placement libre), les styles verifies un par un, les themes, et la
 * reprise des pages faites avant l'editeur.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EditeurSiteTest {

    /** Les premiers octets d'une vraie image PNG (sa « signature »), suivis de quelques octets. */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private SiteService sites;
    @Autowired private SitePageDepot pages;
    @Autowired private BlocsService blocs;

    private Membre olga;
    private CompteConnecte compteOlga;
    private CompteConnecte compteMax;
    private String slug;
    private SitePage accueil;

    /** Un club : Olga (proprietaire, son site est cree) et Max (simple membre). */
    @BeforeEach
    void unClub() {
        OrganisationService.Creation club = organisations.creer("Club Visuel", "olga@visuel.test", "Olga",
                "admin@test.local");
        slug = club.organisation().getSlug();
        olga = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@visuel.test").orElseThrow()).orElseThrow();
        Membre max = membres.ajouter(olga, "max@visuel.test", "Max", RoleOrganisation.MEMBRE).membre();
        compteOlga = new CompteConnecte(olga.getUtilisateur());
        compteMax = new CompteConnecte(max.getUtilisateur());
        Site site = sites.ouvrir(olga);
        accueil = sites.pagesDe(site).get(0);
    }

    /**
     * Envoie une mise en page, comme le fait l'editeur.
     *
     * @param compte     qui l'envoie
     * @param miseEnPage la mise en page (objets Java simples, ecrits en JSON)
     * @return la requete, pour verifier la reponse
     * @throws Exception si MockMvc ne peut pas envoyer la requete
     */
    private ResultActions envoyer(CompteConnecte compte, Object miseEnPage) throws Exception {
        return mvc.perform(post("/site/pages/" + accueil.getId() + "/contenu").with(csrf()).with(user(compte))
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(miseEnPage)));
    }

    /**
     * Un bloc, comme l'editeur l'envoie.
     *
     * @param id      son identifiant
     * @param type    sa sorte
     * @param valeurs ses cases
     * @param style   ses reglages
     * @param x       position (placement libre), en %
     * @param y       position (placement libre), en pixels
     * @return le bloc
     */
    private static Map<String, Object> bloc(String id, String type, Map<String, String> valeurs,
                                            Map<String, String> style, int x, int y) {
        return Map.of("id", id, "type", type, "valeurs", valeurs, "style", style, "x", x, "y", y, "l", 40);
    }

    /**
     * Une page faite avant l'editeur visuel (une simple liste de blocs) se lit
     * toujours : une section d'une colonne, avec les memes blocs.
     */
    @Test
    void lesAnciennesPagesSontReprises() {
        accueil.setBlocs("[{\"type\":\"TITRE\",\"texte\":\"Ancien titre\"},{\"type\":\"BOUTON\",\"texte\":\"Go\","
                + "\"lien\":\"accueil\"},{\"type\":\"DISPARU\"}]");
        pages.saveAndFlush(accueil);
        MiseEnPage lue = blocs.miseEnPage(accueil);
        assertThat(lue.sections()).hasSize(1);
        assertThat(lue.sections().get(0).mode()).isEqualTo(MiseEnPage.COLONNES);
        // La sorte inconnue (« DISPARU ») est ignoree, sans casser la page.
        assertThat(blocs.blocs(accueil)).extracting(BlocsService.Bloc::type)
                .containsExactly(TypeBloc.TITRE, TypeBloc.BOUTON);
        assertThat(blocs.blocs(accueil).get(0).valeur("texte")).isEqualTo("Ancien titre");
    }

    /**
     * L'editeur envoie deux sections (deux colonnes, puis placement libre) :
     * tout est enregistre, les reglages inconnus ou dangereux sont retires, une
     * case fautive est refusee avec son message, et le site public les affiche
     * avec leurs styles.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void laMiseEnPageEstVerifieePuisAffichee() throws Exception {
        SiteImage photo = sites.ajouterImage(olga, "dojo.png", PNG);
        Map<String, Object> colonnes = Map.of("id", "haut", "mode", "COLONNES", "hauteur", 0,
                "style", Map.of("fond", "image", "fondImage", photo.getId().toString(), "voile", "40",
                        "couleurTexte", "red;}body{display:none", "animation", "explose"),
                "colonnes", List.of(
                        Map.of("taille", 2, "elements", List.of(bloc("titre", "TITRE", Map.of("texte", "Les stages"),
                                Map.of("animation", "fondu", "taille", "xl", "ombre", "douce", "rayon", "999"), 0, 0))),
                        Map.of("taille", 1, "elements", List.of(bloc("bouton", "BOUTON",
                                Map.of("texte", "Piège", "lien", "javascript:alert(1)"), Map.of(), 0, 0)))),
                "elements", List.of());
        Map<String, Object> libre = Map.of("id", "bas", "mode", "LIBRE", "hauteur", 5000,
                "style", Map.of("fond", "degrade", "fondCouleur", "#ff0000", "fondCouleur2", "#0000ff"),
                "colonnes", List.of(),
                "elements", List.of(
                        bloc("texte2", "TEXTE", Map.of("texte", "En bas"), Map.of("survol", "souleve"), 50, 300),
                        bloc("texte1", "TEXTE", Map.of("texte", "En haut"), Map.of(), 10, 40)));
        envoyer(compteOlga, Map.of("sections", List.of(colonnes, libre)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.erreurs.bouton.lien").value(containsString("https://")));

        MiseEnPage lue = blocs.miseEnPage(pages.findById(accueil.getId()).orElseThrow());
        MiseEnPage.Section haut = lue.sections().get(0);
        // La couleur fautive et l'animation inconnue sont retirees ; l'image du site est gardee.
        assertThat(haut.style()).containsEntry("fondImage", photo.getId().toString())
                .doesNotContainKey("couleurTexte").doesNotContainKey("animation");
        // Le rayon trop grand est retire, le reste garde ; le lien fautif n'est pas enregistre.
        assertThat(haut.colonnes().get(0).elements().get(0).style()).containsEntry("animation", "fondu")
                .doesNotContainKey("rayon");
        assertThat(haut.colonnes().get(1).elements().get(0).valeurs()).doesNotContainKey("lien");
        // En placement libre : la hauteur est bornee, et les blocs ranges du haut vers le bas.
        MiseEnPage.Section bas = lue.sections().get(1);
        assertThat(bas.hauteur()).isEqualTo(2000);
        assertThat(bas.elements()).extracting(MiseEnPage.Element::id).containsExactly("texte1", "texte2");
        // L'ordre de lecture (les numeros des blocs) : colonnes, puis libre de haut en bas.
        assertThat(blocs.places(lue)).extracting(p -> p.element().id())
                .containsExactly("titre", "bouton", "texte1", "texte2");

        // Le site (aperçu pour Olga) : sections, grille des colonnes, styles, animations.
        mvc.perform(get("/s/" + slug).with(user(compteOlga)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Les stages")))
                .andExpect(content().string(containsString("anim-fondu")))
                .andExpect(content().string(containsString("--colonnes:2fr 1fr;")))
                .andExpect(content().string(containsString("mode-libre")))
                .andExpect(content().string(containsString("survol-souleve")))
                .andExpect(content().string(containsString("/images/" + photo.getId())))
                .andExpect(content().string(not(containsString("explose"))))
                .andExpect(content().string(not(containsString("display:none"))));
    }

    /**
     * Les themes : un modele pret en un clic, puis une couleur personnalisee ;
     * une valeur fautive est ignoree. Le site public suit.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesThemes() throws Exception {
        mvc.perform(post("/site/theme").with(csrf()).with(user(compteOlga))
                        .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                        .content("{\"modele\":\"nuit\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.primaire").value("#8b5cf6"))
                .andExpect(jsonPath("$.bouton").value("contour"));
        String reponse = mvc.perform(post("/site/theme").with(csrf()).with(user(compteOlga))
                        .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                        .content("{\"modele\":\"perso\",\"primaire\":\"#123456\",\"policeTitre\":\"Comic Sans\","
                                + "\"fond\":\"url(x)\",\"arrondi\":\"99\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode theme = json.readTree(reponse);
        assertThat(theme.path("primaire").asText()).isEqualTo("#123456");
        assertThat(theme.path("policeTitre").asText()).isEqualTo("Poppins"); // police inconnue : celle de depart
        assertThat(theme.path("fond").asText()).startsWith("#");
        assertThat(theme.path("arrondi").asText()).isEqualTo("16");
        mvc.perform(get("/s/" + slug).with(user(compteOlga)))
                .andExpect(content().string(containsString("--couleur:#123456")))
                .andExpect(content().string(containsString("fonts.bunny.net")));
    }

    /**
     * Les blocs de l'etape 9b : banniere, galerie, cartes, chiffres, video,
     * plan, separateur. Une video qui n'est pas sur YouTube, une photo qui
     * n'est pas du site ou une forme inconnue sont refusees ; le reste
     * s'affiche sur le site.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesNouveauxBlocs() throws Exception {
        SiteImage photo = sites.ajouterImage(olga, "stage.png", PNG);
        String numero = photo.getId().toString();
        List<Map<String, Object>> elements = List.of(
                bloc("banniere", "BANNIERE", Map.of("titre", "Le dojo de Ciney", "accroche", "Essai gratuit",
                        "bouton", "Je viens", "lien", "accueil", "image", numero), Map.of(), 0, 0),
                bloc("galerie", "GALERIE", Map.of("images", numero, "affichage", "Carrousel"), Map.of(), 0, 0),
                bloc("galerie2", "GALERIE", Map.of("images", numero + ",999999"), Map.of(), 0, 0),
                bloc("cartes", "CARTES", Map.of("lignes", "🥋 | Aiki-jutsu | Dès 6 ans", "colonnes", "3"), Map.of(), 0, 0),
                bloc("chiffres", "CHIFFRES", Map.of("lignes", "120 | élèves"), Map.of(), 0, 0),
                bloc("video", "VIDEO", Map.of("adresse", "https://youtu.be/dQw4w9WgXcQ?t=4"), Map.of(), 0, 0),
                bloc("video2", "VIDEO", Map.of("adresse", "https://exemple.com/watch?v=dQw4w9WgXcQ"), Map.of(), 0, 0),
                bloc("plan", "PLAN", Map.of("adresse", "Rue du Dojo 1, Ciney"), Map.of(), 0, 0),
                bloc("vague", "SEPARATEUR", Map.of("forme", "Vague"), Map.of("couleurTexte", "#6c47ff"), 0, 0),
                bloc("etoile", "SEPARATEUR", Map.of("forme", "Étoile"), Map.of(), 0, 0));
        Map<String, Object> section = Map.of("id", "tout", "mode", "COLONNES", "hauteur", 0, "style", Map.of(),
                "colonnes", List.of(Map.of("taille", 1, "elements", elements)), "elements", List.of());
        envoyer(compteOlga, Map.of("sections", List.of(section)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.erreurs.galerie2.images").exists())
                .andExpect(jsonPath("$.erreurs.video2.adresse").value(containsString("YouTube")))
                .andExpect(jsonPath("$.erreurs.etoile.forme").value(containsString("Vague")))
                .andExpect(jsonPath("$.erreurs.video").doesNotExist());
        // De l'adresse de la video, seul le numero est garde.
        MiseEnPage lue = blocs.miseEnPage(pages.findById(accueil.getId()).orElseThrow());
        assertThat(lue.sections().get(0).colonnes().get(0).elements().get(5).valeurs())
                .containsEntry("adresse", "dQw4w9WgXcQ");

        mvc.perform(get("/s/" + slug).with(user(compteOlga)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("banniere-titre")))
                .andExpect(content().string(containsString("Le dojo de Ciney")))
                .andExpect(content().string(containsString("carrousel")))
                .andExpect(content().string(containsString("Aiki-jutsu")))
                .andExpect(content().string(containsString("chiffre-nombre")))
                .andExpect(content().string(containsString("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ")))
                .andExpect(content().string(containsString("data-plan=\"https://maps.google.com/maps?output=embed")))
                .andExpect(content().string(containsString("C200,140")))
                .andExpect(content().string(not(containsString("exemple.com"))));
    }

    /**
     * L'editeur s'ouvre avec toutes ses donnees ; un simple membre ne peut ni
     * l'ouvrir ni enregistrer, et une page vide reste une page valide.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lEditeurEtSesDroits() throws Exception {
        mvc.perform(get("/site/pages/" + accueil.getId()).with(user(compteOlga)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ajouter un bloc")))
                .andExpect(content().string(containsString("data-donnees")))
                .andExpect(content().string(containsString("editeur-site.js")));
        envoyer(compteMax, Map.of("sections", List.of())).andExpect(status().isForbidden());
        envoyer(compteOlga, Map.of("sections", List.of())).andExpect(status().isOk());
        assertThat(blocs.blocs(pages.findById(accueil.getId()).orElseThrow())).isEmpty();
        mvc.perform(get("/s/" + slug).with(user(compteOlga)))
                .andExpect(content().string(containsString("encore en préparation")));
    }
}
