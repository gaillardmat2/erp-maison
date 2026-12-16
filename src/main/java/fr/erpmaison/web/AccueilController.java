package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AppService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * L'accueil : le lanceur d'apps de l'organisation courante, et le passage
 * d'une organisation a une autre.
 */
@Controller
public class AccueilController {

    private final Droits droits;
    private final AppService apps;

    public AccueilController(Droits droits, AppService apps) {
        this.droits = droits;
        this.apps = apps;
    }

    @GetMapping("/")
    public String accueil(@AuthenticationPrincipal CompteConnecte compte, Model model,
                          RedirectAttributes flash) {
        Utilisateur utilisateur = droits.utilisateur(compte);
        if (utilisateur.isMotDePasseProvisoire()) {
            flash.addFlashAttribute("info",
                    "Bienvenue ! Choisissez d'abord votre propre mot de passe.");
            return "redirect:/compte";
        }
        Membre moi = droits.membreCourantOuRien(compte);
        model.addAttribute("apps", moi == null ? List.of() : apps.appsDe(moi.getOrganisation()));
        return "accueil";
    }

    @PostMapping("/organisation/choisir")
    public String choisir(@AuthenticationPrincipal CompteConnecte compte, @RequestParam Long id) {
        droits.choisir(compte, id);
        return "redirect:/";
    }
}
