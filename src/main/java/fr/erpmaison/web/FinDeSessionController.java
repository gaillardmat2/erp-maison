package fr.erpmaison.web;

import fr.erpmaison.securite.ClientsConnus;
import fr.erpmaison.securite.CompteConnecte;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * La page « fin de session », ouverte par une app (Presences) quand quelqu'un
 * s'y deconnecte apres etre entre par la connexion unique.
 *
 * <p>Pourquoi : se deconnecter de Presences ne ferme pas la session de l'ERP.
 * Sur l'ordinateur partage du club, la personne suivante qui cliquerait
 * « Se connecter avec l'ERP » entrerait sous le compte precedent. Cette page
 * propose donc de fermer aussi la session de l'ERP, ou de la garder.</p>
 */
@Controller
public class FinDeSessionController {

    private final ClientsConnus clients;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param clients les apps connues, pour ne renvoyer que vers l'une d'elles
     */
    public FinDeSessionController(ClientsConnus clients) {
        this.clients = clients;
    }

    /**
     * Affiche le choix « se deconnecter aussi de l'ERP » ou « garder la session ».
     *
     * @param compte la personne connectee a l'ERP, ou null si elle ne l'est plus
     * @param app    l'identifiant de l'app qui envoie ici (« presences »)
     * @param model  recoit « retour » (la page de connexion de l'app), « app »
     *               (renvoye a la deconnexion pour revenir a l'app) et « nomApp »
     * @return la page fin-de-session.html ; ou, si personne n'est connecte a
     *         l'ERP, directement le retour vers l'app (rien a fermer)
     */
    @GetMapping("/fin-de-session")
    public String finDeSession(@AuthenticationPrincipal CompteConnecte compte,
                               @RequestParam(name = "app", required = false) String app, Model model) {
        String retour = clients.pageDeConnexion(app).orElse(null);
        if (compte == null) {
            return "redirect:" + (retour == null ? "/connexion" : retour);
        }
        model.addAttribute("retour", retour == null ? "/" : retour);
        model.addAttribute("app", retour == null ? "" : app);
        model.addAttribute("nomApp", retour == null ? "l'application" : "Présences");
        return "fin-de-session";
    }
}
