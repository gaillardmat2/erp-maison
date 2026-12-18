package fr.erpmaison.web;

import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.NiveauAcces;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.domaine.VueApp;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.ModelesApps;
import fr.erpmaison.service.StudioService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Les pages du Studio (etape 5) : la liste des apps, la liste des fiches d'une
 * app, une fiche, et les champs d'une app.
 *
 * <p>Qui peut quoi : creer ou supprimer une app, et definir ses champs, est
 * reserve aux proprietaires et administrateurs ({@link Droits#administrateur}).
 * Voir les fiches d'une app, ou les modifier, depend des reglages de l'app
 * ({@link AccesStudioService} : {@code pourVoir} et {@code pourModifier}).
 * Les regles sur les fiches elles-memes sont dans {@link StudioService}.</p>
 */
@Controller
@RequestMapping("/studio")
public class StudioController {

    private final Droits droits;
    private final StudioService studio;
    private final AccesStudioService acces;
    private final ModelesApps modeles;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits  pour retrouver le membre connecte et verifier son role
     * @param studio  les regles du Studio
     * @param acces   qui voit et qui modifie chaque app
     * @param modeles les modeles d'apps (Contacts, Cotisations...)
     */
    public StudioController(Droits droits, StudioService studio, AccesStudioService acces, ModelesApps modeles) {
        this.droits = droits;
        this.studio = studio;
        this.acces = acces;
        this.modeles = modeles;
    }

    // ================================================================ apps

    /**
     * La page d'accueil du Studio : les apps que la personne peut voir (avec
     * la mention « consultation » quand elle ne peut pas les modifier), et le
     * formulaire de creation pour les administrateurs.
     *
     * @param compte la personne connectee
     * @param model  le modele de la page
     * @return le gabarit studio/apps.html
     */
    @GetMapping
    public String apps(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.membre(compte);
        List<StudioApp> liste = new ArrayList<>();
        Map<Long, NiveauAcces> niveaux = new HashMap<>();
        for (AccesStudioService.AppVisible visible : acces.visibles(moi)) {
            liste.add(visible.app());
            niveaux.put(visible.app().getId(), visible.niveau());
        }
        model.addAttribute("apps", liste);
        model.addAttribute("niveaux", niveaux);
        model.addAttribute("couleurs", Couleurs.TOUTES);
        model.addAttribute("modeles", modeles.modeles());
        return "studio/apps";
    }

    /**
     * Cree une app a partir d'un modele (Contacts, Cotisations...), puis l'ouvre.
     *
     * @param compte       la personne connectee (proprietaire ou administrateur)
     * @param code         le code du modele (« cotisations »)
     * @param avecExemples true (case cochee) pour ajouter quelques fiches d'exemple
     * @param flash        pour le message affiche ensuite
     * @return l'app creee, dans sa vue
     */
    @PostMapping("/modeles/{code}")
    public String creerDepuisModele(@AuthenticationPrincipal CompteConnecte compte, @PathVariable String code,
                                    @RequestParam(defaultValue = "false") boolean avecExemples,
                                    RedirectAttributes flash) {
        ModelesApps.Creation creation = modeles.creer(droits.administrateur(compte), code, avecExemples);
        StudioApp app = creation.app();
        String exemples;
        if (!avecExemples) {
            exemples = ".";
        } else if (creation.exemples() > 0) {
            exemples = " avec " + creation.exemples() + " fiche(s) d'exemple (supprimez-les quand vous voulez).";
        } else {
            exemples = ", sans exemple : ses exemples pointent vers des élèves d'exemple (« Léa Dupont »…)"
                    + " qui ne sont pas dans l'app liée.";
        }
        flash.addFlashAttribute("info", "App « " + app.getNom() + " » créée" + exemples
                + " Ses champs se changent avec « Modifier les champs », en bas de page.");
        return "redirect:/studio/apps/" + app.getId();
    }

    /**
     * Cree une app, puis ouvre la page de ses champs.
     *
     * @param compte      la personne connectee (proprietaire ou administrateur)
     * @param nom         le nom de l'app
     * @param description sa description (facultative)
     * @param couleur     la couleur de sa tuile
     * @param flash       pour le message affiche ensuite
     * @return la page des champs de la nouvelle app
     */
    @PostMapping("/apps")
    public String creerApp(@AuthenticationPrincipal CompteConnecte compte, @RequestParam String nom,
                           @RequestParam(required = false) String description,
                           @RequestParam(required = false) String couleur, RedirectAttributes flash) {
        StudioApp app = studio.creerApp(droits.administrateur(compte), nom, description, couleur);
        flash.addFlashAttribute("info", "App « " + app.getNom() + " » créée. Ajoutez-lui ses champs.");
        return "redirect:/studio/apps/" + app.getId() + "/champs";
    }

    /**
     * Supprime une app et toutes ses fiches.
     *
     * @param compte la personne connectee (proprietaire ou administrateur)
     * @param id     le numero de l'app
     * @param flash  pour le message affiche ensuite
     * @return la liste des apps
     */
    @PostMapping("/apps/{id}/suppression")
    public String supprimerApp(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                               RedirectAttributes flash) {
        studio.supprimerApp(droits.administrateur(compte), id);
        flash.addFlashAttribute("info", "App supprimée, avec toutes ses fiches.");
        return "redirect:/studio";
    }

    // ============================================================== fiches

    /**
     * Une app : elle s'ouvre dans sa vue principale (tableur, calendrier,
     * cartes ou liste), choisie par un administrateur.
     *
     * @param compte    la personne connectee
     * @param id        le numero de l'app
     * @param recherche pour la vue liste : le texte cherche (facultatif)
     * @param model     le modele de la page
     * @return le gabarit de la vue principale
     */
    @GetMapping("/apps/{id}")
    public String app(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                      @RequestParam(name = "q", required = false) String recherche, Model model) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourVoir(moi, id);
        return afficherVue(moi, app, app.getVue(), recherche, model);
    }

    /**
     * Une vue precise d'une app (un onglet) : liste, grille, calendrier ou cartes.
     *
     * @param compte    la personne connectee
     * @param id        le numero de l'app
     * @param vue       la vue demandee (« calendrier »)
     * @param recherche pour la vue liste : le texte cherche (facultatif)
     * @param model     le modele de la page
     * @return le gabarit de la vue
     */
    @GetMapping("/apps/{id}/{vue:liste|grille|calendrier|cartes}")
    public String vue(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id, @PathVariable String vue,
                      @RequestParam(name = "q", required = false) String recherche, Model model) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourVoir(moi, id);
        return afficherVue(moi, app, VueApp.valueOf(vue.toUpperCase(Locale.ROOT)), recherche, model);
    }

    /**
     * Change la vue principale d'une app (administrateurs).
     *
     * @param compte la personne connectee (proprietaire ou administrateur)
     * @param id     le numero de l'app
     * @param vue    la nouvelle vue principale
     * @param flash  pour le message affiche ensuite
     * @return l'app, dans sa nouvelle vue
     */
    @PostMapping("/apps/{id}/vue")
    public String changerVue(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                             @RequestParam VueApp vue, RedirectAttributes flash) {
        studio.changerVue(droits.administrateur(compte), id, vue);
        flash.addFlashAttribute("info", "L'app s'ouvre maintenant en « " + vue.getLibelle() + " ».");
        return "redirect:/studio/apps/" + id;
    }

    /**
     * Le formulaire d'une nouvelle fiche.
     *
     * @param compte la personne connectee
     * @param id       le numero de l'app
     * @param proposees des valeurs a pre-remplir (« c12 » → valeur), venues de l'adresse
     * @param model    le modele de la page
     * @return le gabarit studio/fiche.html
     */
    @GetMapping("/apps/{id}/fiches/nouvelle")
    public String nouvelleFiche(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                @RequestParam Map<String, String> proposees, Model model) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourModifier(moi, id);
        // Des valeurs proposees dans l'adresse (« ?c12=2026-12-24 » : le jour
        // clique dans le calendrier) pre-remplissent le formulaire.
        List<StudioService.ChampSaisi> champs = studio.formulaire(moi, app, null).stream()
                .map(cs -> proposees.containsKey("c" + cs.champ().getId())
                        ? new StudioService.ChampSaisi(cs.champ(), proposees.get("c" + cs.champ().getId()),
                        cs.options(), null, cs.cache())
                        : cs)
                .toList();
        return afficherFiche(model, app, null, champs, false);
    }

    /**
     * Une fiche existante : un formulaire pour qui peut modifier, la meme
     * page en lecture seule pour qui peut seulement consulter.
     *
     * @param compte  la personne connectee
     * @param id      le numero de l'app
     * @param ficheId le numero de la fiche
     * @param model   le modele de la page
     * @return le gabarit studio/fiche.html
     */
    @GetMapping("/apps/{id}/fiches/{ficheId}")
    public String fiche(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                        @PathVariable Long ficheId, Model model) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourVoir(moi, id);
        boolean lectureSeule = !acces.niveau(moi, app).peutModifier();
        return afficherFiche(model, app, ficheId, studio.formulaire(moi, app, ficheId), lectureSeule);
    }

    /**
     * Enregistre une nouvelle fiche.
     *
     * @param compte la personne connectee
     * @param id     le numero de l'app
     * @param saisie ce que le formulaire envoie (« c12 » → valeur du champ 12)
     * @param model  le modele, si le formulaire doit etre reaffiche avec des erreurs
     * @param flash  pour le message affiche ensuite
     * @return la liste des fiches, ou le formulaire avec les erreurs
     */
    @PostMapping("/apps/{id}/fiches")
    public String creerFiche(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                             @RequestParam Map<String, String> saisie, Model model, RedirectAttributes flash) {
        return enregistrer(compte, id, null, saisie, model, flash);
    }

    /**
     * Enregistre les modifications d'une fiche.
     *
     * @param compte  la personne connectee
     * @param id      le numero de l'app
     * @param ficheId le numero de la fiche
     * @param saisie  ce que le formulaire envoie
     * @param model   le modele, si le formulaire doit etre reaffiche avec des erreurs
     * @param flash   pour le message affiche ensuite
     * @return la liste des fiches, ou le formulaire avec les erreurs
     */
    @PostMapping("/apps/{id}/fiches/{ficheId}")
    public String modifierFiche(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                @PathVariable Long ficheId, @RequestParam Map<String, String> saisie,
                                Model model, RedirectAttributes flash) {
        return enregistrer(compte, id, ficheId, saisie, model, flash);
    }

    /**
     * Supprime une fiche.
     *
     * @param compte  la personne connectee
     * @param id      le numero de l'app
     * @param ficheId le numero de la fiche
     * @param flash   pour le message affiche ensuite
     * @return la liste des fiches
     */
    @PostMapping("/apps/{id}/fiches/{ficheId}/suppression")
    public String supprimerFiche(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                 @PathVariable Long ficheId, RedirectAttributes flash) {
        Membre moi = droits.membre(compte);
        studio.supprimerFiche(moi, acces.pourModifier(moi, id), ficheId);
        flash.addFlashAttribute("info", "Fiche supprimée.");
        return "redirect:/studio/apps/" + id;
    }

    // ============================================================== champs

    /**
     * La page des champs d'une app (administrateurs).
     *
     * @param compte la personne connectee (proprietaire ou administrateur)
     * @param id     le numero de l'app
     * @param model  le modele de la page
     * @return le gabarit studio/champs.html
     */
    @GetMapping("/apps/{id}/champs")
    public String champs(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id, Model model) {
        Membre admin = droits.administrateur(compte);
        StudioApp app = studio.app(admin, id);
        model.addAttribute("app", app);
        model.addAttribute("champs", studio.champsDe(app));
        model.addAttribute("types", TypeChamp.values());
        model.addAttribute("autresApps", studio.appsDe(admin.getOrganisation()));
        return "studio/champs";
    }

    /**
     * Ajoute un champ a une app.
     *
     * @param compte      la personne connectee (proprietaire ou administrateur)
     * @param id          le numero de l'app
     * @param nom         le nom du champ
     * @param type        sa sorte
     * @param obligatoire present si la case « obligatoire » est cochee
     * @param choix       pour CHOIX, les valeurs permises (une par ligne)
     * @param appLiee     pour LIEN, le numero de l'app liee
     * @param flash       pour le message affiche ensuite
     * @return la page des champs
     */
    @PostMapping("/apps/{id}/champs")
    public String ajouterChamp(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                               @RequestParam String nom, @RequestParam TypeChamp type,
                               @RequestParam(required = false) String obligatoire,
                               @RequestParam(required = false) String choix,
                               @RequestParam(required = false) Long appLiee, RedirectAttributes flash) {
        studio.ajouterChamp(droits.administrateur(compte), id, nom, type, obligatoire != null, choix, appLiee);
        flash.addFlashAttribute("info", "Champ « " + nom.trim() + " » ajouté.");
        return "redirect:/studio/apps/" + id + "/champs";
    }

    /**
     * Fait monter un champ d'une place.
     *
     * @param compte  la personne connectee (proprietaire ou administrateur)
     * @param id      le numero de l'app
     * @param champId le numero du champ
     * @return la page des champs
     */
    @PostMapping("/apps/{id}/champs/{champId}/monter")
    public String monterChamp(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                              @PathVariable Long champId) {
        studio.monterChamp(droits.administrateur(compte), id, champId);
        return "redirect:/studio/apps/" + id + "/champs";
    }

    /**
     * Supprime un champ.
     *
     * @param compte  la personne connectee (proprietaire ou administrateur)
     * @param id      le numero de l'app
     * @param champId le numero du champ
     * @param flash   pour le message affiche ensuite
     * @return la page des champs
     */
    @PostMapping("/apps/{id}/champs/{champId}/suppression")
    public String supprimerChamp(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                 @PathVariable Long champId, RedirectAttributes flash) {
        studio.supprimerChamp(droits.administrateur(compte), id, champId);
        flash.addFlashAttribute("info", "Champ supprimé.");
        return "redirect:/studio/apps/" + id + "/champs";
    }

    // ============================================================== outils

    /**
     * Enregistre une fiche ; en cas d'erreur de saisie, reaffiche le formulaire
     * avec ce qui a ete tape et un message sous chaque champ fautif.
     *
     * @param compte  la personne connectee
     * @param id      le numero de l'app
     * @param ficheId le numero de la fiche, ou null pour une nouvelle
     * @param saisie  ce que le formulaire envoie
     * @param model   le modele, pour reafficher le formulaire
     * @param flash   pour le message affiche apres l'enregistrement
     * @return la liste des fiches, ou le formulaire
     */
    private String enregistrer(CompteConnecte compte, Long id, Long ficheId, Map<String, String> saisie,
                               Model model, RedirectAttributes flash) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourModifier(moi, id);
        try {
            studio.enregistrer(moi, app, ficheId, saisie);
        } catch (StudioService.SaisieInvalide erreurs) {
            // Rien n'a ete enregistre (la transaction du service est annulee).
            // On reaffiche le formulaire ici, avec un code 200, au lieu de
            // laisser GestionErreurs renvoyer vers la page precedente : ce qui
            // a ete tape serait perdu.
            model.addAttribute("erreurTitre", "Fiche non enregistrée");
            model.addAttribute("erreurMessage", erreurs.getMessage());
            return afficherFiche(model, app, ficheId, erreurs.getChamps(), false);
        }
        flash.addFlashAttribute("info", ficheId == null ? "Fiche ajoutée." : "Fiche enregistrée.");
        return "redirect:/studio/apps/" + id;
    }

    /**
     * Prepare une vue d'une app. La liste est fabriquee ici (sur le serveur) ;
     * le tableur, le calendrier et les cartes sont dessines dans le navigateur
     * par leur script, qui lit les fiches a l'adresse /studio/apps/{id}/donnees.
     *
     * @param moi       le membre connecte
     * @param app       l'app (droit de la voir deja verifie)
     * @param vue       la vue a afficher
     * @param recherche pour la liste : le texte cherche (peut etre null)
     * @param model     le modele de la page
     * @return le gabarit studio/app.html (liste) ou studio/vue.html (les autres)
     */
    private String afficherVue(Membre moi, StudioApp app, VueApp vue, String recherche, Model model) {
        List<VueApp> possibles = studio.vuesPossibles(app);
        VueApp affichee = possibles.contains(vue) ? vue : VueApp.GRILLE;
        model.addAttribute("app", app);
        model.addAttribute("vue", affichee);
        model.addAttribute("vues", possibles);
        model.addAttribute("peutModifier", acces.niveau(moi, app).peutModifier());
        model.addAttribute("aDesChamps", !studio.champsDe(app).isEmpty());
        if (affichee == VueApp.LISTE) {
            model.addAttribute("liste", studio.liste(moi, app, recherche));
            model.addAttribute("recherche", recherche == null ? "" : recherche);
            return "studio/app";
        }
        return "studio/vue";
    }

    /**
     * Prepare le gabarit d'une fiche.
     *
     * @param model   le modele de la page
     * @param app     l'app
     * @param ficheId le numero de la fiche, ou null pour une nouvelle
     * @param champs  le formulaire (valeurs, options, erreurs)
     * @param lectureSeule true si la personne peut seulement consulter : les
     *                champs sont grises et les boutons d'action caches
     * @return le gabarit studio/fiche.html
     */
    private String afficherFiche(Model model, StudioApp app, Long ficheId, List<StudioService.ChampSaisi> champs,
                                 boolean lectureSeule) {
        model.addAttribute("app", app);
        model.addAttribute("ficheId", ficheId);
        model.addAttribute("lectureSeule", lectureSeule);
        model.addAttribute("champs", champs);
        return "studio/fiche";
    }
}
