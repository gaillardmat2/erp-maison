package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AppService;
import fr.erpmaison.service.StudioService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * L'accueil : le lanceur d'apps de l'organisation courante, et le passage
 * d'une organisation a une autre.
 */
@Controller
public class AccueilController {

    private final Droits droits;
    private final AppService apps;
    private final StudioService studio;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits pour retrouver la personne connectee et son organisation
     * @param apps   pour lire les apps du lanceur
     * @param studio pour lire les apps creees avec le Studio
     */
    public AccueilController(Droits droits, AppService apps, StudioService studio) {
        this.droits = droits;
        this.apps = apps;
        this.studio = studio;
    }

    /**
     * Affiche l'accueil : les tuiles des apps de l'organisation courante.
     *
     * @param compte la personne connectee
     * @param model  le modele de la page, que l'on remplit
     * @return le gabarit accueil.html
     * @throws AccesRefuse si le compte n'existe plus
     */
    @GetMapping("/")
    public String accueil(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        // Verifie que le compte existe encore (sinon : AccesRefuse).
        // Un compte au mot de passe provisoire n'arrive jamais ici : son mot de
        // passe est tire au hasard, il ne peut donc pas se connecter avant
        // d'avoir suivi le lien de son invitation.
        droits.utilisateur(compte);
        Membre moi = droits.membreCourantOuRien(compte);
        model.addAttribute("apps", moi == null ? List.of() : apps.appsDe(moi.getOrganisation()));
        model.addAttribute("appsStudio", moi == null ? List.of() : studio.appsDe(moi.getOrganisation()));
        return "accueil";
    }

    /**
     * Recoit le selecteur d'organisation du haut de page : change
     * l'organisation courante puis revient a l'accueil.
     *
     * @param compte la personne connectee
     * @param id     l'identifiant de l'organisation choisie
     * @return une redirection vers l'accueil
     * @throws AccesRefuse si la personne n'est pas membre de cette organisation
     */
    @PostMapping("/organisation/choisir")
    public String choisir(@AuthenticationPrincipal CompteConnecte compte, @RequestParam Long id) {
        droits.choisir(compte, id);
        return "redirect:/";
    }
}
