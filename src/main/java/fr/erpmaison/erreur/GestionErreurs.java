package fr.erpmaison.erreur;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;

/**
 * Ce qui se passe quand une page echoue.
 *
 * <p>Dans tous les cas, une fenetre explique ce qui s'est passe, et la fermer
 * laisse la personne sur la page d'ou elle venait :</p>
 * <ol>
 *   <li>si l'on connait la page precedente (en-tete {@code Referer}, sur le
 *       meme site), on y retourne et la fenetre s'ouvre par-dessus ;</li>
 *   <li>sinon, on affiche la page d'erreur ({@code error.html}), dont le
 *       bouton ramene a la page precedente du navigateur.</li>
 * </ol>
 * Une erreur imprevue est ecrite dans les journaux du serveur avec sa trace ;
 * la personne, elle, ne voit qu'un message clair.
 */
@ControllerAdvice
public class GestionErreurs {

    private static final Logger LOG = LoggerFactory.getLogger(GestionErreurs.class);

    @ExceptionHandler(ErreurMetier.class)
    public ModelAndView erreurMetier(ErreurMetier erreur, HttpServletRequest requete,
                                     RedirectAttributes flash) {
        return repondre(erreur.getTitre(), erreur.getMessage(), erreur.getStatut(), requete, flash);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ModelAndView pageInconnue(HttpServletRequest requete, RedirectAttributes flash) {
        return repondre("Page introuvable", "Cette adresse ne mène à aucune page de l'ERP.",
                HttpStatus.NOT_FOUND, requete, flash);
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView imprevue(Exception erreur, HttpServletRequest requete, RedirectAttributes flash) {
        LOG.error("Erreur imprévue sur {} {}", requete.getMethod(), requete.getRequestURI(), erreur);
        return repondre("Oups, quelque chose a coincé",
                "L'action n'a pas pu aboutir. Réessayez ; si cela recommence, signalez-le à "
                        + "l'administrateur en indiquant l'heure et ce que vous faisiez.",
                HttpStatus.INTERNAL_SERVER_ERROR, requete, flash);
    }

    private ModelAndView repondre(String titre, String message, HttpStatus statut,
                                  HttpServletRequest requete, RedirectAttributes flash) {
        String precedente = pagePrecedente(requete);
        if (precedente != null) {
            flash.addFlashAttribute("erreurTitre", titre);
            flash.addFlashAttribute("erreurMessage", message);
            return new ModelAndView("redirect:" + precedente);
        }
        ModelAndView page = new ModelAndView("error");
        page.addObject("erreurTitre", titre);
        page.addObject("erreurMessage", message);
        page.setStatus(statut);
        return page;
    }

    /**
     * La page d'ou vient la requete, si elle est sur ce site et differente de
     * la page qui vient d'echouer (sinon on tournerait en rond).
     */
    static String pagePrecedente(HttpServletRequest requete) {
        String referer = requete.getHeader("Referer");
        if (referer == null || referer.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(referer);
            if (uri.getHost() != null && !uri.getHost().equalsIgnoreCase(requete.getServerName())) {
                return null;
            }
            String chemin = uri.getRawPath();
            if (chemin == null || chemin.isBlank() || !chemin.startsWith("/")) {
                return null;
            }
            if (chemin.equals(requete.getRequestURI()) && "GET".equals(requete.getMethod())) {
                return null;
            }
            return uri.getRawQuery() == null ? chemin : chemin + "?" + uri.getRawQuery();
        } catch (IllegalArgumentException adresseIllisible) {
            return null;
        }
    }
}
