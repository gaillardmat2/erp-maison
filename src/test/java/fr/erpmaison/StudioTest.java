package fr.erpmaison;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.securite.CompteConnecte;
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

import java.util.HashMap;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Le Studio (etape 5) : un club cree une app « Materiel » et une app « Prets »
 * liee au materiel ; un simple membre remplit les fiches.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class StudioTest {

    @Autowired private MockMvc mvc;
    @Autowired private OrganisationService organisations;
    @Autowired private MembreService membres;
    @Autowired private MembreDepot membresEnBase;
    @Autowired private UtilisateurDepot utilisateurs;
    @Autowired private StudioService studio;
    @Autowired private StudioChampDepot champs;
    @Autowired private EntityManager memoireJpa;

    private Membre proprietaire;
    private Membre simpleMembre;
    private StudioApp materiel;
    private StudioChamp nom;
    private StudioChamp etat;
    private StudioChamp email;
    private StudioChamp achat;

    /**
     * Prepare un club avec un proprietaire, un simple membre, et l'app
     * « Materiel » (nom obligatoire, etat en liste de choix, e-mail, date d'achat).
     */
    @BeforeEach
    void unClubEtSonApp() {
        OrganisationService.Creation club = organisations.creer("Club Studio", "olga@studio.test", "Olga",
                "admin@test.local");
        proprietaire = membresEnBase.findByOrganisationAndUtilisateur(club.organisation(),
                utilisateurs.findByEmail("olga@studio.test").orElseThrow()).orElseThrow();
        simpleMembre = membres.ajouter(proprietaire, "max@studio.test", "Max", RoleOrganisation.MEMBRE).membre();

        materiel = studio.creerApp(proprietaire, "Matériel", "Ce que le club prête", "#16A34A");
        studio.ajouterChamp(proprietaire, materiel.getId(), "Nom", TypeChamp.TEXTE, true, null, null);
        studio.ajouterChamp(proprietaire, materiel.getId(), "État", TypeChamp.CHOIX, false, "Neuf\nUsé\n\nÀ remplacer", null);
        studio.ajouterChamp(proprietaire, materiel.getId(), "Responsable", TypeChamp.EMAIL, false, null, null);
        studio.ajouterChamp(proprietaire, materiel.getId(), "Achat", TypeChamp.DATE, false, null, null);
        List<StudioChamp> liste = champs.findByAppOrderByOrdreAscIdAsc(materiel);
        nom = liste.get(0);
        etat = liste.get(1);
        email = liste.get(2);
        achat = liste.get(3);
    }

    /** Un simple membre ajoute une fiche ; elle apparait dans la liste, formatee. */
    @Test
    void unMembreAjouteUneFiche() {
        studio.enregistrer(simpleMembre, materiel, null, saisie(
                nom, "Ballon", etat, "Usé", email, "Coach@Club.be", achat, "2026-12-16"));

        StudioService.Liste liste = liste(materiel, "");
        assertThat(liste.total()).isEqualTo(1);
        assertThat(liste.lignes().get(0).cellules()).extracting(StudioService.Cellule::texte)
                .containsExactly("Ballon", "Usé", "coach@club.be", "16/12/2026");
        assertThat(liste.lignes().get(0).cellules().get(2).lien()).isEqualTo("mailto:coach@club.be");
        assertThat(etat.listeDesChoix()).containsExactly("Neuf", "Usé", "À remplacer");
    }

    /** Chaque regle de saisie a son message, et rien n'est enregistre. */
    @Test
    void lesValeursInvalidesSontRefusees() {
        assertThatThrownBy(() -> studio.enregistrer(simpleMembre, materiel, null, saisie(
                nom, "", etat, "Cassé", email, "pas-un-email", achat, "16-12-2026")))
                .isInstanceOfSatisfying(StudioService.SaisieInvalide.class, refus ->
                        assertThat(refus.getChamps()).extracting(StudioService.ChampSaisi::erreur).containsExactly(
                                "Ce champ est obligatoire.",
                                "Choisissez une valeur de la liste.",
                                "Adresse e-mail invalide (exemple : lina@club.be).",
                                "Date invalide."));
        assertThat(liste(materiel, "").total()).isZero();
    }

    /** Un champ « lien » n'accepte qu'une fiche de l'app liee, et affiche son titre. */
    @Test
    void unPretPointeVersUnMateriel() {
        Long ballon = studio.enregistrer(simpleMembre, materiel, null, saisie(nom, "Ballon"));
        StudioApp prets = studio.creerApp(proprietaire, "Prêts", null, null);
        studio.ajouterChamp(proprietaire, prets.getId(), "Objet", TypeChamp.LIEN, true, null, materiel.getId());
        studio.ajouterChamp(proprietaire, prets.getId(), "Rendu", TypeChamp.OUI_NON, false, null, null);
        List<StudioChamp> champsPret = champs.findByAppOrderByOrdreAscIdAsc(prets);

        studio.enregistrer(simpleMembre, prets, null, saisie(champsPret.get(0), ballon.toString()));
        StudioService.Cellule objet = liste(prets, "").lignes().get(0).cellules().get(0);
        assertThat(objet.texte()).isEqualTo("Ballon");
        assertThat(objet.lien()).isEqualTo("/studio/apps/" + materiel.getId() + "/fiches/" + ballon);
        assertThat(liste(prets, "").lignes().get(0).cellules().get(1).texte()).isEqualTo("Non");

        assertThatThrownBy(() -> studio.enregistrer(simpleMembre, prets, null, saisie(champsPret.get(0), "999999")))
                .isInstanceOf(StudioService.SaisieInvalide.class);
    }

    /**
     * Un nombre demesure (« 1e999999999 ») est refuse avant tout calcul : l'ecrire
     * en entier saturerait la memoire du serveur. Les nombres trient dans leur ordre.
     */
    @Test
    void lesNombresSontBornesEtBienTries() {
        StudioApp scores = studio.creerApp(proprietaire, "Scores", null, null);
        studio.ajouterChamp(proprietaire, scores.getId(), "Points", TypeChamp.NOMBRE, true, null, null);
        StudioChamp points = champs.findByAppOrderByOrdreAscIdAsc(scores).get(0);

        // Chaque refus, avec le debut du message attendu sous le champ.
        Map<String, String> refus = Map.of(
                "1234567890123456789012345678901", "Nombre trop long", // 31 caracteres
                "1e999999999", "Nombre trop grand",
                "100e2147483647", "Nombre trop grand",                  // deborde des limites de Java
                "1e40", "Nombre trop grand",
                "0,00000000001", "Nombre trop précis");
        // La description « %s » nomme l'entree fautive si le test echoue.
        refus.forEach((demesure, message) ->
                assertThatThrownBy(() -> studio.enregistrer(simpleMembre, scores, null, saisie(points, demesure)),
                        "%s", demesure)
                        .isInstanceOfSatisfying(StudioService.SaisieInvalide.class,
                                e -> assertThat(e.getChamps().get(0).erreur()).as(demesure).startsWith(message)));
        // Un grand nombre rond reste accepte (100000000000 = 1E+11 en interne).
        studio.enregistrer(simpleMembre, scores, null, saisie(points, "100000000000"));
        studio.enregistrer(simpleMembre, scores, null, saisie(points, "10"));
        studio.enregistrer(simpleMembre, scores, null, saisie(points, "9,5"));
        assertThat(liste(scores, "").lignes()).extracting(l -> l.cellules().get(0).texte())
                .containsExactly("9,5", "10", "100000000000");
    }

    /**
     * Supprimer l'app « Materiel » delie le champ « Objet » des prets : il cesse
     * d'etre obligatoire, et les prets peuvent toujours etre enregistres.
     */
    @Test
    void supprimerUneAppLieeNeBloquePasLesAutres() {
        StudioApp prets = studio.creerApp(proprietaire, "Prêts", null, null);
        studio.ajouterChamp(proprietaire, prets.getId(), "Objet", TypeChamp.LIEN, true, null, materiel.getId());
        studio.ajouterChamp(proprietaire, prets.getId(), "Emprunteur", TypeChamp.TEXTE, false, null, null);

        studio.supprimerApp(proprietaire, materiel.getId());
        // Ecrire en base puis vider la memoire JPA : la relecture vient bien
        // de la base, pas de l'objet Java deja modifie par le service.
        memoireJpa.flush();
        memoireJpa.clear();

        List<StudioChamp> champsPret = champs.findByAppOrderByOrdreAscIdAsc(prets);
        assertThat(champsPret.get(0).getAppLiee()).isNull();
        assertThat(champsPret.get(0).isObligatoire()).isFalse();
        assertThat(studio.enregistrer(simpleMembre, prets, null, saisie(champsPret.get(1), "Max"))).isNotNull();
    }

    /** La recherche porte sur toutes les colonnes, sans tenir compte des majuscules. */
    @Test
    void laRechercheFiltreLesFiches() {
        studio.enregistrer(simpleMembre, materiel, null, saisie(nom, "Ballon", etat, "Neuf"));
        studio.enregistrer(simpleMembre, materiel, null, saisie(nom, "Plots", etat, "Usé"));
        assertThat(liste(materiel, "usé").lignes()).hasSize(1);
        assertThat(liste(materiel, "BALLON").lignes()).hasSize(1);
        assertThat(liste(materiel, "").lignes()).hasSize(2);
    }

    /**
     * Les pages s'affichent ; un simple membre ne peut pas modifier les champs,
     * et une autre organisation ne voit pas l'app.
     *
     * @throws Exception si MockMvc ne peut pas envoyer une requete
     */
    @Test
    void lesPagesEtLesDroits() throws Exception {
        CompteConnecte max = new CompteConnecte(simpleMembre.getUtilisateur());
        Long ballon = studio.enregistrer(simpleMembre, materiel, null, saisie(nom, "Ballon"));
        String base = "/studio/apps/" + materiel.getId();

        mvc.perform(get("/studio").with(user(max))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Matériel")));
        // L'app s'ouvre dans sa vue principale (le tableur, dessine par un script) ;
        // la vue « liste » est fabriquee sur le serveur et contient les fiches.
        mvc.perform(get(base).with(user(max))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-vue=\"grille\"")));
        mvc.perform(get(base + "/liste").with(user(max))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ballon")));
        mvc.perform(get(base + "/fiches/nouvelle").with(user(max))).andExpect(status().isOk());
        mvc.perform(get(base + "/fiches/" + ballon).with(user(max))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ballon")));
        mvc.perform(get(base + "/champs").with(user(new CompteConnecte(proprietaire.getUtilisateur()))))
                .andExpect(status().isOk());
        mvc.perform(get("/").with(user(max))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Studio")));

        // Une erreur de saisie : le formulaire revient (200) avec le message.
        mvc.perform(post(base + "/fiches").with(csrf()).with(user(max)).param("c" + nom.getId(), ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ce champ est obligatoire.")));

        // Une adresse de bouton tapee a la main : 405, avec les methodes acceptees.
        mvc.perform(get(base + "/suppression").with(user(max)))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"));

        // Un simple membre ne definit pas les champs.
        mvc.perform(get(base + "/champs").with(user(max))).andExpect(status().isForbidden());

        // Une autre organisation ne trouve pas l'app.
        organisations.creer("Autre club", "zoe@studio.test", "Zoé", "admin@test.local");
        CompteConnecte zoe = new CompteConnecte(utilisateurs.findByEmail("zoe@studio.test").orElseThrow());
        mvc.perform(get(base).with(user(zoe))).andExpect(status().isNotFound());
    }

    /**
     * La liste des fiches d'une app, vue par la proprietaire (qui voit toutes
     * les apps : tous les liens sont cliquables).
     *
     * @param app       l'app
     * @param recherche le texte cherche
     * @return la liste
     */
    private StudioService.Liste liste(StudioApp app, String recherche) {
        return studio.liste(proprietaire, app, recherche);
    }

    /**
     * Fabrique ce qu'enverrait le formulaire d'une fiche.
     *
     * @param paires des couples (champ, valeur) a la suite
     * @return « c12 » → valeur
     */
    private static Map<String, String> saisie(Object... paires) {
        Map<String, String> saisie = new HashMap<>();
        for (int i = 0; i < paires.length; i += 2) {
            saisie.put("c" + ((StudioChamp) paires[i]).getId(), (String) paires[i + 1]);
        }
        return saisie;
    }
}
