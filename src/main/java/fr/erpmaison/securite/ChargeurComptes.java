package fr.erpmaison.securite;

import fr.erpmaison.depot.UtilisateurDepot;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import java.util.Locale;

/**
 * Ce que Spring Security appelle quand quelqu'un se connecte : retrouver le
 * compte a partir de l'adresse e-mail tapee. Spring compare ensuite le mot de
 * passe lui-meme.
 */
@Service
public class ChargeurComptes implements UserDetailsService {

    /** Acces aux comptes enregistres en base. */
    private final UtilisateurDepot utilisateurs;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme le depot
     * (« injection de dependances »).
     *
     * @param utilisateurs le depot des comptes
     */
    public ChargeurComptes(UtilisateurDepot utilisateurs) {
        this.utilisateurs = utilisateurs;
    }

    /**
     * Retrouve le compte qui correspond a l'adresse tapee sur la page de
     * connexion. L'adresse est nettoyee (espaces, majuscules) comme a
     * l'enregistrement. Spring verifie ensuite le mot de passe et que le
     * compte est actif.
     *
     * @param email l'adresse e-mail tapee par la personne ; peut etre null
     * @return le compte, emballe dans un {@link CompteConnecte}
     * @throws UsernameNotFoundException si aucun compte n'a cette adresse
     *         (Spring affiche alors « identifiants incorrects », sans dire
     *         lequel des deux est faux)
     */
    @Override
    public UserDetails loadUserByUsername(String email) {
        String adresse = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return utilisateurs.findByEmail(adresse)
                .map(CompteConnecte::new)
                .orElseThrow(() -> new UsernameNotFoundException("Aucun compte pour " + adresse));
    }
}
