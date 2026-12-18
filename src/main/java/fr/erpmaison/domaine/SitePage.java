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
 * Une page d'un site (« Accueil », « Horaires », « Contact »...). Son contenu
 * est une suite de blocs, rangee en JSON dans une seule colonne ; c'est
 * {@code BlocsService} qui la lit et l'ecrit.
 */
@Entity
@Table(name = "site_page")
public class SitePage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "site_id", nullable = false)
    private Site site;

    @Column(nullable = false, length = 60)
    private String titre;

    @Column(nullable = false, length = 60)
    private String chemin;

    @Column(nullable = false)
    private int ordre;

    @Column(name = "dans_menu", nullable = false)
    private boolean dansMenu = true;

    /** La mise en page (sections et blocs), en JSON : voir MiseEnPage. */
    @Column(nullable = false, length = 200000)
    private String blocs = "[]";

    /** Pour JPA. */
    protected SitePage() {
    }

    /**
     * Cree une page vide.
     *
     * @param site   le site a qui elle appartient
     * @param titre  son titre (dans le menu et l'onglet du navigateur)
     * @param chemin la fin de son adresse (« horaires »)
     * @param ordre  sa place dans le menu
     */
    public SitePage(Site site, String titre, String chemin, int ordre) {
        this.site = site;
        this.titre = titre;
        this.chemin = chemin;
        this.ordre = ordre;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return le site a qui la page appartient */
    public Site getSite() {
        return site;
    }

    /** @return le titre de la page */
    public String getTitre() {
        return titre;
    }

    /**
     * Change le titre de la page (son adresse ne change pas : les liens
     * deja partages restent bons).
     *
     * @param titre le nouveau titre
     */
    public void setTitre(String titre) {
        this.titre = titre;
    }

    /** @return la fin de son adresse (« horaires ») */
    public String getChemin() {
        return chemin;
    }

    /** @return sa place dans le menu (la plus petite : l'accueil) */
    public int getOrdre() {
        return ordre;
    }

    /**
     * Change sa place dans le menu.
     *
     * @param ordre la nouvelle place
     */
    public void setOrdre(int ordre) {
        this.ordre = ordre;
    }

    /** @return true si la page apparait dans le menu */
    public boolean isDansMenu() {
        return dansMenu;
    }

    /**
     * Montre ou cache la page dans le menu.
     *
     * @param dansMenu true pour la montrer
     */
    public void setDansMenu(boolean dansMenu) {
        this.dansMenu = dansMenu;
    }

    /** @return les blocs, en JSON */
    public String getBlocs() {
        return blocs;
    }

    /**
     * Remplace les blocs.
     *
     * @param blocs les blocs, en JSON
     */
    public void setBlocs(String blocs) {
        this.blocs = blocs;
    }
}
