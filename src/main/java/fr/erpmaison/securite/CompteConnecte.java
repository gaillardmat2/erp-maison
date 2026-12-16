package fr.erpmaison.securite;

import fr.erpmaison.domaine.Utilisateur;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * La personne connectee, telle que Spring Security la garde en session.
 *
 * <p>Une photo prise a la connexion : pour l'etat a jour du compte (nom, mot de
 * passe provisoire), relire l'{@link Utilisateur} en base avec {@link #getId()}.</p>
 *
 * <p>Les droits « ROLE_... » ne disent que deux choses : connecte, et
 * super-administrateur. Les droits dans une organisation (proprietaire,
 * administrateur, membre) sont verifies par {@link Droits}, organisation par
 * organisation.</p>
 */
public class CompteConnecte implements UserDetails {

    private final Long id;
    private final String email;
    private final String nom;
    /** Le mot de passe chiffre, dont Spring a besoin pour verifier la connexion. */
    private final String motDePasse;
    private final boolean superAdmin;
    private final boolean actif;

    /**
     * Prend la « photo » d'un compte au moment de la connexion : on recopie
     * ce dont Spring Security et les pages ont besoin.
     *
     * @param utilisateur le compte lu en base
     */
    public CompteConnecte(Utilisateur utilisateur) {
        this.id = utilisateur.getId();
        this.email = utilisateur.getEmail();
        this.nom = utilisateur.getNom();
        this.motDePasse = utilisateur.getMotDePasse();
        this.superAdmin = utilisateur.isSuperAdmin();
        this.actif = utilisateur.isActif();
    }

    /** @return l'identifiant du compte en base, pour le relire a jour */
    public Long getId() {
        return id;
    }

    /** @return l'adresse e-mail du compte, telle qu'a la connexion */
    public String getEmail() {
        return email;
    }

    /** @return le nom de la personne, tel qu'a la connexion */
    public String getNom() {
        return nom;
    }

    /** @return true si le compte etait super-administrateur a la connexion */
    public boolean isSuperAdmin() {
        return superAdmin;
    }

    /**
     * Les droits generaux que Spring Security connait : tout le monde a
     * ROLE_UTILISATEUR, le super-administrateur a en plus ROLE_SUPER_ADMIN
     * (c'est lui qu'exige {@code hasRole("SUPER_ADMIN")} dans ConfigSecurite).
     *
     * @return la liste des droits du compte
     */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> droits = new ArrayList<>();
        droits.add(new SimpleGrantedAuthority("ROLE_UTILISATEUR"));
        if (superAdmin) {
            droits.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
        }
        return droits;
    }

    /** @return le mot de passe chiffre, que Spring compare a celui tape */
    @Override
    public String getPassword() {
        return motDePasse;
    }

    /** @return l'identifiant de connexion pour Spring, ici l'adresse e-mail */
    @Override
    public String getUsername() {
        return email;
    }

    /** @return true si le compte est actif ; false bloque la connexion */
    @Override
    public boolean isEnabled() {
        return actif;
    }
}
