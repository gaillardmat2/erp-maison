package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.NiveauAcces;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AccesStudioService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * La page « Qui a accès » d'une app du Studio (proprietaires et
 * administrateurs) : le niveau general des membres, et les personnes
 * choisies qui recoivent plus. Les regles sont dans {@link AccesStudioService}.
 */
@Controller
@RequestMapping("/studio/apps/{id}/acces")
public class StudioAccesController {

    private final Droits droits;
    private final AccesStudioService acces;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits pour retrouver le membre connecte et verifier son role
     * @param acces  les regles d'acces aux apps du Studio
     */
    public StudioAccesController(Droits droits, AccesStudioService acces) {
        this.droits = droits;
        this.acces = acces;
    }

    /**
     * Affiche la page : le reglage general, puis un tableau des simples membres.
     *
     * @param compte la personne connectee (proprietaire ou administrateur)
     * @param id     le numero de l'app
     * @param model  le modele de la page
     * @return le gabarit studio/acces.html
     */
    @GetMapping
    public String page(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id, Model model) {
        Membre admin = droits.administrateur(compte);
        StudioApp app = acces.pourVoir(admin, id);
        model.addAttribute("app", app);
        model.addAttribute("niveaux", NiveauAcces.values());
        // Un acces particulier ne peut que donner plus : VOIR ou MODIFIER.
        model.addAttribute("niveauxParticuliers", List.of(NiveauAcces.VOIR, NiveauAcces.MODIFIER));
        model.addAttribute("lignes", acces.tableau(admin, app));
        return "studio/acces";
    }

    /**
     * Change le niveau general de tous les simples membres.
     *
     * @param compte la personne connectee (proprietaire ou administrateur)
     * @param id     le numero de l'app
     * @param niveau le nouveau niveau : AUCUN, VOIR ou MODIFIER
     * @param flash  pour le message affiche ensuite
     * @return la page « Qui a accès »
     */
    @PostMapping
    public String changerNiveauGeneral(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                       @RequestParam NiveauAcces niveau, RedirectAttributes flash) {
        acces.changerNiveauGeneral(droits.administrateur(compte), id, niveau);
        flash.addFlashAttribute("info", "Réglage général enregistré : « " + niveau.getLibelle() + " ».");
        return "redirect:/studio/apps/" + id + "/acces";
    }

    /**
     * Donne un acces particulier a une personne, ou le lui retire.
     *
     * @param compte   la personne connectee (proprietaire ou administrateur)
     * @param id       le numero de l'app
     * @param membreId le numero du membre choisi
     * @param niveau   VOIR ou MODIFIER ; vide pour revenir au reglage general
     *                 (Spring change une valeur vide en null)
     * @param flash    pour le message affiche ensuite
     * @return la page « Qui a accès »
     */
    @PostMapping("/{membreId}")
    public String changerAccesParticulier(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                          @PathVariable Long membreId,
                                          @RequestParam(required = false) NiveauAcces niveau,
                                          RedirectAttributes flash) {
        acces.changerAccesParticulier(droits.administrateur(compte), id, membreId, niveau);
        flash.addFlashAttribute("info", "Accès mis à jour.");
        return "redirect:/studio/apps/" + id + "/acces";
    }
}
