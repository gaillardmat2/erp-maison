package fr.erpmaison.erreur;

import org.springframework.http.HttpStatus;

/** La personne connectee n'a pas le droit de faire ceci. */
public class AccesRefuse extends ErreurMetier {

    /**
     * Cree l'erreur « Acces refuse » (code HTTP 403).
     *
     * @param message l'explication affichee a la personne, en francais clair
     */
    public AccesRefuse(String message) {
        super("Accès refusé", message, HttpStatus.FORBIDDEN);
    }
}
