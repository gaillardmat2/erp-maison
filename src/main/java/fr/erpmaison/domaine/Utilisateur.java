package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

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

    @Column(nullable = false)
    private boolean actif = true;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    protected Utilisateur() {
        // Pour JPA.
    }

    public Utilisateur(String email, String nom, String motDePasseChiffre) {
        this.email = email.trim().toLowerCase();
        this.nom = nom.trim();
        this.motDePasse = motDePasseChiffre;
    }

    // ----------------------------------------------------------- accesseurs

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getMotDePasse() {
        return motDePasse;
    }

    public void setMotDePasse(String motDePasseChiffre) {
        this.motDePasse = motDePasseChiffre;
    }

    public boolean isSuperAdmin() {
        return superAdmin;
    }

    public void setSuperAdmin(boolean superAdmin) {
        this.superAdmin = superAdmin;
    }

    public boolean isMotDePasseProvisoire() {
        return motDePasseProvisoire;
    }

    public void setMotDePasseProvisoire(boolean motDePasseProvisoire) {
        this.motDePasseProvisoire = motDePasseProvisoire;
    }

    public boolean isActif() {
        return actif;
    }

    public void setActif(boolean actif) {
        this.actif = actif;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
