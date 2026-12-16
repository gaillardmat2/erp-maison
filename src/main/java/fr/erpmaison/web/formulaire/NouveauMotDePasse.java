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

    public String getMotDePasse() {
        return motDePasse;
    }

    public void setMotDePasse(String motDePasse) {
        this.motDePasse = motDePasse;
    }

    public String getConfirmation() {
        return confirmation;
    }

    public void setConfirmation(String confirmation) {
        this.confirmation = confirmation;
    }
}
