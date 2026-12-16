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

    protected EvenementJournal() {
        // Pour JPA.
    }

    public EvenementJournal(Organisation organisation, String auteur, String action, String detail) {
        this.organisation = organisation;
        this.auteur = auteur;
        this.action = action;
        this.detail = detail;
    }

    // ----------------------------------------------------------- accesseurs

    public Long getId() {
        return id;
    }

    public Organisation getOrganisation() {
        return organisation;
    }

    public String getAuteur() {
        return auteur;
    }

    public String getAction() {
        return action;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getQuand() {
        return quand;
    }
}
