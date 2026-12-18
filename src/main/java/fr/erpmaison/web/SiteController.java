package fr.erpmaison.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SiteImage;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.domaine.TypeBloc;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.BlocsService;
import fr.erpmaison.service.MiseEnPage;
import fr.erpmaison.service.SiteService;
import fr.erpmaison.service.StylesSite;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * La gestion du site de l'organisation (administrateurs et editeurs choisis) :
 * reglages, pages, images, editeurs, et l'editeur visuel de chaque page
 * (glisser-deposer : le navigateur envoie la mise en page en JSON).
 * Les regles sont dans {@link SiteService} et {@link BlocsService} ; le site
 * public, lui, est servi par {@link SitePublicController}.
 */
@Controller
@RequestMapping("/site")
public class SiteController {

    private final Droits droits;
    private final SiteService sites;
    private final BlocsService blocs;
    private final AccesStudioService acces;
    private final ObjectMapper json;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits pour retrouver le membre connecte
     * @param sites  les regles du site
     * @param blocs  les regles des blocs
     * @param acces  les apps du Studio que la personne peut choisir dans un bloc
     * @param json   pour passer les donnees a l'editeur visuel
     */
    public SiteController(Droits droits, SiteService sites, BlocsService blocs, AccesStudioService acces,
                          ObjectMapper json) {
        this.droits = droits;
        this.sites = sites;
        this.blocs = blocs;
        this.acces = acces;
        this.json = json;
    }

    // ======================================================= le site

    /**
     * La page de gestion du site : reglages, publication, pages, galerie.
     * Le site est cree au premier passage d'un administrateur.
     *
     * @param compte la personne connectee (administrateur ou editeur choisi)
     * @param model  le modele de la page
     * @return le gabarit site/gestion.html
     */
    @GetMapping
    public String gestion(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.membre(compte);
        Site site = sites.ouvrir(moi);
        model.addAttribute("site", site);
        model.addAttribute("pages", sites.pagesDe(site));
        model.addAttribute("galerie", sites.galerie(site));
        model.addAttribute("couleurs", Couleurs.TOUTES);
        return "site/gestion";
    }

    /**
     * Enregistre le titre, la description et la couleur du site.
     *
     * @param compte      la personne connectee
     * @param titre       le titre du site
     * @param description la phrase de presentation (facultative)
     * @param couleur     la couleur du bandeau
     * @param flash       pour le message affiche ensuite
     * @return la page de gestion
     */
    @PostMapping("/reglages")
    public String regler(@AuthenticationPrincipal CompteConnecte compte, @RequestParam String titre,
                         @RequestParam(required = false) String description,
                         @RequestParam(required = false) String couleur, RedirectAttributes flash) {
        sites.regler(droits.membre(compte), titre, description, couleur);
        flash.addFlashAttribute("info", "Réglages du site enregistrés.");
        return "redirect:/site";
    }

    /**
     * Publie le site, ou le remet en apercu (administrateurs).
     *
     * @param compte la personne connectee
     * @param publie true pour publier
     * @param flash  pour le message affiche ensuite
     * @return la page de gestion
     */
    @PostMapping("/publication")
    public String publier(@AuthenticationPrincipal CompteConnecte compte, @RequestParam boolean publie,
                          RedirectAttributes flash) {
        sites.publier(droits.administrateur(compte), publie);
        flash.addFlashAttribute("info", publie ? "Le site est en ligne : tout le monde peut le voir."
                : "Le site n'est plus public : seuls ses éditeurs le voient.");
        return "redirect:/site";
    }

    // ====================================================== les pages

    /**
     * Ajoute une page, puis ouvre son editeur.
     *
     * @param compte la personne connectee
     * @param titre  le titre de la page
     * @return l'editeur de la nouvelle page
     */
    @PostMapping("/pages")
    public String ajouterPage(@AuthenticationPrincipal CompteConnecte compte, @RequestParam String titre) {
        SitePage page = sites.ajouterPage(droits.membre(compte), titre);
        return "redirect:/site/pages/" + page.getId();
    }

    /**
     * Fait monter une page d'une place dans le menu.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @return la page de gestion
     */
    @PostMapping("/pages/{id}/monter")
    public String monterPage(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id) {
        sites.monterPage(droits.membre(compte), id);
        return "redirect:/site";
    }

