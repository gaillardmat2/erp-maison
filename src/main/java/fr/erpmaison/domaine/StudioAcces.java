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

/**
 * Un acces particulier : une personne choisie recoit, dans une app du Studio,
 * plus que le niveau general des membres (par exemple le tresorier qui
 * modifie l'app « Cotisations », cachee aux autres membres).
 */
@Entity
@Table(name = "studio_acces")
public class StudioAcces {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "app_id", nullable = false)
    private StudioApp app;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "membre_id", nullable = false)
    private Membre membre;

    @Enumerated(EnumType.STRING)
    // Meme type de colonne (texte) sur PostgreSQL et H2 : voir le dossier technique, « Les donnees ».
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private NiveauAcces niveau;

    /** Pour JPA. */
    protected StudioAcces() {
    }

    /**
     * Donne un acces particulier.
     *
     * @param app    l'app concernee
     * @param membre la personne choisie
     * @param niveau son niveau dans cette app (VOIR ou MODIFIER)
     */
    public StudioAcces(StudioApp app, Membre membre, NiveauAcces niveau) {
        this.app = app;
        this.membre = membre;
        this.niveau = niveau;
    }

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return l'app concernee */
    public StudioApp getApp() {
        return app;
    }

    /** @return la personne choisie */
    public Membre getMembre() {
        return membre;
    }

    /** @return son niveau dans l'app */
    public NiveauAcces getNiveau() {
        return niveau;
    }

    /**
     * Change le niveau de cette personne.
     *
     * @param niveau le nouveau niveau (VOIR ou MODIFIER)
     */
    public void setNiveau(NiveauAcces niveau) {
        this.niveau = niveau;
    }
}
