package fr.erpmaison.erreur;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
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

    /** Ecrit dans les journaux du serveur (visibles sur Render), pas a l'ecran. */
    private static final Logger LOG = LoggerFactory.getLogger(GestionErreurs.class);

    /**
     * Appelee par Spring quand une page lance une {@link ErreurMetier} (ou une
     * de ses sous-classes) : on montre son titre et son message tels quels.
     *
     * @param erreur  l'erreur lancee
     * @param requete la requete qui a echoue (pour retrouver la page precedente)
     * @param flash   de quoi transmettre le message a la page vers laquelle on
     *                redirige
     * @return une redirection vers la page precedente, ou la page d'erreur
     */
    @ExceptionHandler(ErreurMetier.class)
    public ModelAndView erreurMetier(ErreurMetier erreur, HttpServletRequest requete,
                                     RedirectAttributes flash) {
        return repondre(erreur.getTitre(), erreur.getMessage(), erreur.getStatut(), requete, flash);
    }

    /**
     * Une demande mal formee : un parametre manque, ou n'a pas le bon type
     * (« abc » la ou un numero est attendu, une sorte de champ inconnue...).
     * Les ecrans ne produisent pas ce cas ; il vient d'une adresse tapee a la
     * main ou d'un formulaire trafique. Reponse 400, sans alerte dans les
     * journaux (ce n'est pas une panne).
     *
     * @param requete la requete fautive
     * @param flash   pour le message, si l'on renvoie vers la page precedente
     * @return la page precedente avec la fenetre d'erreur, ou la page d'erreur
     */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ModelAndView demandeMalFormee(HttpServletRequest requete, RedirectAttributes flash) {
        return repondre("Demande incomplète", "Un renseignement manque ou n'a pas la bonne forme. Réessayez depuis l'écran.",
                HttpStatus.BAD_REQUEST, requete, flash);
    }

    /**
     * Appelee par Spring quand l'adresse demandee ne correspond a aucune page
     * ni a aucun fichier (CSS, image...) : erreur 404.
     *
     * @param requete la requete qui a echoue
     * @param flash   de quoi transmettre le message apres une redirection
     * @return une redirection vers la page precedente, ou la page d'erreur
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ModelAndView pageInconnue(HttpServletRequest requete, RedirectAttributes flash) {
        return repondre("Page introuvable", "Cette adresse ne mène à aucune page de l'ERP.",
                HttpStatus.NOT_FOUND, requete, flash);
    }

    /**
     * Appelee par Spring pour toute autre erreur, imprevue (un bug, la base
     * injoignable...). La trace complete part dans les journaux du serveur ;
     * la personne ne voit qu'un message general (erreur 500).
     *
     * @param erreur  l'erreur imprevue
     * @param requete la requete qui a echoue
     * @param flash   de quoi transmettre le message apres une redirection
     * @return une redirection vers la page precedente, ou la page d'erreur
     */
    @ExceptionHandler(Exception.class)
    public ModelAndView imprevue(Exception erreur, HttpServletRequest requete, RedirectAttributes flash) {
        LOG.error("Erreur imprévue sur {} {}", requete.getMethod(), requete.getRequestURI(), erreur);
        return repondre("Oups, quelque chose a coincé",
                "L'action n'a pas pu aboutir. Réessayez ; si cela recommence, signalez-le à "
                        + "l'administrateur en indiquant l'heure et ce que vous faisiez.",
                HttpStatus.INTERNAL_SERVER_ERROR, requete, flash);
    }

    /**
     * Fabrique la reponse commune aux trois cas ci-dessus. Si l'on connait la
     * page precedente, on y renvoie la personne avec le titre et le message
     * en « attributs flash » (ils survivent a une seule redirection) ; la
     * fenetre d'erreur s'ouvre alors par-dessus cette page. Sinon, on affiche
     * la page error.html avec le bon code HTTP.
     *
     * @param titre   le titre de la fenetre d'erreur
     * @param message l'explication affichee
     * @param statut  le code HTTP, utilise seulement pour la page error.html
     * @param requete la requete qui a echoue
     * @param flash   de quoi transmettre titre et message apres la redirection
     * @return la redirection ou la page d'erreur
     */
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
     * Retrouve la page d'ou vient la requete, grace a l'en-tete {@code Referer}
     * envoye par le navigateur. On ne la garde que si elle est sur ce site et
     * differente de la page qui vient d'echouer (sinon on tournerait en rond).
     * Pas « private » pour que les tests puissent l'appeler.
     *
     * @param requete la requete qui a echoue
     * @return le chemin de la page precedente (avec ses parametres, par exemple
     *         « /o/club/membres?page=2 »), ou null s'il n'y en a pas d'utilisable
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
