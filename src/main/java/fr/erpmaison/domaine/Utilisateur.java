package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Locale;

/**
 * Une personne qui se connecte a l'ERP.
 *
 * <p>Un compte n'appartient a aucune organisation en propre : il en rejoint
 * une ou plusieurs par un {@link Membre}. Une meme personne peut ainsi etre
 * administratrice d'un club et simple membre d'un autre.</p>
 */
@Entity
@Table(name = "utilisateur")
public class Utilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** L'identifiant de connexion, toujours enregistre en minuscules. */
    @Column(nullable = false, length = 160)
    private String email;

    @Column(nullable = false, length = 120)
    private String nom;

    /** Le mot de passe chiffre par BCrypt, jamais le mot de passe lui-meme. */
    @Column(name = "mot_de_passe", nullable = false, length = 100)
    private String motDePasse;

    /** Gere la plateforme (les organisations), pas les donnees des organisations. */
    @Column(name = "super_admin", nullable = false)
    private boolean superAdmin;

    /** true tant que la personne garde le mot de passe qu'on lui a communique. */
    @Column(name = "mot_de_passe_provisoire", nullable = false)
    private boolean motDePasseProvisoire;

    /**
     * true quand la personne a prouve qu'elle recoit les e-mails de son adresse
     * (elle a suivi un lien parti par e-mail). Seule une adresse verifiee est
     * transmise aux apps par la connexion unique.
     */
    @Column(name = "email_verifie", nullable = false)
    private boolean emailVerifie;

    @Column(nullable = false)
    private boolean actif = true;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    /**
     * Constructeur vide, reserve a JPA : quand il relit une ligne de la base,
     * JPA cree d'abord un objet vide puis remplit ses champs. Le code de l'ERP
     * utilise l'autre constructeur.
     */
    protected Utilisateur() {
        // Pour JPA.
    }

    /**
     * Prepare un nouveau compte, actif, ni super-admin ni avec mot de passe
     * provisoire (il n'est enregistre en base qu'au moment ou le depot le
     * sauvegarde). L'e-mail est mis en minuscules et sans espaces autour,
     * le nom sans espaces autour.
     *
     * @param email             l'adresse e-mail, qui sert d'identifiant de connexion
     * @param nom               le nom affiche de la personne
     * @param motDePasseChiffre le mot de passe deja chiffre par BCrypt
     */
    public Utilisateur(String email, String nom, String motDePasseChiffre) {
        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.nom = nom.trim();
        this.motDePasse = motDePasseChiffre;
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant en base, attribue automatiquement a l'enregistrement */
    public Long getId() {
        return id;
    }

    /** @return l'adresse e-mail (identifiant de connexion), en minuscules */
    public String getEmail() {
        return email;
    }

    /** @return le nom affiche de la personne */
    public String getNom() {
        return nom;
    }

    /**
     * Change le nom affiche de la personne.
     *
     * @param nom le nouveau nom
     */
    public void setNom(String nom) {
        this.nom = nom;
    }

    /** @return le mot de passe chiffre par BCrypt (jamais le mot de passe en clair) */
    public String getMotDePasse() {
        return motDePasse;
    }

    /**
     * Remplace le mot de passe.
     *
     * @param motDePasseChiffre le nouveau mot de passe, deja chiffre par BCrypt
     */
    public void setMotDePasse(String motDePasseChiffre) {
        this.motDePasse = motDePasseChiffre;
    }

    /** @return true si le compte gere la plateforme (cree les organisations) */
    public boolean isSuperAdmin() {
        return superAdmin;
    }

    /**
     * Donne ou retire le role de super-admin de la plateforme.
     *
     * @param superAdmin true pour le donner, false pour le retirer
     */
    public void setSuperAdmin(boolean superAdmin) {
        this.superAdmin = superAdmin;
    }

    /** @return true si la personne doit encore changer le mot de passe qu'on lui a donne */
    public boolean isMotDePasseProvisoire() {
        return motDePasseProvisoire;
    }

    /**
     * Indique si le mot de passe actuel est provisoire (a changer).
     *
     * @param motDePasseProvisoire true s'il est provisoire, false s'il a ete
     *                             choisi par la personne
     */
    public void setMotDePasseProvisoire(boolean motDePasseProvisoire) {
        this.motDePasseProvisoire = motDePasseProvisoire;
    }

    /** @return true si l'adresse e-mail a ete prouvee par un lien recu par e-mail */
    public boolean isEmailVerifie() {
        return emailVerifie;
    }

    /**
     * Note que l'adresse e-mail est prouvee (ou ne l'est plus).
     *
     * @param emailVerifie true quand la personne a suivi un lien recu par e-mail
     */
    public void setEmailVerifie(boolean emailVerifie) {
        this.emailVerifie = emailVerifie;
    }

    /** @return true si le compte peut se connecter, false s'il est desactive */
    public boolean isActif() {
        return actif;
    }

    /**
     * Active ou desactive le compte. Desactive, il ne peut plus se connecter.
     *
     * @param actif true pour l'activer, false pour le desactiver
     */
    public void setActif(boolean actif) {
        this.actif = actif;
    }

    /** @return le moment ou le compte a ete cree */
    public Instant getCreeLe() {
        return creeLe;
    }
}