    /**
     * Supprime une page.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @param flash  pour le message affiche ensuite
     * @return la page de gestion
     */
    @PostMapping("/pages/{id}/suppression")
    public String supprimerPage(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                RedirectAttributes flash) {
        sites.supprimerPage(droits.membre(compte), id);
        flash.addFlashAttribute("info", "Page supprimée.");
        return "redirect:/site";
    }

    /**
     * L'editeur visuel d'une page : glisser-deposer, sections, styles, theme.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @param model  le modele de la page
     * @return le gabarit site/page.html
     * @throws JsonProcessingException si les donnees de l'editeur ne peuvent pas etre ecrites (jamais en pratique)
     */
    @GetMapping("/pages/{id}")
    public String editeur(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id, Model model)
            throws JsonProcessingException {
        return afficherEditeur(droits.membre(compte), id, model);
    }

    /**
     * Enregistre le titre d'une page et sa presence dans le menu.
     *
     * @param compte   la personne connectee
     * @param id       le numero de la page
     * @param titre    le titre
     * @param dansMenu present si la case « dans le menu » est cochee
     * @param flash    pour le message affiche ensuite
     * @return l'editeur de la page
     */
    @PostMapping("/pages/{id}/reglages")
    public String reglerPage(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                             @RequestParam String titre, @RequestParam(required = false) String dansMenu,
                             RedirectAttributes flash) {
        sites.reglerPage(droits.membre(compte), id, titre, dansMenu != null);
        flash.addFlashAttribute("info", "Page enregistrée.");
        return "redirect:/site/pages/" + id;
    }

    // ============================================ l'editeur visuel (JSON)

    /**
     * Enregistre la mise en page construite dans l'editeur visuel (il
     * l'envoie tout seul, quelques instants apres chaque changement).
     *
     * @param compte     la personne connectee
     * @param id         le numero de la page
     * @param miseEnPage les sections et les blocs, en JSON
     * @return les cases refusees par bloc (le reste est enregistre), en JSON
     */
    @PostMapping("/pages/{id}/contenu")
    @ResponseBody
    public BlocsService.Enregistrement enregistrerContenu(@AuthenticationPrincipal CompteConnecte compte,
                                                          @PathVariable Long id,
                                                          @RequestBody MiseEnPage miseEnPage) {
        return blocs.enregistrer(droits.membre(compte), id, miseEnPage);
    }

    /**
     * Change le theme du site (couleurs, polices, coins, boutons).
     *
     * @param compte la personne connectee
     * @param theme  les reglages du theme, en JSON
     * @return le theme enregistre, complet, en JSON
     */
    @PostMapping("/theme")
    @ResponseBody
    public Map<String, String> changerTheme(@AuthenticationPrincipal CompteConnecte compte,
                                            @RequestBody Map<String, String> theme) {
        return blocs.changerTheme(droits.membre(compte), theme);
    }

    /**
     * Recoit une image depuis l'editeur visuel (glissee ou choisie), et
     * renvoie son numero pour l'utiliser tout de suite.
     *
     * @param compte  la personne connectee
     * @param fichier le fichier envoye
     * @return { "id": numero, "nom": nom du fichier }, en JSON
     * @throws IOException si le fichier ne peut pas etre lu
     */
    @PostMapping("/images/envoi")
    @ResponseBody
    public Map<String, Object> envoyerImage(@AuthenticationPrincipal CompteConnecte compte,
                                            @RequestParam("fichier") MultipartFile fichier) throws IOException {
        SiteImage image = sites.ajouterImage(droits.membre(compte), fichier.getOriginalFilename(), fichier.getBytes());
        return Map.of("id", image.getId(), "nom", image.getNom());
    }

    // ===================================================== les images

    /**
     * Recoit une image pour la galerie du site.
     *
     * @param compte  la personne connectee
     * @param fichier le fichier envoye
     * @param flash   pour le message affiche ensuite
     * @return la page de gestion
     * @throws IOException si le fichier ne peut pas etre lu
     */
    @PostMapping("/images")
    public String ajouterImage(@AuthenticationPrincipal CompteConnecte compte,
                               @RequestParam("fichier") MultipartFile fichier, RedirectAttributes flash)
            throws IOException {
        sites.ajouterImage(droits.membre(compte), fichier.getOriginalFilename(), fichier.getBytes());
        flash.addFlashAttribute("info", "Image ajoutée à la galerie.");
        return "redirect:/site#galerie";
    }

