package fr.erpmaison.web;

import fr.erpmaison.domaine.SiteImage;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.SitePublicService;
import fr.erpmaison.service.StudioService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.util.Map;

/**
 * Le site public d'une organisation, ouvert a tous sans connexion
 * (ConfigSecurite laisse passer /s/**) : ses pages, ses images et les envois
 * de ses formulaires. Les regles sont dans {@link SitePublicService}.
 */
@Controller
@RequestMapping("/s/{slug}")
public class SitePublicController {

    private final SitePublicService sitePublic;

    /**
     * Constructeur appele par Spring.
     *
     * @param sitePublic le site public
     */
    public SitePublicController(SitePublicService sitePublic) {
        this.sitePublic = sitePublic;
    }

    /**
     * La page d'accueil du site (sa premiere page).
     *
     * @param slug   le slug de l'organisation
     * @param compte la personne connectee, ou null pour un visiteur
     * @param model  le modele de la page
     * @return le gabarit public/page.html
     */
    @GetMapping
    public String accueil(@PathVariable String slug, @AuthenticationPrincipal CompteConnecte compte, Model model) {
        model.addAttribute("vue", sitePublic.page(slug, null, numero(compte), null));
        return "public/page";
    }

    /**
     * Une page du site.
     *
     * @param slug   le slug de l'organisation
     * @param chemin la fin de l'adresse de la page (« horaires »)
     * @param compte la personne connectee, ou null pour un visiteur
     * @param model  le modele de la page
     * @return le gabarit public/page.html
     */
    @GetMapping("/{chemin}")
    public String page(@PathVariable String slug, @PathVariable String chemin,
                       @AuthenticationPrincipal CompteConnecte compte, Model model) {
        model.addAttribute("vue", sitePublic.page(slug, chemin, numero(compte), null));
        return "public/page";
    }

    /**
     * Une image du site. Le navigateur peut la garder un jour en memoire ;
     * « nosniff » lui interdit de la prendre pour autre chose qu'une image.
     *
     * @param slug   le slug de l'organisation
     * @param id     le numero de l'image
     * @param compte la personne connectee, ou null
     * @return le contenu de l'image, avec son type
     */
    @GetMapping("/images/{id}")
    public ResponseEntity<byte[]> image(@PathVariable String slug, @PathVariable Long id,
                                        @AuthenticationPrincipal CompteConnecte compte) {
        SiteImage image = sitePublic.image(slug, id, numero(compte));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getTypeMime()))
                // Un site en apercu : seul le navigateur de l'editeur garde l'image (« private »).
                .cacheControl(image.getSite().isPublie() ? CacheControl.maxAge(Duration.ofDays(1))
                        : CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(image.getOctets());
    }

    /**
     * Recoit l'envoi d'un bloc « formulaire ». Si une valeur ne convient pas,
     * la page revient avec ce qui a ete tape et un message sous chaque champ.
     *
     * @param slug   le slug de l'organisation
     * @param chemin la fin de l'adresse de la page
     * @param index  la place du bloc formulaire dans la page
     * @param saisie ce que le formulaire envoie
     * @param compte la personne connectee, ou null
     * @param model  le modele, si la page doit etre reaffichee avec les erreurs
     * @param flash  pour le message de remerciement
     * @return la page, avec le remerciement sous le formulaire
     */
    @PostMapping("/{chemin}/formulaire/{index}")
    public String envoyer(@PathVariable String slug, @PathVariable String chemin, @PathVariable int index,
                          @RequestParam Map<String, String> saisie, @AuthenticationPrincipal CompteConnecte compte,
                          Model model, RedirectAttributes flash) {
        try {
            String merci = sitePublic.envoyer(slug, chemin, index, saisie, numero(compte));
            flash.addFlashAttribute("merci", merci);
            flash.addFlashAttribute("merciIndex", index);
        } catch (StudioService.SaisieInvalide refus) {
            SitePublicService.Refus aReafficher = new SitePublicService.Refus(index, refus.getChamps(),
                    refus.getMessage());
            model.addAttribute("vue", sitePublic.page(slug, chemin, numero(compte), aReafficher));
            return "public/page";
        }
        return "redirect:/s/" + slug + "/" + chemin + "#bloc-" + index;
    }

    /**
     * Le numero du compte connecte.
     *
     * @param compte la personne connectee, ou null
     * @return son numero, ou null pour un visiteur
     */
    private static Long numero(CompteConnecte compte) {
        return compte == null ? null : compte.getId();
    }
}
