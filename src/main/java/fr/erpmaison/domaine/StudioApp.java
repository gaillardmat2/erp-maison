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
 * Une app creee a l'ecran avec le Studio (par exemple « Materiel » ou
 * « Certificats medicaux »). Elle appartient a une organisation ; ses champs
 * sont des {@link StudioChamp}, ses fiches des {@link StudioFiche}.
 */
@Entity
@Table(name = "studio_app")
public class StudioApp {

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

    @Column(nullable = false, length = 7)
    private String couleur;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    /** Pour JPA. */
    protected StudioApp() {
    }

    /**
     * Cree une app vide (sans champ ni fiche).
     *
     * @param organisation l'organisation a qui elle appartient
     * @param nom          son nom (« Materiel »)
     * @param description  une phrase d'explication, ou null
     * @param couleur      la couleur de sa tuile (« #2563EB »)
     */
    public StudioApp(Organisation organisation, String nom, String description, String couleur) {
        this.organisation = organisation;
        this.nom = nom;
        this.description = description;
        this.couleur = couleur;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return l'organisation a qui l'app appartient */
    public Organisation getOrganisation() {
        return organisation;
    }

    /** @return le nom de l'app */
    public String getNom() {
        return nom;
    }

    /** @return la description, ou null */
    public String getDescription() {
        return description;
    }

    /** @return la couleur de la tuile */
    public String getCouleur() {
        return couleur;
    }

    /** @return le moment de la creation */
    public Instant getCreeLe() {
        return creeLe;
    }
}
