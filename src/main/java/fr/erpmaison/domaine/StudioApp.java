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
 * Une app creee a l'ecran avec le Studio (par exemple « Materiel » ou
 * « Certificats medicaux »). Elle appartient a une organisation ; ses champs
 * sont des {@link StudioChamp}, ses fiches des {@link StudioFiche}. Qui la
 * voit et qui la modifie : {@link #getAccesMembres()} et {@link StudioAcces}.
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

    /**
     * Ce que peuvent faire les simples membres dans cette app. Les
     * proprietaires et administrateurs, eux, peuvent toujours tout faire ;
     * des personnes choisies peuvent recevoir plus ({@link StudioAcces}).
     */
    @Enumerated(EnumType.STRING)
    // Meme type de colonne (texte) sur PostgreSQL et H2 : voir le dossier technique, « Les donnees ».
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "acces_membres", nullable = false, length = 10)
    private NiveauAcces accesMembres = NiveauAcces.MODIFIER;

    /** La vue principale : comment l'app s'ouvre (tableur, calendrier, cartes, liste). */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 12)
    private VueApp vue = VueApp.GRILLE;

    /**
     * true pendant que l'app est construite dans l'Atelier IA : elle n'apparait
     * alors nulle part (Studio, accueil, sites) et seuls les proprietaires et
     * administrateurs peuvent l'ouvrir, pour l'apercevoir.
     */
    @Column(nullable = false)
    private boolean brouillon;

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

    /** @return la vue principale de l'app */
    public VueApp getVue() {
        return vue;
    }

    /**
     * Change la vue principale de l'app.
     *
     * @param vue la nouvelle vue
     */
    public void setVue(VueApp vue) {
        this.vue = vue;
    }

    /** @return ce que peuvent faire les simples membres dans cette app */
    public NiveauAcces getAccesMembres() {
        return accesMembres;
    }

    /**
     * Change ce que peuvent faire les simples membres dans cette app.
     *
     * @param accesMembres le nouveau niveau general
     */
    public void setAccesMembres(NiveauAcces accesMembres) {
        this.accesMembres = accesMembres;
    }

    /** @return true si l'app est encore un brouillon de l'Atelier IA */
    public boolean isBrouillon() {
        return brouillon;
    }

    /**
     * Met l'app en brouillon (Atelier IA) ou la publie.
     *
     * @param brouillon true pour un brouillon, false pour une app normale
     */
    public void setBrouillon(boolean brouillon) {
        this.brouillon = brouillon;
    }

    /**
     * Change le nom et la description (Atelier IA : Claude peut renommer son brouillon).
     *
     * @param nom         le nouveau nom (deja verifie : 1 a 80 caracteres)
     * @param description la nouvelle description, ou null
     */
    public void renommer(String nom, String description) {
        this.nom = nom;
        this.description = description;
    }

    /**
     * Change la couleur de la tuile.
     *
     * @param couleur la couleur (deja verifiee, « #2563EB »)
     */
    public void setCouleur(String couleur) {
        this.couleur = couleur;
    }
}
