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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits  pour relire le compte connecte
     * @param comptes pour changer le mot de passe
     */
    public CompteController(Droits droits, CompteService comptes) {
        this.droits = droits;
        this.comptes = comptes;
    }

    /**
     * Affiche la page « Mon compte », avec le formulaire vide.
     *
     * @param compte la personne connectee
     * @param model  le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (compte.html)
     * @throws AccesRefuse si le compte n'existe plus
     */
    @GetMapping("/compte")
    public String compte(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        model.addAttribute("utilisateur", droits.utilisateur(compte));
        model.addAttribute("formulaire", new ChangementMotDePasse());
        model.addAttribute("longueurMinimale", CompteService.LONGUEUR_MINIMALE);
        return "compte";
    }

    /**
     * Recoit le formulaire « Changer mon mot de passe ». En cas de succes,
     * renvoie a l'accueil avec un message ; en cas d'erreur, GestionErreurs
     * ramene sur la page « Mon compte » avec la fenetre d'erreur.
     *
     * @param compte     la personne connectee
     * @param formulaire les trois champs remplis par la personne
     * @param flash      pour le message affiche apres la redirection
     * @return une redirection vers l'accueil
     * @throws ErreurMetier si le mot de passe actuel est faux ou si le nouveau
     *         ne respecte pas les regles
     */
    @PostMapping("/compte/mot-de-passe")
    public String changer(@AuthenticationPrincipal CompteConnecte compte,
                          @ModelAttribute ChangementMotDePasse formulaire, RedirectAttributes flash) {
        comptes.changerMotDePasse(droits.utilisateur(compte), formulaire.getActuel(),
                formulaire.getNouveau(), formulaire.getConfirmation());
        flash.addFlashAttribute("info", "Mot de passe changé.");
        return "redirect:/";
    }
}
