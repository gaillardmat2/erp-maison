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

    /** @return le nom affiche sur la tuile */
    public String getNom() {
        return nom;
    }

    /**
     * Remplit le nom affiche sur la tuile. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param nom le nom affiche sur la tuile
     */
    public void setNom(String nom) {
        this.nom = nom;
    }

    /** @return la courte phrase sous le nom (facultative) */
    public String getDescription() {
        return description;
    }

    /**
     * Remplit la courte phrase sous le nom (facultative). Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param description la courte phrase sous le nom (facultative)
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /** @return l'adresse web de l'app */
    public String getAdresse() {
        return adresse;
    }

    /**
     * Remplit l'adresse web de l'app. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param adresse l'adresse web de l'app
     */
    public void setAdresse(String adresse) {
        this.adresse = adresse;
    }

    /** @return la couleur choisie pour la tuile */
    public String getCouleur() {
        return couleur;
    }

    /**
     * Remplit la couleur choisie pour la tuile. Appele par Spring avec la valeur
     * tapee dans le formulaire.
     *
     * @param couleur la couleur choisie pour la tuile
     */
    public void setCouleur(String couleur) {
        this.couleur = couleur;
    }
}
