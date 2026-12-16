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

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    protected JetonCompte() {
        // Pour JPA.
    }

    public JetonCompte(Utilisateur utilisateur, TypeJeton type, String empreinte) {
        this.utilisateur = utilisateur;
        this.type = type;
        this.empreinte = empreinte;
        this.expireLe = creeLe.plus(type.getDuree());
    }

    /** Le lien marche-t-il encore ? Ni deja servi, ni perime. */
    public boolean estUtilisable(Instant maintenant) {
        return utiliseLe == null && maintenant.isBefore(expireLe);
    }

    // ----------------------------------------------------------- accesseurs

    public Long getId() {
        return id;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public TypeJeton getType() {
        return type;
    }

    public String getEmpreinte() {
        return empreinte;
    }

    public Instant getExpireLe() {
        return expireLe;
    }

    public void setExpireLe(Instant expireLe) {
        this.expireLe = expireLe;
    }

    public Instant getUtiliseLe() {
        return utiliseLe;
    }

    public void setUtiliseLe(Instant utiliseLe) {
        this.utiliseLe = utiliseLe;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
