package fr.erpmaison.erreur;

import org.springframework.http.HttpStatus;

/** La personne connectee n'a pas le droit de faire ceci. */
public class AccesRefuse extends ErreurMetier {

    public AccesRefuse(String message) {
        super("Accès refusé", message, HttpStatus.FORBIDDEN);
    }
}
