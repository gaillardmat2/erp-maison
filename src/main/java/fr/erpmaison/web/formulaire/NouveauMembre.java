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

    /** @return l'adresse e-mail de la personne a ajouter */
    public String getEmail() {
        return email;
    }

    /**
     * Remplit l'adresse e-mail de la personne a ajouter. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param email l'adresse e-mail de la personne a ajouter
     */
    public void setEmail(String email) {
        this.email = email;
    }

    /** @return le nom de la personne a ajouter */
    public String getNom() {
        return nom;
    }

    /**
     * Remplit le nom de la personne a ajouter. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param nom le nom de la personne a ajouter
     */
    public void setNom(String nom) {
        this.nom = nom;
    }

    /** @return le role qu'elle aura (MEMBRE par defaut) */
    public RoleOrganisation getRole() {
        return role;
    }

    /**
     * Remplit le role qu'elle aura (MEMBRE par defaut). Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param role le role qu'elle aura (MEMBRE par defaut)
     */
    public void setRole(RoleOrganisation role) {
        this.role = role;
    }
}
