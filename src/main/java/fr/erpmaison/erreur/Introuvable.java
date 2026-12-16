package fr.erpmaison.erreur;

import org.springframework.http.HttpStatus;

/**
 * Ce qu'on cherche n'existe pas — ou existe dans une autre organisation, ce
 * qui revient au meme pour la personne connectee : on ne lui dit pas que
 * l'element existe ailleurs.
 */
public class Introuvable extends ErreurMetier {

    /**
     * Cree l'erreur « Introuvable » (code HTTP 404).
     *
     * @param message l'explication affichee a la personne, en francais clair
     */
    public Introuvable(String message) {
        super("Introuvable", message, HttpStatus.NOT_FOUND);
    }
}
