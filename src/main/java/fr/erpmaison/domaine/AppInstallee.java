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

    /**
     * Constructeur vide, reserve a JPA : quand il relit une ligne de la base,
     * JPA cree d'abord un objet vide puis remplit ses champs. Le code de l'ERP
     * utilise l'autre constructeur.
     */
    protected AppInstallee() {
        // Pour JPA.
    }

    /**
     * Prepare une nouvelle app pour le lanceur (elle n'est enregistree en base
     * qu'au moment ou le depot la sauvegarde).
     *
     * @param organisation l'organisation qui ajoute l'app a son lanceur
     * @param nom          le nom affiche sur la tuile
     * @param description  une courte phrase sous le nom ; peut etre vide
     * @param adresse      l'adresse web ou s'ouvre l'app
     * @param couleur      la couleur de la tuile, une des couleurs de {@link Couleurs}
     */
    public AppInstallee(Organisation organisation, String nom, String description,
                        String adresse, String couleur) {
        this.organisation = organisation;
        this.nom = nom;
        this.description = description;
        this.adresse = adresse;
        this.couleur = couleur;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant en base, attribue automatiquement a l'enregistrement */
    public Long getId() {
        return id;
    }

    /** @return l'organisation a qui appartient cette app */
    public Organisation getOrganisation() {
        return organisation;
    }

    /** @return le nom affiche sur la tuile */
    public String getNom() {
        return nom;
    }

    /** @return la courte phrase sous le nom, ou null s'il n'y en a pas */
    public String getDescription() {
        return description;
    }

    /** @return l'adresse web ou s'ouvre l'app */
    public String getAdresse() {
        return adresse;
    }

    /** @return la couleur de la tuile, au format « #2563EB » */
    public String getCouleur() {
        return couleur;
    }

    /** @return le moment ou l'app a ete ajoutee */
    public Instant getCreeLe() {
        return creeLe;
    }
}
