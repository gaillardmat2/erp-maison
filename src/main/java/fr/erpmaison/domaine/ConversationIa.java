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
 * Une conversation de l'Atelier IA : un administrateur decrit l'app qu'il veut,
 * Claude la construit pas a pas (une app du Studio en brouillon), et l'aperçu
 * montre le resultat a chaque etape. Les messages sont ranges en JSON, tels que
 * l'API d'Anthropic les attend : on les lui renvoie a chaque nouvelle question.
 */
@Entity
@Table(name = "atelier_ia")
public class ConversationIa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organisation_id", nullable = false)
    private Organisation organisation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "membre_id", nullable = false)
    private Membre membre;

    /** L'app construite (brouillon, puis publiee), ou null si pas encore creee. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "app_id")
    private StudioApp app;

    @Column(nullable = false, length = 120)
    private String titre;

    /** Les messages echanges avec Claude, en JSON (un tableau). */
    @Column(nullable = false, length = 200000)
    private String messages = "[]";

    /** true une fois l'app publiee : on ne peut plus continuer la conversation. */
    @Column(nullable = false)
    private boolean terminee;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe = Instant.now();

    /** Pour JPA. */
    protected ConversationIa() {
    }

    /**
     * Commence une conversation.
     *
     * @param membre la personne qui discute (proprietaire ou administrateur)
     * @param titre  le titre de la conversation (la premiere demande, raccourcie)
     */
    public ConversationIa(Membre membre, String titre) {
        this.organisation = membre.getOrganisation();
        this.membre = membre;
        this.titre = titre;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant technique */
    public Long getId() {
        return id;
    }

    /** @return l'organisation de la conversation */
    public Organisation getOrganisation() {
        return organisation;
    }

    /** @return la personne qui discute */
    public Membre getMembre() {
        return membre;
    }

    /** @return l'app construite, ou null si Claude ne l'a pas encore creee */
    public StudioApp getApp() {
        return app;
    }

    /**
     * Retient l'app construite par la conversation.
     *
     * @param app l'app (brouillon), ou null si elle a ete abandonnee
     */
    public void setApp(StudioApp app) {
        this.app = app;
        this.modifieLe = Instant.now();
    }

    /** @return le titre de la conversation */
    public String getTitre() {
        return titre;
    }

    /** @return les messages, en JSON */
    public String getMessages() {
        return messages;
    }

    /**
     * Remplace les messages (apres un echange avec Claude).
     *
     * @param messages le tableau JSON des messages
     */
    public void setMessages(String messages) {
        this.messages = messages;
        this.modifieLe = Instant.now();
    }

    /** @return true si l'app a ete publiee (conversation terminee) */
    public boolean isTerminee() {
        return terminee;
    }

    /** Termine la conversation (l'app vient d'etre publiee). */
    public void terminer() {
        this.terminee = true;
        this.modifieLe = Instant.now();
    }

    /** @return le moment ou la conversation a commence */
    public Instant getCreeLe() {
        return creeLe;
    }

    /** @return le moment du dernier echange */
    public Instant getModifieLe() {
        return modifieLe;
    }
}
