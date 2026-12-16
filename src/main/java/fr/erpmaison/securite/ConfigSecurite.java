package fr.erpmaison.securite;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Qui peut ouvrir quelle adresse.
 *
 * <ul>
 *   <li>Sans connexion : la page de connexion, la feuille de style, les scripts,
 *       la documentation et la page d'erreur.</li>
 *   <li>/organisations : reserve au super-administrateur.</li>
 *   <li>Tout le reste : il faut etre connecte. Les droits dans une
 *       organisation sont ensuite verifies par {@link Droits}.</li>
 * </ul>
 */
@Configuration
public class ConfigSecurite {

    @Bean
    public SecurityFilterChain chaine(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(acces -> acces
                        .requestMatchers("/connexion", "/css/**", "/js/**", "/docs/**",
                                "/favicon.svg", "/error").permitAll()
                        .requestMatchers("/organisations/**").hasRole("SUPER_ADMIN")
                        .anyRequest().authenticated())
                .formLogin(connexion -> connexion
                        .loginPage("/connexion")
                        .usernameParameter("email")
                        .passwordParameter("motDePasse")
                        .defaultSuccessUrl("/", true)
                        .failureUrl("/connexion?echec")
                        .permitAll())
                .logout(sortie -> sortie
                        .logoutUrl("/deconnexion")
                        .logoutSuccessUrl("/connexion?sortie"))
                .exceptionHandling(refus -> refus.accessDeniedPage("/acces-refuse"));
        return http.build();
    }

    /** Les mots de passe sont chiffres avec BCrypt, l'algorithme conseille par Spring. */
    @Bean
    public PasswordEncoder chiffreur() {
        return new BCryptPasswordEncoder();
    }
}
