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
 *       la documentation, la page d'erreur, les pages ouvertes par un lien
 *       recu par e-mail (invitation, mot de passe oublie), et la page « fin de
 *       session » ouverte par une app apres sa deconnexion.</li>
 *   <li>/organisations : reserve au super-administrateur.</li>
 *   <li>Tout le reste : il faut etre connecte. Les droits dans une
 *       organisation sont ensuite verifies par {@link Droits}.</li>
 * </ul>
 */
@Configuration
public class ConfigSecurite {

    /**
     * Decrit les regles d'acces ci-dessus, la page de connexion et la
     * deconnexion. Spring appelle cette methode une seule fois, au demarrage.
     * L'ordre des {@code requestMatchers} compte : la premiere regle qui
     * correspond a l'adresse s'applique.
     *
     * @param http    l'objet fourni par Spring pour decrire les regles
     * @param clients les apps connues : apres la deconnexion, on ne renvoie que vers l'une d'elles
     * @return la chaine de filtres de securite que Spring applique a chaque requete
     * @throws Exception si la configuration est incoherente (erreur au demarrage)
     */
    @Bean
    public SecurityFilterChain chaine(HttpSecurity http, ClientsConnus clients) throws Exception {
        http
                .authorizeHttpRequests(acces -> acces
                        .requestMatchers("/connexion", "/css/**", "/js/**", "/docs/**",
                                "/favicon.svg", "/error").permitAll()
                        // Les liens recus par e-mail s'ouvrent sans etre connecte ; la fin de
                        // session (FinDeSessionController) aussi : elle traite les deux cas.
                        .requestMatchers("/invitation/**", "/mot-de-passe-oublie", "/fin-de-session",
                                "/reinitialisation/**").permitAll()
                        // Les sites publics des organisations (etape 6) : ouverts a tous.
                        // SitePublicService refuse lui-meme un site non publie.
                        .requestMatchers("/s/**").permitAll()
                        .requestMatchers("/organisations/**").hasRole("SUPER_ADMIN")
                        .anyRequest().authenticated())
                .formLogin(connexion -> connexion
                        .loginPage("/connexion")
                        .usernameParameter("email")
                        .passwordParameter("motDePasse")
                        // Sans « true » : apres la connexion, on revient a la page
                        // demandee. Indispensable pour la connexion unique : une app
                        // qui envoie vers l'ERP (Presences) doit recevoir sa reponse
                        // une fois la personne connectee, pas l'accueil de l'ERP.
                        .defaultSuccessUrl("/")
                        .failureUrl("/connexion?echec")
                        .permitAll())
                .logout(sortie -> sortie
                        .logoutUrl("/deconnexion")
                        // Apres la deconnexion : la page de connexion de l'ERP, ou celle
                        // de l'app si la personne venait de la page « fin de session »
                        // (parametre app). Seule une app connue est acceptee.
                        .logoutSuccessHandler((requete, reponse, authentification) -> reponse.sendRedirect(
                                clients.pageDeConnexion(requete.getParameter("app"))
                                        .orElse(requete.getContextPath() + "/connexion?sortie"))))
                .exceptionHandling(refus -> refus.accessDeniedPage("/acces-refuse"))
                // Par defaut, aucune page de l'ERP ne peut etre affichee dans un cadre (iframe),
                // pour empecher un autre site de la pieger. On l'autorise pour l'ERP lui-meme
                // (« sameOrigin ») : l'Atelier IA montre l'aperçu de l'app dans un cadre.
                .headers(entetes -> entetes.frameOptions(cadres -> cadres.sameOrigin()));
        return http.build();
    }

    /**
     * L'outil qui chiffre les mots de passe (et verifie ceux tapes a la
     * connexion) avec BCrypt, l'algorithme conseille par Spring.
     *
     * @return le chiffreur, partage par toute l'application
     */
    @Bean
    public PasswordEncoder chiffreur() {
        return new BCryptPasswordEncoder();
    }
}
