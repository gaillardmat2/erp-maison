package fr.erpmaison.domaine;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Une image envoyee pour un site (photo du club, logo...). Ses octets sont
 * gardes en base : le disque du serveur est efface a chaque redemarrage.
 */
@Entity
@Table(name = "site_image")
public class SiteImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "site_id", nullable = false)
    private Site site;

    @Column(nullable = false, length = 120)
    private String nom;

    @Column(name = "type_mime", nullable = false, length = 20)
    private String typeMime;

    @Column(nullable = false)
    private int taille;

    /**
     * Le contenu du fichier. Meme type de colonne (octets) sur PostgreSQL et H2.
     * Attention : sans « amelioration du bytecode » (absente de ce projet),
     * Hibernate ignore LAZY ici, et charger une SiteImage charge toujours ses
     * octets. Pour lister les images, passer par la projection
     * {@code SiteImageDepot.Resume}, qui ne les lit pas.
     */
    @Basic(fetch = FetchType.LAZY)
    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(nullable = false)
    private byte[] octets;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    /** Pour JPA. */
    protected SiteImage() {
    }

    /**
     * Garde une image.
     *
     * @param site     le site a qui elle appartient
     * @param nom      le nom du fichier envoye (« photo-dojo.jpg »)
     * @param typeMime son type, verifie sur son contenu (« image/jpeg »)
     * @param octets   son contenu
     */
    public SiteImage(Site site, String nom, String typeMime, byte[] octets) {
        this.site = site;
        this.nom = nom;
        this.typeMime = typeMime;
        this.octets = octets;
        this.taille = octets.length;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return le site a qui l'image appartient */
    public Site getSite() {
        return site;
    }

    /** @return le nom du fichier envoye */
    public String getNom() {
        return nom;
    }

    /** @return son type (« image/jpeg ») */
    public String getTypeMime() {
        return typeMime;
    }

    /** @return sa taille, en octets */
    public int getTaille() {
        return taille;
    }

    /** @return son contenu */
    public byte[] getOctets() {
        return octets;
    }

    /** @return le moment de l'envoi */
    public Instant getCreeLe() {
        return creeLe;
    }
}
