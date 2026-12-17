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

import java.time.Instant;

/**
 * Un site code (developpe a part, hors de l'ERP) inscrit par une organisation.
 * Il recoit un identifiant ({@code clientId}) et une cle secrete pour se
 * connecter a l'ERP : connexion des membres, API du Studio, annuaire. Ce
 * qu'il peut faire dans chaque app du Studio est dans {@link SiteCodeApp}.
 */
@Entity
@Table(name = "site_code")
public class SiteCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organisation_id", nullable = false)
    private Organisation organisation;

    @Column(nullable = false, length = 80)
    private String nom;

    @Column(name = "client_id", nullable = false, unique = true, length = 40)
    private String clientId;

    /** L'empreinte BCrypt de la cle secrete. */
    @Column(name = "secret_chiffre", nullable = false, length = 100)
    private String secretChiffre;

    @Column(name = "adresse_retour", length = 300)
    private String adresseRetour;

    @Column(name = "page_deconnexion", length = 300)
    private String pageDeconnexion;

    @Column(nullable = false)
    private boolean annuaire;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    /** Pour JPA. */
    protected SiteCode() {
    }

    /**
     * Inscrit un site code.
     *
     * @param organisation  l'organisation a qui il appartient
     * @param nom           son nom (« Site du club »)
     * @param clientId      son identifiant, unique dans l'ERP
     * @param secretChiffre l'empreinte de sa cle secrete
     */
    public SiteCode(Organisation organisation, String nom, String clientId, String secretChiffre) {
        this.organisation = organisation;
        this.nom = nom;
        this.clientId = clientId;
        this.secretChiffre = secretChiffre;
    }

    /**
     * Change les reglages du site.
     *
     * @param nom             son nom
     * @param adresseRetour   l'adresse de retour apres la connexion, ou null
     * @param pageDeconnexion la page apres la deconnexion, ou null
     * @param annuaire        true s'il peut lire l'annuaire des membres
     */
    public void regler(String nom, String adresseRetour, String pageDeconnexion, boolean annuaire) {
        this.nom = nom;
        this.adresseRetour = adresseRetour;
        this.pageDeconnexion = pageDeconnexion;
        this.annuaire = annuaire;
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

    /** @return le nom du site */
    public String getNom() {
        return nom;
    }

    /** @return l'identifiant donne au site (« site-k3x9... ») */
    public String getClientId() {
        return clientId;
    }

    /** @return l'empreinte BCrypt de la cle secrete */
    public String getSecretChiffre() {
        return secretChiffre;
    }

    /**
     * Remplace la cle secrete (l'ancienne cesse aussitot de fonctionner).
     *
     * @param secretChiffre l'empreinte de la nouvelle cle
     */
    public void setSecretChiffre(String secretChiffre) {
        this.secretChiffre = secretChiffre;
    }

    /** @return l'adresse de retour apres la connexion, ou null (pas de connexion des membres) */
    public String getAdresseRetour() {
        return adresseRetour;
    }

    /** @return la page apres la deconnexion, ou null */
    public String getPageDeconnexion() {
        return pageDeconnexion;
    }

    /** @return true si le site peut lire l'annuaire des membres */
    public boolean isAnnuaire() {
        return annuaire;
    }

    /** @return le moment de l'inscription */
    public Instant getCreeLe() {
        return creeLe;
    }
}
