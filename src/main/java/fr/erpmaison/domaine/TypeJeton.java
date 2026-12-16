package fr.erpmaison.domaine;

import java.time.Duration;

/**
 * A quoi sert un lien envoye par e-mail, et combien de temps il reste valable.
 */
public enum TypeJeton {

    /** Rejoindre une organisation en choisissant son mot de passe : 7 jours. */
    INVITATION(Duration.ofDays(7)),

    /** Choisir un nouveau mot de passe apres « Mot de passe oublie ? » : 1 heure. */
    REINITIALISATION(Duration.ofHours(1));

    /** Combien de temps le lien reste valable apres son envoi. */
    private final Duration duree;

    /**
     * Constructeur appele par Java pour chaque valeur de l'enum (INVITATION,
     * REINITIALISATION), avec la duree ecrite entre parentheses.
     *
     * @param duree combien de temps un lien de ce type reste valable
     */
    TypeJeton(Duration duree) {
        this.duree = duree;
    }

    /** @return combien de temps un lien de ce type reste valable apres son envoi */
    public Duration getDuree() {
        return duree;
    }
}
