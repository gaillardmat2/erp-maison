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

    /** Le titre de la fenetre d'erreur (« Action impossible »). */
    private final String titre;
    /** Le code HTTP renvoye au navigateur (400, 403, 404, 410). */
    private final HttpStatus statut;

    /**
     * Cree l'erreur la plus courante, « Action impossible » (code HTTP 400).
     *
     * @param message l'explication affichee a la personne, en francais clair
     */
    public ErreurMetier(String message) {
        this("Action impossible", message, HttpStatus.BAD_REQUEST);
    }

    /**
     * Constructeur complet, utilise par les sous-classes (AccesRefuse,
     * Introuvable, LienInvalide) pour choisir leur propre titre et code HTTP.
     *
     * @param titre   le titre de la fenetre d'erreur
     * @param message l'explication affichee a la personne
     * @param statut  le code HTTP renvoye au navigateur
     */
    protected ErreurMetier(String titre, String message, HttpStatus statut) {
        super(message);
        this.titre = titre;
        this.statut = statut;
    }

    /** @return le titre de la fenetre d'erreur */
    public String getTitre() {
        return titre;
    }

    /** @return le code HTTP renvoye au navigateur (400, 403, 404 ou 410) */
    public HttpStatus getStatut() {
        return statut;
    }
}
