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
    private final String motDePasse;
    private final boolean superAdmin;
    private final boolean actif;

    public CompteConnecte(Utilisateur utilisateur) {
        this.id = utilisateur.getId();
        this.email = utilisateur.getEmail();
        this.nom = utilisateur.getNom();
        this.motDePasse = utilisateur.getMotDePasse();
        this.superAdmin = utilisateur.isSuperAdmin();
        this.actif = utilisateur.isActif();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getNom() {
        return nom;
    }

    public boolean isSuperAdmin() {
        return superAdmin;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> droits = new ArrayList<>();
        droits.add(new SimpleGrantedAuthority("ROLE_UTILISATEUR"));
        if (superAdmin) {
            droits.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
        }
        return droits;
    }

    @Override
    public String getPassword() {
        return motDePasse;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return actif;
    }
}
