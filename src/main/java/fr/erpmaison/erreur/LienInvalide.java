package fr.erpmaison.erreur;

import org.springframework.http.HttpStatus;

/** Un lien recu par e-mail qui a expire, a deja servi, ou n'a jamais existe. */
public class LienInvalide extends ErreurMetier {

    public LienInvalide(String message) {
        super("Lien plus valable", message, HttpStatus.GONE);
    }
}
