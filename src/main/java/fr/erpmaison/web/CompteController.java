package fr.erpmaison.web;

import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.CompteService;
import fr.erpmaison.web.formulaire.ChangementMotDePasse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** « Mon compte » : changer son mot de passe. */
@Controller
public class CompteController {

    private final Droits droits;
    private final CompteService comptes;

    public CompteController(Droits droits, CompteService comptes) {
        this.droits = droits;
        this.comptes = comptes;
    }

    @GetMapping("/compte")
    public String compte(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        model.addAttribute("utilisateur", droits.utilisateur(compte));
        model.addAttribute("formulaire", new ChangementMotDePasse());
        model.addAttribute("longueurMinimale", CompteService.LONGUEUR_MINIMALE);
        return "compte";
    }

    @PostMapping("/compte/mot-de-passe")
    public String changer(@AuthenticationPrincipal CompteConnecte compte,
                          @ModelAttribute ChangementMotDePasse formulaire, RedirectAttributes flash) {
        comptes.changerMotDePasse(droits.utilisateur(compte), formulaire.getActuel(),
                formulaire.getNouveau(), formulaire.getConfirmation());
        flash.addFlashAttribute("info", "Mot de passe changé.");
        return "redirect:/";
    }
}
