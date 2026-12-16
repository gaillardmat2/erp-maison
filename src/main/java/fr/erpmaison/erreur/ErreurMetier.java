package fr.erpmaison.erreur;

import org.springframework.http.HttpStatus;

/**
 * Une action refusee pour une raison qu'on sait expliquer : « Cette adresse
 * e-mail est deja membre de l'organisation ».
 *
 * <p>Le message est ecrit pour etre lu par la personne qui utilise l'ERP : il
 * s'affiche tel quel dans la fenetre d'erreur (voir {@link GestionErreurs}).</p>
 */
public class ErreurMetier extends RuntimeException {

    private final String titre;
    private final HttpStatus statut;

    public ErreurMetier(String message) {
        this("Action impossible", message, HttpStatus.BAD_REQUEST);
    }

    protected ErreurMetier(String titre, String message, HttpStatus statut) {
        super(message);
        this.titre = titre;
        this.statut = statut;
    }

    /** Le titre de la fenetre d'erreur. */
    public String getTitre() {
        return titre;
    }

    /** Le code HTTP renvoye (400, 403, 404). */
    public HttpStatus getStatut() {
        return statut;
    }
}
