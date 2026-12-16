package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Une organisation : un club, une association, une petite entreprise.
 *
 * <p>C'est l'unite d'isolation de l'ERP : chaque donnee qui appartient a une
 * organisation la reference, et personne ne voit les donnees d'une
 * organisation dont il n'est pas membre.</p>
 */
@Entity
@Table(name = "organisation")
public class Organisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nom;

    /** L'identifiant lisible dans les adresses : « aiki-jutsu-ciney ». */
    @Column(nullable = false, length = 60)
    private String slug;

    /** Une organisation desactivee n'apparait plus a ses membres. */
    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    /**
     * Constructeur vide, reserve a JPA : quand il relit une ligne de la base,
     * JPA cree d'abord un objet vide puis remplit ses champs. Le code de l'ERP
     * utilise l'autre constructeur.
     */
    protected Organisation() {
        // Pour JPA.
    }

    /**
     * Prepare une nouvelle organisation, active, datee de maintenant (elle
     * n'est enregistree en base qu'au moment ou le depot la sauvegarde).
     *
     * @param nom  le nom affiche (« Aiki-Jutsu Ciney »)
     * @param slug l'identifiant lisible dans les adresses (« aiki-jutsu-ciney »)
     */
    public Organisation(String nom, String slug) {
        this.nom = nom;
        this.slug = slug;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant en base, attribue automatiquement a l'enregistrement */
    public Long getId() {
        return id;
    }

    /** @return le nom de l'organisation */
    public String getNom() {
        return nom;
    }

    /**
     * Change le nom de l'organisation (le slug, lui, ne change pas).
     *
     * @param nom le nouveau nom
     */
    public void setNom(String nom) {
        this.nom = nom;
    }

    /** @return l'identifiant lisible dans les adresses (« aiki-jutsu-ciney ») */
    public String getSlug() {
        return slug;
    }

    /** @return true si l'organisation est active, false si elle a ete desactivee */
    public boolean isActive() {
        return active;
    }

    /**
     * Active ou desactive l'organisation. Desactivee, elle n'apparait plus a
     * ses membres.
     *
     * @param active true pour l'activer, false pour la desactiver
     */
    public void setActive(boolean active) {
        this.active = active;
    }

    /** @return le moment ou l'organisation a ete creee */
    public Instant getCreeLe() {
        return creeLe;
    }
}
