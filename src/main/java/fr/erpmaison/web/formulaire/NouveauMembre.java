package fr.erpmaison.web.formulaire;

import fr.erpmaison.domaine.RoleOrganisation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Le formulaire « Ajouter un membre ». */
public class NouveauMembre {

    @NotBlank(message = "L'adresse e-mail est obligatoire.")
    @Email(message = "Cette adresse e-mail n'est pas valide.")
    @Size(max = 160, message = "160 caractères au plus.")
    private String email;

    @NotBlank(message = "Le nom est obligatoire.")
    @Size(max = 120, message = "120 caractères au plus.")
    private String nom;

    @NotNull(message = "Choisissez un rôle.")
    private RoleOrganisation role = RoleOrganisation.MEMBRE;

    // ----------------------------------------------------------- accesseurs

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public RoleOrganisation getRole() {
        return role;
    }

    public void setRole(RoleOrganisation role) {
        this.role = role;
    }
}
