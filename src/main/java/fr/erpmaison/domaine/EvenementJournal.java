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
 * Une ligne du journal : qui a fait quoi, et quand.
 *
 * <p>On y ecrit, on n'y modifie ni n'y efface rien : c'est la trace de ce qui
 * s'est passe. Pas d'accesseur « set » pour cette raison.</p>
 */
@Entity
@Table(name = "evenement_journal")
public class EvenementJournal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Vide pour un evenement de la plateforme (creation d'une organisation). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organisation_id")
    private Organisation organisation;

    /** L'adresse e-mail de la personne qui a agi. */
    @Column(nullable = false, length = 160)
    private String auteur;

    /** Ce qui s'est passe, en quelques mots : « Membre ajouté ». */
    @Column(nullable = false, length = 80)
    private String action;

    /** Le detail : « lina@club.be, rôle Membre ». */
    @Column(length = 500)
    private String detail;

    @Column(nullable = false)
    private Instant quand = Instant.now();

    /**
     * Constructeur vide, reserve a JPA : quand il relit une ligne de la base,
     * JPA cree d'abord un objet vide puis remplit ses champs.
     */
    protected EvenementJournal() {
        // Pour JPA.
    }

    /**
     * Prepare une nouvelle ligne du journal, datee de maintenant.
     *
     * @param organisation l'organisation concernee, ou null pour un evenement
     *                     de la plateforme
     * @param auteur       l'adresse e-mail de la personne qui a agi
     * @param action       ce qui s'est passe, en quelques mots (« Membre ajouté »)
     * @param detail       les precisions utiles ; peut etre null
     */
    public EvenementJournal(Organisation organisation, String auteur, String action, String detail) {
        this.organisation = organisation;
        this.auteur = auteur;
        this.action = action;
        this.detail = detail;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant en base, attribue automatiquement a l'enregistrement */
    public Long getId() {
        return id;
    }

    /** @return l'organisation concernee, ou null pour un evenement de la plateforme */
    public Organisation getOrganisation() {
        return organisation;
    }

    /** @return l'adresse e-mail de la personne qui a agi */
    public String getAuteur() {
        return auteur;
    }

    /** @return ce qui s'est passe, en quelques mots */
    public String getAction() {
        return action;
    }

    /** @return les precisions sur l'action, ou null s'il n'y en a pas */
    public String getDetail() {
        return detail;
    }

    /** @return le moment ou l'evenement a eu lieu */
    public Instant getQuand() {
        return quand;
    }
}
