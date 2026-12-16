package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Une organisation : un club, une association, une petite entreprise.
 *
 * <p>C'est l'unite d'isolation de l'ERP : chaque donnee qui appartient a une
 * organisation la reference, et personne ne voit les donnees d'une
 * organisation dont il n'est pas membre.</p>
 */
@Entity
@Table(name = "organisation")
public class Organisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nom;

    /** L'identifiant lisible dans les adresses : « aiki-jutsu-ciney ». */
    @Column(nullable = false, length = 60)
    private String slug;

    /** Une organisation desactivee n'apparait plus a ses membres. */
    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    protected Organisation() {
        // Pour JPA.
    }

    public Organisation(String nom, String slug) {
        this.nom = nom;
        this.slug = slug;
    }

    // ----------------------------------------------------------- accesseurs

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getSlug() {
        return slug;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
