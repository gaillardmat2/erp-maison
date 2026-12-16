package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Une app codee a part (comme Presences) qu'une organisation a ajoutee a son
 * lanceur.
 *
 * <p>A l'etape 1, c'est un raccourci : une tuile coloree qui ouvre l'app. A
 * l'etape 2, ces apps utiliseront la connexion unique de l'ERP.</p>
 */
@Entity
@Table(name = "app_installee")
public class AppInstallee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organisation_id", nullable = false)
    private Organisation organisation;

    @Column(nullable = false, length = 80)
    private String nom;

    @Column(length = 200)
    private String description;

    /** L'adresse ou s'ouvre l'app : « https://presences-78m8.onrender.com ». */
    @Column(nullable = false, length = 300)
    private String adresse;

    /** La couleur de la tuile, une des couleurs de {@link Couleurs}. */
    @Column(nullable = false, length = 7)
    private String couleur;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    protected AppInstallee() {
        // Pour JPA.
    }

    public AppInstallee(Organisation organisation, String nom, String description,
                        String adresse, String couleur) {
        this.organisation = organisation;
        this.nom = nom;
        this.description = description;
        this.adresse = adresse;
        this.couleur = couleur;
    }

    // ----------------------------------------------------------- accesseurs

    public Long getId() {
        return id;
    }

    public Organisation getOrganisation() {
        return organisation;
    }

    public String getNom() {
        return nom;
    }

    public String getDescription() {
        return description;
    }

    public String getAdresse() {
        return adresse;
    }

    public String getCouleur() {
        return couleur;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
