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
 * Un lien envoye par e-mail : une invitation ou une reinitialisation de mot
 * de passe.
 *
 * <p>Seule l'empreinte du jeton est enregistree (voir JetonService) : le jeton
 * lui-meme n'existe que dans l'e-mail.</p>
 */
@Entity
@Table(name = "jeton_compte")
public class JetonCompte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private TypeJeton type;

    /** L'empreinte SHA-256 du jeton, en hexadecimal (64 caracteres). */
    @Column(nullable = false, length = 64)
    private String empreinte;

    @Column(name = "expire_le", nullable = false)
    private Instant expireLe;

    @Column(name = "utilise_le")
    private Instant utiliseLe;

    /** true si le lien est reellement parti par e-mail (et non affiche a un administrateur). */
    @Column(name = "par_email", nullable = false)
    private boolean parEmail;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    /**
     * Constructeur vide, reserve a JPA : quand il relit une ligne de la base,
     * JPA cree d'abord un objet vide puis remplit ses champs. Le code de l'ERP
     * utilise l'autre constructeur.
     */
    protected JetonCompte() {
        // Pour JPA.
    }

    /**
     * Prepare un nouveau lien pour un compte. Sa date d'expiration est
     * calculee tout de suite : maintenant + la duree propre au type (7 jours
     * pour une invitation, 1 heure pour une reinitialisation).
     *
     * @param utilisateur le compte a qui le lien est destine
     * @param type        a quoi sert le lien (invitation ou reinitialisation)
     * @param empreinte   l'empreinte SHA-256 du jeton (jamais le jeton lui-meme)
     */
    public JetonCompte(Utilisateur utilisateur, TypeJeton type, String empreinte) {
        this.utilisateur = utilisateur;
        this.type = type;
        this.empreinte = empreinte;
        this.expireLe = creeLe.plus(type.getDuree());
    }

    /**
     * Dit si le lien marche encore : il ne doit avoir ni deja servi, ni expire.
     *
     * @param maintenant l'heure a laquelle on verifie (passee en parametre pour
     *                   que les tests puissent choisir l'heure)
     * @return true si le lien n'a jamais servi et n'est pas encore expire
     */
    public boolean estUtilisable(Instant maintenant) {
        return utiliseLe == null && maintenant.isBefore(expireLe);
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant en base, attribue automatiquement a l'enregistrement */
    public Long getId() {
        return id;
    }

    /** @return le compte a qui le lien est destine */
    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    /** @return a quoi sert le lien (invitation ou reinitialisation) */
    public TypeJeton getType() {
        return type;
    }

    /** @return l'empreinte SHA-256 du jeton, en hexadecimal */
    public String getEmpreinte() {
        return empreinte;
    }

    /** @return le moment a partir duquel le lien ne marche plus */
    public Instant getExpireLe() {
        return expireLe;
    }

    /**
     * Change la date d'expiration du lien (sert surtout aux tests, pour
     * fabriquer un lien deja perime).
     *
     * @param expireLe le nouveau moment d'expiration
     */
    public void setExpireLe(Instant expireLe) {
        this.expireLe = expireLe;
    }

    /** @return le moment ou le lien a servi, ou null s'il n'a pas encore servi */
    public Instant getUtiliseLe() {
        return utiliseLe;
    }

    /**
     * Note le moment ou le lien a servi : a partir de la, il ne marche plus.
     *
     * @param utiliseLe le moment de l'utilisation
     */
    public void setUtiliseLe(Instant utiliseLe) {
        this.utiliseLe = utiliseLe;
    }

    /** @return le moment ou le lien a ete cree */
    public Instant getCreeLe() {
        return creeLe;
    }

    /** @return true si le lien est reellement parti par e-mail */
    public boolean isParEmail() {
        return parEmail;
    }

    /**
     * Note que le lien est parti par e-mail : celui qui le suit prouve donc
     * qu'il recoit les e-mails de cette adresse.
     *
     * @param parEmail true si l'e-mail est parti
     */
    public void setParEmail(boolean parEmail) {
        this.parEmail = parEmail;
    }
}
