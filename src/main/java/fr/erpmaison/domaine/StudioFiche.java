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
 * Une fiche d'une app du Studio (un objet du materiel, un certificat...).
 *
 * <p>Ses valeurs sont rangees ensemble, en JSON : {@code {"12":"Ballon"}}
 * (numero du champ → valeur). StudioService les lit et les ecrit ; cette
 * classe ne fait que les garder.</p>
 */
@Entity
@Table(name = "studio_fiche")
public class StudioFiche {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "app_id", nullable = false)
    private StudioApp app;

    /** Les valeurs, en JSON. */
    @Column(nullable = false, length = 20000)
    private String valeurs;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    @Column(name = "cree_par", nullable = false, length = 160)
    private String creePar;

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe = Instant.now();

    @Column(name = "modifie_par", nullable = false, length = 160)
    private String modifiePar;

    /** Pour JPA. */
    protected StudioFiche() {
    }

    /**
     * Cree une fiche.
     *
     * @param app     l'app a qui elle appartient
     * @param valeurs ses valeurs, en JSON
     * @param auteur  l'adresse e-mail de la personne qui la cree
     */
    public StudioFiche(StudioApp app, String valeurs, String auteur) {
        this.app = app;
        this.valeurs = valeurs;
        this.creePar = auteur;
        this.modifiePar = auteur;
    }

    /**
     * Remplace les valeurs, et note qui l'a fait et quand.
     *
     * @param valeurs les nouvelles valeurs, en JSON
     * @param auteur  l'adresse e-mail de la personne qui modifie
     */
    public void modifier(String valeurs, String auteur) {
        this.valeurs = valeurs;
        this.modifiePar = auteur;
        this.modifieLe = Instant.now();
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return l'app a qui la fiche appartient */
    public StudioApp getApp() {
        return app;
    }

    /** @return les valeurs, en JSON */
    public String getValeurs() {
        return valeurs;
    }

    /** @return le moment de la creation */
    public Instant getCreeLe() {
        return creeLe;
    }

    /** @return qui l'a creee (adresse e-mail) */
    public String getCreePar() {
        return creePar;
    }

    /** @return le moment de la derniere modification */
    public Instant getModifieLe() {
        return modifieLe;
    }

    /** @return qui l'a modifiee en dernier (adresse e-mail) */
    public String getModifiePar() {
        return modifiePar;
    }
}
