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

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getEmailProprietaire() {
        return emailProprietaire;
    }

    public void setEmailProprietaire(String emailProprietaire) {
        this.emailProprietaire = emailProprietaire;
    }

    public String getNomProprietaire() {
        return nomProprietaire;
    }

    public void setNomProprietaire(String nomProprietaire) {
        this.nomProprietaire = nomProprietaire;
    }
}
