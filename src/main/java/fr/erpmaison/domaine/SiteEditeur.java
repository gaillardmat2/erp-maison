package fr.erpmaison.domaine;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Un membre choisi qui peut modifier le site (par exemple le responsable de
 * la communication), en plus des proprietaires et administrateurs.
 */
@Entity
@Table(name = "site_editeur")
public class SiteEditeur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "site_id", nullable = false)
    private Site site;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "membre_id", nullable = false)
    private Membre membre;

    /** Pour JPA. */
    protected SiteEditeur() {
    }

    /**
     * Fait d'un membre un editeur du site.
     *
     * @param site   le site
     * @param membre le membre choisi
     */
    public SiteEditeur(Site site, Membre membre) {
        this.site = site;
        this.membre = membre;
    }

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return le site */
    public Site getSite() {
        return site;
    }

    /** @return le membre choisi */
    public Membre getMembre() {
        return membre;
    }
}
