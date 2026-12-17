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

/**
 * Ce qu'un site code peut faire dans une app du Studio : lire ses fiches,
 * en creer, ou les deux. Sans ligne ici, il ne peut rien y faire.
 */
@Entity
@Table(name = "site_code_app")
public class SiteCodeApp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "site_code_id", nullable = false)
    private SiteCode siteCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "app_id", nullable = false)
    private StudioApp app;

    @Column(nullable = false)
    private boolean lire;

    @Column(nullable = false)
    private boolean ecrire;

    /** Pour JPA. */
    protected SiteCodeApp() {
    }

    /**
     * Donne des droits a un site code sur une app.
     *
     * @param siteCode le site code
     * @param app      l'app du Studio
     * @param lire     true s'il peut lire les fiches
     * @param ecrire   true s'il peut en creer
     */
    public SiteCodeApp(SiteCode siteCode, StudioApp app, boolean lire, boolean ecrire) {
        this.siteCode = siteCode;
        this.app = app;
        this.lire = lire;
        this.ecrire = ecrire;
    }

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return le site code */
    public SiteCode getSiteCode() {
        return siteCode;
    }

    /** @return l'app du Studio */
    public StudioApp getApp() {
        return app;
    }

    /** @return true si le site peut lire les fiches */
    public boolean isLire() {
        return lire;
    }

    /** @return true si le site peut creer des fiches */
    public boolean isEcrire() {
        return ecrire;
    }

    /**
     * Change les droits.
     *
     * @param lire   true s'il peut lire les fiches
     * @param ecrire true s'il peut en creer
     */
    public void changer(boolean lire, boolean ecrire) {
        this.lire = lire;
        this.ecrire = ecrire;
    }
}
