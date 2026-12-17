package fr.erpmaison.web;

import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.domaine.TypeBloc;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.BlocsService;
import fr.erpmaison.service.SiteService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.Map;

/**
 * La gestion du site de l'organisation (administrateurs et editeurs choisis) :
 * reglages, pages, images, editeurs, et l'editeur de blocs de chaque page.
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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits pour retrouver le membre connecte
     * @param sites  les regles du site
     * @param blocs  les regles des blocs
     * @param acces  les apps du Studio que la personne peut choisir dans un bloc
     */
    public SiteController(Droits droits, SiteService sites, BlocsService blocs, AccesStudioService acces) {
        this.droits = droits;
        this.sites = sites;
        this.blocs = blocs;
        this.acces = acces;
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
     * L'editeur d'une page : ses reglages et ses blocs.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @param model  le modele de la page
     * @return le gabarit site/page.html
     */
    @GetMapping("/pages/{id}")
    public String editeur(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id, Model model) {
        return afficherEditeur(droits.membre(compte), id, null, model);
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

    // ====================================================== les blocs

    /**
     * Ajoute un bloc vide a la fin de la page.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @param type   la sorte de bloc
     * @return l'editeur, place sur le nouveau bloc
     */
    @PostMapping("/pages/{id}/blocs")
    public String ajouterBloc(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                              @RequestParam TypeBloc type) {
        int index = blocs.ajouter(droits.membre(compte), id, type);
        return "redirect:/site/pages/" + id + "#bloc-" + index;
    }

    /**
     * Enregistre les cases d'un bloc. En cas d'erreur, l'editeur revient avec
     * ce qui a ete tape et un message sous chaque case fautive.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @param index  la place du bloc
     * @param saisie ce que le formulaire du bloc envoie (nom de la case → valeur)
     * @param model  le modele, si l'editeur doit etre reaffiche avec les erreurs
     * @param flash  pour le message affiche ensuite
     * @return l'editeur
     */
    @PostMapping("/pages/{id}/blocs/{index}")
    public String modifierBloc(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                               @PathVariable int index, @RequestParam Map<String, String> saisie, Model model,
                               RedirectAttributes flash) {
        Membre moi = droits.membre(compte);
        try {
            blocs.modifier(moi, id, index, saisie);
        } catch (BlocsService.BlocInvalide refus) {
            // On reaffiche ici (code 200) pour garder ce qui a ete tape.
            model.addAttribute("erreurTitre", "Bloc non enregistré");
            model.addAttribute("erreurMessage", refus.getMessage());
            return afficherEditeur(moi, id, refus, model);
        }
        flash.addFlashAttribute("info", "Bloc enregistré.");
        return "redirect:/site/pages/" + id + "#bloc-" + index;
    }

    /**
     * Fait monter un bloc d'une place.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @param index  la place du bloc
     * @return l'editeur
     */
    @PostMapping("/pages/{id}/blocs/{index}/monter")
    public String monterBloc(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                             @PathVariable int index) {
        blocs.monter(droits.membre(compte), id, index);
        return "redirect:/site/pages/" + id + "#bloc-" + Math.max(0, index - 1);
    }

    /**
     * Supprime un bloc.
     *
     * @param compte la personne connectee
     * @param id     le numero de la page
     * @param index  la place du bloc
     * @param flash  pour le message affiche ensuite
     * @return l'editeur
     */
    @PostMapping("/pages/{id}/blocs/{index}/suppression")
    public String supprimerBloc(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                @PathVariable int index, RedirectAttributes flash) {
        blocs.supprimer(droits.membre(compte), id, index);
        flash.addFlashAttribute("info", "Bloc supprimé.");
        return "redirect:/site/pages/" + id;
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
     * Prepare l'editeur d'une page.
     *
     * @param moi   le membre connecte
     * @param id    le numero de la page
     * @param refus un bloc refuse a reafficher avec ses erreurs, ou null
     * @param model le modele de la page
     * @return le gabarit site/page.html
     */
    private String afficherEditeur(Membre moi, Long id, BlocsService.BlocInvalide refus, Model model) {
        SitePage page = sites.page(moi, id);
        model.addAttribute("page", page);
        model.addAttribute("site", page.getSite());
        model.addAttribute("blocs", blocs.blocs(page));
        model.addAttribute("types", TypeBloc.values());
        model.addAttribute("galerie", sites.galerie(page.getSite()));
        model.addAttribute("pages", sites.pagesDe(page.getSite()));
        model.addAttribute("appsStudio", acces.visibles(moi));
        model.addAttribute("refus", refus);
        return "site/page";
    }
}
