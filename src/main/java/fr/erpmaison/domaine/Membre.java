package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Un compte qui fait partie d'une organisation, avec un role.
 *
 * <p>C'est sur cette ligne que reposent tous les droits : sans {@code Membre}
 * pour une organisation, on n'en voit rien.</p>
 */
@Entity
@Table(name = "membre")
public class Membre {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organisation_id", nullable = false)
    private Organisation organisation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    /**
     * Le role, enregistre sous son nom (« ADMIN »). {@code @JdbcTypeCode}
     * impose une colonne texte simple, la meme sur PostgreSQL et sur H2.
     */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private RoleOrganisation role;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    protected Membre() {
        // Pour JPA.
    }

    public Membre(Organisation organisation, Utilisateur utilisateur, RoleOrganisation role) {
        this.organisation = organisation;
        this.utilisateur = utilisateur;
        this.role = role;
    }

    /** Raccourci : ce membre peut-il administrer son organisation ? */
    public boolean peutAdministrer() {
        return role.peutAdministrer();
    }

    // ----------------------------------------------------------- accesseurs

    public Long getId() {
        return id;
    }

    public Organisation getOrganisation() {
        return organisation;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public RoleOrganisation getRole() {
        return role;
    }

    public void setRole(RoleOrganisation role) {
        this.role = role;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