    /**
     * Supprime une image de la galerie.
     *
     * @param compte la personne connectee
     * @param id     le numero de l'image
     * @param flash  pour le message affiche ensuite
     * @return la page de gestion
     */
    @PostMapping("/images/{id}/suppression")
    public String supprimerImage(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                 RedirectAttributes flash) {
        sites.supprimerImage(droits.membre(compte), id);
        flash.addFlashAttribute("info", "Image supprimée.");
        return "redirect:/site#galerie";
    }

    // =================================================== les editeurs

    /**
     * La page des editeurs choisis (administrateurs).
     *
     * @param compte la personne connectee
     * @param model  le modele de la page
     * @return le gabarit site/editeurs.html
     */
    @GetMapping("/editeurs")
    public String editeurs(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        model.addAttribute("candidats", sites.candidats(droits.administrateur(compte)));
        return "site/editeurs";
    }

    /**
     * Fait d'un membre un editeur du site, ou le lui retire.
     *
     * @param compte   la personne connectee (administrateur)
     * @param membreId le numero du membre
     * @param editeur  true pour en faire un editeur
     * @param flash    pour le message affiche ensuite
     * @return la page des editeurs
     */
    @PostMapping("/editeurs/{membreId}")
    public String choisirEditeur(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long membreId,
                                 @RequestParam boolean editeur, RedirectAttributes flash) {
        sites.choisirEditeur(droits.administrateur(compte), membreId, editeur);
        flash.addFlashAttribute("info", "Éditeurs du site mis à jour.");
        return "redirect:/site/editeurs";
    }

    // ========================================================= outils

    /**
     * Prepare l'editeur visuel d'une page : tout ce dont il a besoin est
     * passe en un seul paquet JSON (attribut data-donnees), lu par editeur-site.js.
     *
     * @param moi   le membre connecte
     * @param id    le numero de la page
     * @param model le modele de la page
     * @return le gabarit site/page.html
     * @throws JsonProcessingException si les donnees ne peuvent pas etre ecrites en JSON (jamais en pratique)
     */
    private String afficherEditeur(Membre moi, Long id, Model model) throws JsonProcessingException {
        SitePage page = sites.page(moi, id);
        Site site = page.getSite();
        Map<String, Object> donnees = new LinkedHashMap<>();
        donnees.put("page", Map.of("id", page.getId(), "titre", page.getTitre(), "chemin", page.getChemin(),
                "dansMenu", page.isDansMenu()));
        donnees.put("miseEnPage", blocs.miseEnPage(page));
        donnees.put("theme", blocs.theme(site));
        donnees.put("themes", StylesSite.THEMES);
        donnees.put("polices", StylesSite.POLICES.keySet());
        donnees.put("adresse", "/s/" + site.getOrganisation().getSlug());
        donnees.put("images", sites.galerie(site).stream()
                .map(image -> Map.of("id", image.getId(), "nom", image.getNom())).toList());
        donnees.put("pages", sites.pagesDe(site).stream()
                .map(p -> Map.of("chemin", p.getChemin(), "titre", p.getTitre())).toList());
        donnees.put("apps", acces.visibles(moi).stream()
                .map(v -> Map.of("id", v.app().getId(), "nom", v.app().getNom(),
                        "modifiable", v.niveau().peutModifier())).toList());
        List<Map<String, Object>> types = new ArrayList<>();
        for (TypeBloc type : TypeBloc.values()) {
            types.add(Map.of("nom", type.name(), "libelle", type.getLibelle(), "aide", type.getAide(),
                    "cases", type.getCases().stream().map(c -> Map.of("nom", c.nom(), "libelle", c.libelle(),
                            "sorte", c.sorte().name(), "obligatoire", c.obligatoire(), "choix", c.choix())).toList()));
        }
        donnees.put("types", types);
        model.addAttribute("page", page);
        model.addAttribute("site", site);
        model.addAttribute("donnees", json.writeValueAsString(donnees));
        model.addAttribute("polices", StylesSite.adressePolices(blocs.theme(site), true));
        return "site/page";
    }
}
