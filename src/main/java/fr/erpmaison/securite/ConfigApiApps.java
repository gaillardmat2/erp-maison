package fr.erpmaison.securite;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.web.SecurityFilterChain;

/**
 * La porte d'entree des apps branchees sur l'ERP : les adresses /api/...
 *
 * <p>Ici, ce ne sont pas des personnes qui se connectent, mais des
 * applications (Presences). Chacune s'identifie a chaque requete avec son
 * identifiant et son secret, les memes que pour la connexion unique
 * ({@link ClientsConnus}), envoyes en « HTTP Basic ». Pas de session, pas de
 * page de connexion, pas de jeton CSRF : une requete sans identifiants valables
 * recoit simplement 401.</p>
 *
 * <p>{@code @Order(2)} : apres la connexion unique (1), avant les regles des
 * pages de l'ERP (ConfigSecurite), qui s'appliquent au reste.</p>
 */
@Configuration
public class ConfigApiApps {

    /** Le role donne a une app authentifiee. */
    public static final String ROLE_APP = "APP";

    /**
     * Les regles de securite des adresses /api/...
     *
     * @param http      l'outil de Spring pour decrire les regles
     * @param clients   les apps connues, avec leur secret chiffre
     * @param chiffreur verifie le secret presente (BCrypt, comme les mots de passe)
     * @return la chaine de filtres des adresses /api/...
     * @throws Exception si Spring ne peut pas construire la chaine
     */
    @Bean
    @Order(2)
    public SecurityFilterChain chaineApi(HttpSecurity http, ClientsConnus clients, PasswordEncoder chiffreur)
            throws Exception {
        // Pas declare comme @Bean : il ne doit servir qu'aux adresses /api/...
        // Et un gestionnaire SANS parent : sinon, un e-mail et un mot de passe
        // de personne seraient aussi essayes ici, et /api servirait a tester des
        // mots de passe. Seules les apps peuvent s'y authentifier.
        DaoAuthenticationProvider verificateur = new DaoAuthenticationProvider();
        verificateur.setUserDetailsService(apps(clients));
        verificateur.setPasswordEncoder(chiffreur);
        http.securityMatcher("/api/**")
                .authenticationManager(new ProviderManager(verificateur))
                .authorizeHttpRequests(regles -> regles.anyRequest().hasRole(ROLE_APP))
                .httpBasic(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /**
     * Transforme une app connue en « compte » que Spring Security sait verifier :
     * son identifiant, son secret chiffre et le role APP.
     *
     * @param clients les apps connues
     * @return la fonction « identifiant → compte de l'app »
     */
    static UserDetailsService apps(ClientsConnus clients) {
        return identifiant -> {
            RegisteredClient app = clients.findByClientId(identifiant);
            if (app == null) {
                throw new UsernameNotFoundException("App inconnue : " + identifiant);
            }
            return User.withUsername(app.getClientId())
                    .password(app.getClientSecret())
                    .roles(ROLE_APP)
                    .build();
        };
    }
}
