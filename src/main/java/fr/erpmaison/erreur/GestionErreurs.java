package fr.erpmaison.erreur;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.view.json.MappingJackson2JsonView;

import java.net.URI;
import java.util.Map;
import java.util.stream.Collectors;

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

    // A savoir : ces gestionnaires repondent par une page (HTML), y compris
    // pour l'API des apps (/api) : une 404 ou une 405 la-bas recoit cette page.
    // Les apps ne lisent aujourd'hui que le code (200, 401, 404) ; si un jour
    // elles ont besoin d'un detail, prevoir un @RestControllerAdvice pour le
    // paquet web.api qui reponde en JSON.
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
    // Les deux dernieres : un envoi JSON illisible, ou d'une forme inattendue
    // (Content-Type), vers les vues du Studio. C'est aussi une 400, pas une panne.
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class})
    public ModelAndView demandeMalFormee(HttpServletRequest requete, RedirectAttributes flash) {
        return repondre("Demande incomplète", "Un renseignement manque ou n'a pas la bonne forme. Réessayez depuis l'écran.",
                HttpStatus.BAD_REQUEST, requete, flash);
    }

    /**
     * Une adresse ouverte avec la mauvaise methode : par exemple une adresse
     * de suppression (qui attend un formulaire envoye, POST) tapee a la main
     * dans la barre d'adresse (GET). Comme ailleurs, on renvoie vers la page
     * precedente si on la connait ; sinon, page d'erreur avec le code 405.
     * Pas d'alerte dans les journaux. L'en-tete « Allow », exige par la norme
     * HTTP pour une 405, liste les methodes acceptees (ici « POST ») ; il est
     * aussi pose en cas de redirection, ou il ne gene pas.
     *
     * @param erreur  l'erreur, qui connait les methodes acceptees
     * @param requete la requete fautive
     * @param reponse la reponse, pour y ecrire l'en-tete Allow
     * @param flash   pour le message, si l'on renvoie vers la page precedente
     * @return la page precedente avec la fenetre d'erreur, ou la page d'erreur
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ModelAndView mauvaiseMethode(HttpRequestMethodNotSupportedException erreur, HttpServletRequest requete,
                                        HttpServletResponse reponse, RedirectAttributes flash) {
        if (erreur.getSupportedHttpMethods() != null) {
            reponse.setHeader("Allow", erreur.getSupportedHttpMethods().stream()
                    .map(HttpMethod::name).collect(Collectors.joining(", ")));
        }
        return repondre("Action impossible ici", "Cette adresse s'utilise depuis un bouton de l'écran, pas directement.",
                HttpStatus.METHOD_NOT_ALLOWED, requete, flash);
    }

    /**
     * Un fichier envoye enorme (plus de 10 Mo, reglage spring.servlet.multipart
     * dans application.yml) : Spring le refuse avant meme d'appeler la page.
     * Reponse 400 avec une explication. (Entre 2 et 10 Mo, c'est SiteService
     * qui refuse, avec son propre message.)
     *
     * @param requete la requete refusee
     * @param flash   pour le message, si l'on renvoie vers la page precedente
     * @return la page precedente avec la fenetre d'erreur, ou la page d'erreur
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ModelAndView fichierTropLourd(HttpServletRequest requete, RedirectAttributes flash) {
        return repondre("Fichier trop lourd", "Ce fichier est bien trop lourd : une image fait 2 Mo au plus.",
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
     * Fabrique la reponse commune a tous les cas ci-dessus. Si l'on connait la
     * page precedente, on y renvoie la personne avec le titre et le message
     * en « attributs flash » (ils survivent a une seule redirection) ; la
     * fenetre d'erreur s'ouvre alors par-dessus cette page. Sinon, on affiche
     * la page error.html avec le bon code HTTP. Sous /api, ou si la demande
     * annonce qu'elle attend du JSON (en-tete Accept), la reponse est du JSON
     * ({"erreur": ..., "message": ...}) : c'est un programme qui lit.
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
        String accepte = requete.getHeader("Accept");
        if (requete.getRequestURI().startsWith("/api/") || (accepte != null && accepte.contains("application/json"))) {
            // Un programme qui appelle (l'API sous /api, ou un script d'une page
            // de l'ERP, comme la grille du Studio, qui demande du JSON) : il
            // attend du JSON, pas une page ni une redirection.
            ModelAndView json = new ModelAndView(new MappingJackson2JsonView(),
                    Map.of("erreur", titre, "message", message));
            json.setStatus(statut);
            return json;
        }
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
