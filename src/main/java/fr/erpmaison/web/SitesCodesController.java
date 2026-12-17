package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.SiteCode;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.SiteCodeService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Les sites codes de l'organisation (etape 7), pour les proprietaires et
 * administrateurs : inscrire un site, regler ce qu'il peut faire, changer sa
 * cle secrete, le desinscrire. Les regles sont dans {@link SiteCodeService}.
 */
@Controller
@RequestMapping("/sites-codes")
public class SitesCodesController {

    private final Droits droits;
    private final SiteCodeService sitesCodes;
    private final String adressePublique;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits          pour retrouver le membre connecte et verifier son role
     * @param sitesCodes      les regles des sites codes
     * @param adressePublique l'adresse publique de l'ERP, montree au developpeur du site
     */
    public SitesCodesController(Droits droits, SiteCodeService sitesCodes,
                                @Value("${erp.adresse-publique}") String adressePublique) {
        this.droits = droits;
        this.sitesCodes = sitesCodes;
        this.adressePublique = adressePublique.endsWith("/")
                ? adressePublique.substring(0, adressePublique.length() - 1) : adressePublique;
    }

    /**
     * La liste des sites codes, et le formulaire d'inscription.
     *
     * @param compte la personne connectee (administrateur)
     * @param model  le modele de la page
     * @return le gabarit sites-codes/liste.html
     */
    @GetMapping
    public String liste(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        model.addAttribute("sites", sitesCodes.liste(droits.administrateur(compte)));
        return "sites-codes/liste";
    }

    /**
     * Inscrit un site code, puis ouvre sa page en montrant sa cle une seule fois.
     *
     * @param compte la personne connectee (administrateur)
     * @param nom    le nom du site
     * @param flash  pour la cle et le message affiches ensuite
     * @return la page du nouveau site
     */
    @PostMapping
    public String inscrire(@AuthenticationPrincipal CompteConnecte compte, @RequestParam String nom,
                           RedirectAttributes flash) {
        SiteCodeService.Cle cle = sitesCodes.inscrire(droits.administrateur(compte), nom);
        flash.addFlashAttribute("cleSecrete", cle.secret());
        flash.addFlashAttribute("info", "Site « " + cle.siteCode().getNom() + " » inscrit.");
        return "redirect:/sites-codes/" + cle.siteCode().getId();
    }

    /**
     * La page d'un site code : identifiant, reglages, apps permises.
     *
     * @param compte la personne connectee (administrateur)
     * @param id     le numero du site code
     * @param model  le modele de la page
     * @return le gabarit sites-codes/site.html
     */
    @GetMapping("/{id}")
    public String site(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id, Model model) {
        Membre admin = droits.administrateur(compte);
        SiteCode site = sitesCodes.siteCode(admin, id);
        model.addAttribute("site", site);
        model.addAttribute("droitsApps", sitesCodes.droitsApps(admin, id));
        model.addAttribute("adresseErp", adressePublique);
        return "sites-codes/site";
    }

    /**
     * Enregistre les reglages d'un site code.
     *
     * @param compte          la personne connectee (administrateur)
     * @param id              le numero du site code
     * @param nom             son nom
     * @param adresseRetour   l'adresse de retour apres la connexion (vide : pas de connexion)
     * @param pageDeconnexion la page apres la deconnexion (facultative)
     * @param annuaire        present si la case « annuaire » est cochee
     * @param flash           pour le message affiche ensuite
     * @return la page du site
     */
    @PostMapping("/{id}/reglages")
    public String regler(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                         @RequestParam String nom, @RequestParam(required = false) String adresseRetour,
                         @RequestParam(required = false) String pageDeconnexion,
                         @RequestParam(required = false) String annuaire, RedirectAttributes flash) {
        sitesCodes.regler(droits.administrateur(compte), id, nom, adresseRetour, pageDeconnexion, annuaire != null);
        flash.addFlashAttribute("info", "Réglages enregistrés.");
        return "redirect:/sites-codes/" + id;
    }

    /**
     * Change les droits du site sur une app du Studio.
     *
     * @param compte la personne connectee (administrateur)
     * @param id     le numero du site code
     * @param appId  le numero de l'app
     * @param lire   present si « lire » est coche
     * @param ecrire present si « creer » est coche
     * @param flash  pour le message affiche ensuite
     * @return la page du site
     */
    @PostMapping("/{id}/apps/{appId}")
    public String droitsApp(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                            @PathVariable Long appId, @RequestParam(required = false) String lire,
                            @RequestParam(required = false) String ecrire, RedirectAttributes flash) {
        sitesCodes.changerDroits(droits.administrateur(compte), id, appId, lire != null, ecrire != null);
        flash.addFlashAttribute("info", "Droits sur l'app enregistrés.");
        return "redirect:/sites-codes/" + id + "#apps";
    }

    /**
     * Fabrique une nouvelle cle secrete et la montre une seule fois.
     *
     * @param compte la personne connectee (administrateur)
     * @param id     le numero du site code
     * @param flash  pour la cle et le message affiches ensuite
     * @return la page du site
     */
    @PostMapping("/{id}/cle")
    public String changerCle(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                             RedirectAttributes flash) {
        SiteCodeService.Cle cle = sitesCodes.changerCle(droits.administrateur(compte), id);
        flash.addFlashAttribute("cleSecrete", cle.secret());
        flash.addFlashAttribute("info", "Nouvelle clé créée : l'ancienne ne fonctionne plus.");
        return "redirect:/sites-codes/" + id;
    }

    /**
     * Desinscrit un site code.
     *
     * @param compte la personne connectee (administrateur)
     * @param id     le numero du site code
     * @param flash  pour le message affiche ensuite
     * @return la liste des sites codes
     */
    @PostMapping("/{id}/suppression")
    public String supprimer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                            RedirectAttributes flash) {
        sitesCodes.supprimer(droits.administrateur(compte), id);
        flash.addFlashAttribute("info", "Site codé désinscrit : il n'a plus accès à l'ERP.");
        return "redirect:/sites-codes";
    }
}
