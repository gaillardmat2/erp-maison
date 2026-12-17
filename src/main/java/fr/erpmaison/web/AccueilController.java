package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AppService;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.SiteService;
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
    private final AccesStudioService acces;
    private final SiteService sites;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits pour retrouver la personne connectee et son organisation
     * @param apps   pour lire les apps du lanceur
     * @param acces  pour lire les apps du Studio que la personne peut voir
     * @param sites  pour savoir si la personne peut modifier le site
     */
    public AccueilController(Droits droits, AppService apps, AccesStudioService acces, SiteService sites) {
        this.droits = droits;
        this.apps = apps;
        this.acces = acces;
        this.sites = sites;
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
        // Seulement les apps du Studio que cette personne a le droit de voir.
        model.addAttribute("appsStudio", moi == null ? List.of()
                : acces.visibles(moi).stream().map(AccesStudioService.AppVisible::app).toList());
        // La tuile « Site web » : pour les administrateurs et les editeurs choisis.
        model.addAttribute("peutModifierSite", sites.peutModifier(moi));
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
