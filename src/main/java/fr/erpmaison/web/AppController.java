package fr.erpmaison.web;

import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AppService;
import fr.erpmaison.web.formulaire.NouvelleApp;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Les apps du lanceur de l'organisation courante. Reserve aux administrateurs. */
@Controller
@RequestMapping("/apps")
public class AppController {

    private final Droits droits;
    private final AppService apps;

    public AppController(Droits droits, AppService apps) {
        this.droits = droits;
        this.apps = apps;
    }

    @GetMapping
    public String liste(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.administrateur(compte);
        NouvelleApp formulaire = new NouvelleApp();
        formulaire.setCouleur(Couleurs.BLEU);
        remplir(model, moi, formulaire);
        return "apps";
    }

    @PostMapping
    public String ajouter(@AuthenticationPrincipal CompteConnecte compte,
                          @Valid @ModelAttribute("formulaire") NouvelleApp formulaire,
                          BindingResult erreurs, Model model, RedirectAttributes flash) {
        Membre moi = droits.administrateur(compte);
        if (erreurs.hasErrors()) {
            remplir(model, moi, formulaire);
            return "apps";
        }
        apps.ajouter(moi, formulaire.getNom(), formulaire.getDescription(), formulaire.getAdresse(),
                formulaire.getCouleur());
        flash.addFlashAttribute("info", "« " + formulaire.getNom().trim() + " » est dans le lanceur.");
        return "redirect:/apps";
    }

    @PostMapping("/{id}/retrait")
    public String retirer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                          RedirectAttributes flash) {
        apps.retirer(droits.administrateur(compte), id);
        flash.addFlashAttribute("info", "App retirée du lanceur.");
        return "redirect:/apps";
    }

    private void remplir(Model model, Membre moi, NouvelleApp formulaire) {
        model.addAttribute("apps", apps.appsDe(moi.getOrganisation()));
        model.addAttribute("couleurs", Couleurs.TOUTES);
        model.addAttribute("formulaire", formulaire);
    }
}
