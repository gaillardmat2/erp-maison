package fr.erpmaison.web.formulaire;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Le formulaire « Ajouter une app au lanceur ». */
public class NouvelleApp {

    @NotBlank(message = "Donnez un nom à l'app.")
    @Size(max = 80, message = "80 caractères au plus.")
    private String nom;

    @Size(max = 200, message = "200 caractères au plus.")
    private String description;

    @NotBlank(message = "L'adresse de l'app est obligatoire.")
    @Pattern(regexp = "https?://\\S+", message = "L'adresse doit commencer par https://")
    @Size(max = 300, message = "300 caractères au plus.")
    private String adresse;

    private String couleur;

    // ----------------------------------------------------------- accesseurs

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAdresse() {
        return adresse;
    }

    public void setAdresse(String adresse) {
        this.adresse = adresse;
    }

    public String getCouleur() {
        return couleur;
    }

    public void setCouleur(String couleur) {
        this.couleur = couleur;
    }
}
