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

    private final Duration duree;

    TypeJeton(Duration duree) {
        this.duree = duree;
    }

    public Duration getDuree() {
        return duree;
    }
}
