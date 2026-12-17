package fr.erpmaison.web.api;

import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.service.StudioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Les erreurs de l'API (/api/**), en JSON. Un programme qui appelle l'API
 * attend du JSON, pas une page HTML : ce conseil passe donc avant
 * GestionErreurs (qui fabrique des pages) pour les controleurs du paquet
 * web.api. Forme de la reponse :
 * <pre>{"erreur": "Introuvable", "message": "...", "champs": {"c12": "Adresse e-mail invalide."}}</pre>
 * (« champs » seulement pour une fiche refusee).
 */
@RestControllerAdvice(basePackages = "fr.erpmaison.web.api")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ErreursApi {

    private static final Logger LOG = LoggerFactory.getLogger(ErreursApi.class);

    /**
     * Une fiche refusee : un message par champ fautif.
     *
     * @param refus le refus, avec le formulaire et ses erreurs
     * @return 400 avec le message general et les erreurs par champ
     */
    @ExceptionHandler(StudioService.SaisieInvalide.class)
    public ResponseEntity<Map<String, Object>> ficheRefusee(StudioService.SaisieInvalide refus) {
        Map<String, String> champs = new LinkedHashMap<>();
        for (StudioService.ChampSaisi champ : refus.getChamps()) {
            if (champ.erreur() != null) {
                champs.put("c" + champ.champ().getId(), champ.erreur());
            }
        }
        Map<String, Object> corps = corps("Fiche refusée", refus.getMessage());
        corps.put("champs", champs);
        return ResponseEntity.badRequest().body(corps);
    }

    /**
     * Une regle refuse la demande (introuvable, acces refuse, valeur fausse...).
     *
     * @param erreur l'erreur, qui porte son code HTTP
     * @return la reponse avec ce code
     */
    @ExceptionHandler(ErreurMetier.class)
    public ResponseEntity<Map<String, Object>> erreurMetier(ErreurMetier erreur) {
        return ResponseEntity.status(erreur.getStatut()).body(corps(erreur.getTitre(), erreur.getMessage()));
    }

    /**
     * Une demande mal formee : corps qui n'est pas du JSON, numero qui n'est pas un nombre.
     *
     * @return 400
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Map<String, Object>> demandeMalFormee() {
        return ResponseEntity.badRequest().body(corps("Demande mal formée",
                "Le corps doit être un objet JSON, et les numéros des nombres."));
    }

    /**
     * Toute autre erreur. Si Spring la connait (une demande mal faite), on
     * renvoie son code ; sinon elle est imprevue : la trace part dans les
     * journaux, l'appelant ne recoit qu'un message general (500).
     *
     * @param erreur l'erreur imprevue
     * @return 500
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> imprevue(Exception erreur) {
        if (erreur instanceof ErrorResponse reponseSpring) {
            // Une erreur de la demande que Spring connait (parametre manquant,
            // format refuse...) : on garde son code (400, 406...), sans alerte.
            return ResponseEntity.status(reponseSpring.getStatusCode())
                    .body(corps("Demande refusée", erreur.getMessage()));
        }
        LOG.error("Erreur imprévue dans l'API", erreur);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(corps("Erreur imprévue", "La demande n'a pas pu aboutir."));
    }

    /**
     * Le corps commun des reponses d'erreur.
     *
     * @param erreur  le titre de l'erreur
     * @param message l'explication
     * @return un objet JSON a completer
     */
    private static Map<String, Object> corps(String erreur, String message) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("erreur", erreur);
        corps.put("message", message);
        return corps;
    }
}
