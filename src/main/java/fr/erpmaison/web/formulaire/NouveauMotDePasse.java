package fr.erpmaison.web.formulaire;

/**
 * Le formulaire « Choisir mon mot de passe », ouvert par un lien recu par
 * e-mail (invitation ou mot de passe oublie). Les regles sont dans
 * CompteService.definirMotDePasse.
 */
public class NouveauMotDePasse {

    private String motDePasse;
    private String confirmation;

    // ----------------------------------------------------------- accesseurs

    /** @return le mot de passe choisi */
    public String getMotDePasse() {
        return motDePasse;
    }

    /**
     * Remplit le mot de passe choisi. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param motDePasse le mot de passe choisi
     */
    public void setMotDePasse(String motDePasse) {
        this.motDePasse = motDePasse;
    }

    /** @return le mot de passe, tape une seconde fois */
    public String getConfirmation() {
        return confirmation;
    }

    /**
     * Remplit le mot de passe, tape une seconde fois. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param confirmation le mot de passe, tape une seconde fois
     */
    public void setConfirmation(String confirmation) {
        this.confirmation = confirmation;
    }
}
