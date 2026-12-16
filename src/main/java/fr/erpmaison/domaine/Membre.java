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

    /**
     * Constructeur vide, reserve a JPA : quand il relit une ligne de la base,
     * JPA cree d'abord un objet vide puis remplit ses champs. Le code de l'ERP
     * utilise l'autre constructeur.
     */
    protected Membre() {
        // Pour JPA.
    }

    /**
     * Prepare l'adhesion d'un compte a une organisation (elle n'est
     * enregistree en base qu'au moment ou le depot la sauvegarde).
     *
     * @param organisation l'organisation que le compte rejoint
     * @param utilisateur  le compte qui la rejoint
     * @param role         son role dans cette organisation
     */
    public Membre(Organisation organisation, Utilisateur utilisateur, RoleOrganisation role) {
        this.organisation = organisation;
        this.utilisateur = utilisateur;
        this.role = role;
    }

    /**
     * Raccourci : dit si ce membre peut administrer son organisation (gerer
     * les membres, les apps, lire le journal). Voir
     * {@link RoleOrganisation#peutAdministrer()}.
     *
     * @return true s'il est proprietaire ou administrateur
     */
    public boolean peutAdministrer() {
        return role.peutAdministrer();
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant en base, attribue automatiquement a l'enregistrement */
    public Long getId() {
        return id;
    }

    /** @return l'organisation dont il fait partie */
    public Organisation getOrganisation() {
        return organisation;
    }

    /** @return le compte (la personne) qui fait partie de l'organisation */
    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    /** @return son role dans l'organisation */
    public RoleOrganisation getRole() {
        return role;
    }

    /**
     * Change le role du membre. Les verifications (droits, dernier
     * proprietaire) sont faites avant, dans le service.
     *
     * @param role le nouveau role
     */
    public void setRole(RoleOrganisation role) {
        this.role = role;
    }

    /** @return le moment ou le compte a rejoint l'organisation */
    public Instant getCreeLe() {
        return creeLe;
    }
}
