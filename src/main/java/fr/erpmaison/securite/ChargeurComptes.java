package fr.erpmaison.securite;

import fr.erpmaison.depot.UtilisateurDepot;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Ce que Spring Security appelle quand quelqu'un se connecte : retrouver le
 * compte a partir de l'adresse e-mail tapee. Spring compare ensuite le mot de
 * passe lui-meme.
 */
@Service
public class ChargeurComptes implements UserDetailsService {

    private final UtilisateurDepot utilisateurs;

    public ChargeurComptes(UtilisateurDepot utilisateurs) {
        this.utilisateurs = utilisateurs;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        String adresse = email == null ? "" : email.trim().toLowerCase();
        return utilisateurs.findByEmail(adresse)
                .map(CompteConnecte::new)
                .orElseThrow(() -> new UsernameNotFoundException("Aucun compte pour " + adresse));
    }
}
