package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Le site web public d'une organisation (au plus un par organisation). Ses
 * pages sont des {@link SitePage} ; ses images des {@link SiteImage}. Il est
 * visible de tous a l'adresse /s/&lt;slug de l'organisation&gt; une fois publie.
 */
@Entity
@Table(name = "site")
public class Site {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organisation_id", nullable = false, unique = true)
    private Organisation organisation;

    @Column(nullable = false, length = 80)
    private String titre;

    @Column(length = 200)
    private String description;

    @Column(nullable = false, length = 7)
    private String couleur;

    @Column(nullable = false)
    private boolean publie;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    /** Le theme (couleurs, polices...), en JSON ; null : le theme de depart. Voir StylesSite. */
    @Column(length = 2000)
    private String theme;

    /** Pour JPA. */
    protected Site() {
    }

    /**
     * Cree un site non publie.
     *
     * @param organisation l'organisation a qui il appartient
     * @param titre        son titre (le nom de l'organisation, au depart)
     * @param couleur      la couleur du bandeau (« #2563EB »)
     */
    public Site(Organisation organisation, String titre, String couleur) {
        this.organisation = organisation;
        this.titre = titre;
        this.couleur = couleur;
    }

    /**
     * Change les reglages affiches sur toutes les pages.
     *
     * @param titre       le titre du site
     * @param description une phrase de presentation, ou null
     * @param couleur     la couleur du bandeau
     */
    public void regler(String titre, String description, String couleur) {
        this.titre = titre;
        this.description = description;
        this.couleur = couleur;
    }

    /** @return le theme en JSON, ou null pour le theme de depart */
    public String getTheme() {
        return theme;
    }

    /**
     * Change le theme du site.
     *
     * @param theme le theme en JSON (deja verifie par StylesSite)
     */
    public void setTheme(String theme) {
        this.theme = theme;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return l'organisation a qui le site appartient */
    public Organisation getOrganisation() {
        return organisation;
    }

    /** @return le titre du site, affiche dans le bandeau */
    public String getTitre() {
        return titre;
    }

    /** @return la phrase de presentation, ou null */
    public String getDescription() {
        return description;
    }

    /** @return la couleur du bandeau */
    public String getCouleur() {
        return couleur;
    }

    /** @return true si tout le monde peut voir le site */
    public boolean isPublie() {
        return publie;
    }

    /**
     * Publie le site, ou le remet en apercu.
     *
     * @param publie true pour le montrer a tout le monde
     */
    public void setPublie(boolean publie) {
        this.publie = publie;
    }

    /** @return le moment de la creation */
    public Instant getCreeLe() {
        return creeLe;
    }
}
