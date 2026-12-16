package fr.erpmaison.web.formulaire;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Le formulaire « Nouvelle organisation » (super-administrateur). */
public class NouvelleOrganisation {

    @NotBlank(message = "Donnez un nom à l'organisation.")
    @Size(max = 120, message = "120 caractères au plus.")
    private String nom;

    @NotBlank(message = "L'adresse e-mail du propriétaire est obligatoire.")
    @Email(message = "Cette adresse e-mail n'est pas valide.")
    @Size(max = 160, message = "160 caractères au plus.")
    private String emailProprietaire;

    @NotBlank(message = "Le nom du propriétaire est obligatoire.")
    @Size(max = 120, message = "120 caractères au plus.")
    private String nomProprietaire;

    // ----------------------------------------------------------- accesseurs

    /** @return le nom de l'organisation */
    public String getNom() {
        return nom;
    }

    /**
     * Remplit le nom de l'organisation. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param nom le nom de l'organisation
     */
    public void setNom(String nom) {
        this.nom = nom;
    }

    /** @return l'adresse e-mail du premier proprietaire */
    public String getEmailProprietaire() {
        return emailProprietaire;
    }

    /**
     * Remplit l'adresse e-mail du premier proprietaire. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param emailProprietaire l'adresse e-mail du premier proprietaire
     */
    public void setEmailProprietaire(String emailProprietaire) {
        this.emailProprietaire = emailProprietaire;
    }

    /** @return le nom du premier proprietaire */
    public String getNomProprietaire() {
        return nomProprietaire;
    }

    /**
     * Remplit le nom du premier proprietaire. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param nomProprietaire le nom du premier proprietaire
     */
    public void setNomProprietaire(String nomProprietaire) {
        this.nomProprietaire = nomProprietaire;
    }
}
