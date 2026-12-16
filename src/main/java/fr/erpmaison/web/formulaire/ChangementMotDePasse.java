package fr.erpmaison.web.formulaire;

/**
 * Le formulaire « Changer mon mot de passe ». Les regles (longueur, deux
 * saisies identiques) sont dans CompteService, pour etre ecrites une seule fois.
 */
public class ChangementMotDePasse {

    private String actuel;
    private String nouveau;
    private String confirmation;

    // ----------------------------------------------------------- accesseurs

    /** @return le mot de passe actuel */
    public String getActuel() {
        return actuel;
    }

    /**
     * Remplit le mot de passe actuel. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param actuel le mot de passe actuel
     */
    public void setActuel(String actuel) {
        this.actuel = actuel;
    }

    /** @return le nouveau mot de passe */
    public String getNouveau() {
        return nouveau;
    }

    /**
     * Remplit le nouveau mot de passe. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param nouveau le nouveau mot de passe
     */
    public void setNouveau(String nouveau) {
        this.nouveau = nouveau;
    }

    /** @return le nouveau mot de passe, tape une seconde fois */
    public String getConfirmation() {
        return confirmation;
    }

    /**
     * Remplit le nouveau mot de passe, tape une seconde fois. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param confirmation le nouveau mot de passe, tape une seconde fois
     */
    public void setConfirmation(String confirmation) {
        this.confirmation = confirmation;
    }
}
