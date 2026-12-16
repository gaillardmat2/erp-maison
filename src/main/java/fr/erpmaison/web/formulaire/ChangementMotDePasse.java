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

    public String getActuel() {
        return actuel;
    }

    public void setActuel(String actuel) {
        this.actuel = actuel;
    }

    public String getNouveau() {
        return nouveau;
    }

    public void setNouveau(String nouveau) {
        this.nouveau = nouveau;
    }

    public String getConfirmation() {
        return confirmation;
    }

    public void setConfirmation(String confirmation) {
        this.confirmation = confirmation;
    }
}
