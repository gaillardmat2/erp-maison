package fr.erpmaison.web;

import fr.erpmaison.securite.CompteConnecte;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

/**
 * La page de connexion, et la page affichee quand Spring Security refuse
 * l'acces a une adresse (/organisations pour qui n'est pas super-administrateur).
 *
 * <p>Le formulaire de connexion lui-meme est traite par Spring Security
 * (voir ConfigSecurite) : aucune methode ici ne verifie de mot de passe.</p>
 */
@Controller
public class ConnexionController {

    /**
     * Affiche la page de connexion, ou renvoie a l'accueil qui est deja connecte.
     *
     * @param compte la personne connectee, ou null
     * @return le gabarit connexion.html, ou une redirection vers l'accueil
     */
    @GetMapping("/connexion")
    public String connexion(@AuthenticationPrincipal CompteConnecte compte) {
        if (compte != null) {
            return "redirect:/";
        }
        return "connexion";
    }

    /**
     * La page que Spring Security affiche quand il refuse une adresse (voir
     * {@code accessDeniedPage} dans ConfigSecurite). Elle reutilise la page
     * d'erreur, avec le code HTTP 403.
     *
     * @return la page error.html, avec son titre et son message
     */
    @RequestMapping("/acces-refuse")
    public ModelAndView accesRefuse() {
        ModelAndView page = new ModelAndView("error");
        page.addObject("erreurTitre", "Accès refusé");
        page.addObject("erreurMessage", "Cette page est réservée à l'administration de la plateforme.");
        page.setStatus(HttpStatus.FORBIDDEN);
        return page;
    }
}
