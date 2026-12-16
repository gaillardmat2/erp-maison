package fr.erpmaison.securite;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Utilisateur;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.UUID;

/**
 * La connexion unique (etape 3) : l'ERP devient « fournisseur d'identite »
 * pour les apps branchees dessus, avec le standard OpenID Connect.
 *
 * <h2>Le parcours, vu d'une app comme Presences</h2>
 * <ol>
 *   <li>La personne clique « Se connecter avec l'ERP » dans Presences.</li>
 *   <li>Presences l'envoie sur /oauth2/authorize de l'ERP.</li>
 *   <li>Si elle n'est pas connectee a l'ERP, elle passe par /connexion, puis
 *       revient automatiquement a l'etape 2.</li>
 *   <li>L'ERP la renvoie vers Presences avec un code a usage unique.</li>
 *   <li>Presences echange ce code contre un « badge » signe (le jeton
 *       d'identite) sur /oauth2/token, en presentant son secret.</li>
 *   <li>Presences lit l'adresse e-mail dans le badge, verifie la signature
 *       avec la cle publique de l'ERP (/oauth2/jwks), et ouvre sa session.</li>
 * </ol>
 *
 * <p>Toutes ces adresses (/oauth2/..., /.well-known/...) sont gerees par
 * Spring Authorization Server. Cette classe ne fait que le regler. Les apps
 * autorisees sont dans {@link ClientsConnus}.</p>
 */
@Configuration
public class ConfigConnexionUnique {

    /**
     * Les regles de securite des adresses de la connexion unique. {@code @Order(1)}
     * les fait passer avant celles du reste de l'ERP (ConfigSecurite), qui
     * s'appliquent a toutes les autres adresses.
     *
     * @param http l'outil de Spring pour decrire les regles
     * @return la chaine de filtres des adresses /oauth2/... et /.well-known/...
     * @throws Exception si Spring ne peut pas construire la chaine
     */
    @Bean
    @Order(1)
    public SecurityFilterChain chaineConnexionUnique(HttpSecurity http) throws Exception {
        OAuth2AuthorizationServerConfiguration.applyDefaultSecurity(http);
        // OpenID Connect : le badge contient l'identite de la personne.
        http.getConfigurer(OAuth2AuthorizationServerConfigurer.class).oidc(Customizer.withDefaults());
        // Une personne non connectee qui arrive d'une app est envoyee sur la page de connexion.
        http.exceptionHandling(refus -> refus.defaultAuthenticationEntryPointFor(
                new LoginUrlAuthenticationEntryPoint("/connexion"),
                new MediaTypeRequestMatcher(MediaType.TEXT_HTML)));
        // Les apps peuvent aussi demander l'identite avec un jeton d'acces (adresse /userinfo).
        http.oauth2ResourceServer(serveur -> serveur.jwt(Customizer.withDefaults()));
        return http.build();
    }

    /**
     * La paire de cles qui signe les badges. La cle privee signe (elle ne quitte
     * jamais l'ERP) ; la cle publique, publiee sur /oauth2/jwks, permet aux apps
     * de verifier qu'un badge vient bien de l'ERP.
     *
     * <p>Elle est tiree au hasard a chaque demarrage. Consequence acceptee :
     * une connexion en cours pendant un redemarrage de l'ERP echoue, et il
     * suffit de recommencer. Les apps telechargent la nouvelle cle toutes seules.</p>
     *
     * @return la source de cles utilisee par Spring Authorization Server
     * @throws NoSuchAlgorithmException jamais en pratique : RSA est toujours disponible en Java
     */
    @Bean
    public JWKSource<SecurityContext> clesDeSignature() throws NoSuchAlgorithmException {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
        generateur.initialize(2048);
        KeyPair paire = generateur.generateKeyPair();
        RSAKey cle = new RSAKey.Builder((RSAPublicKey) paire.getPublic())
                .privateKey((RSAPrivateKey) paire.getPrivate())
                .keyID(UUID.randomUUID().toString())
                .build();
        return new ImmutableJWKSet<>(new JWKSet(cle));
    }

    /**
     * Lit et verifie les jetons signes par l'ERP. Sert a l'adresse /userinfo.
     *
     * @param cles les cles de signature de l'ERP
     * @return le lecteur de jetons
     */
    @Bean
    public JwtDecoder lecteurDeJetons(JWKSource<SecurityContext> cles) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(cles);
    }

    /**
     * Les reglages generaux. L'« emetteur » est l'adresse publique de l'ERP :
     * elle est ecrite dans chaque badge, et les apps verifient qu'elle est la
     * bonne.
     *
     * @param adresse l'adresse publique de l'ERP (variable ERP_ADRESSE_PUBLIQUE)
     * @return les reglages de Spring Authorization Server
     */
    @Bean
    public AuthorizationServerSettings reglagesConnexionUnique(@Value("${erp.adresse-publique}") String adresse) {
        String emetteur = adresse.endsWith("/") ? adresse.substring(0, adresse.length() - 1) : adresse;
        return AuthorizationServerSettings.builder().issuer(emetteur).build();
    }

    /**
     * Ajoute au badge d'identite ce dont les apps ont besoin : l'adresse
     * e-mail (toujours), « email_verified » (true seulement si l'adresse est
     * prouvee) et le nom de la personne. Presences retrouve le moniteur grace
     * a l'adresse e-mail, et refuse la connexion si email_verified vaut false.
     * Seul le badge d'identite (id_token) est complete ; le jeton d'acces ne
     * change pas.
     *
     * @param utilisateurs les comptes de l'ERP
     * @return la fonction que Spring appelle au moment de fabriquer chaque jeton
     */
    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> contenuDuBadge(UtilisateurDepot utilisateurs) {
        return contexte -> {
            if (!OidcParameterNames.ID_TOKEN.equals(contexte.getTokenType().getValue())) {
                return;
            }
            // Un compte desactive n'obtient pas de badge, meme si sa session ERP est encore ouverte.
            utilisateurs.findByEmail(contexte.getPrincipal().getName())
                    .filter(Utilisateur::isActif)
                    .ifPresent(utilisateur -> {
                contexte.getClaims().claim("email", utilisateur.getEmail());
                // Les apps ne doivent faire confiance qu'a une adresse prouvee :
                // voir Utilisateur.emailVerifie et la migration V3.
                contexte.getClaims().claim("email_verified", utilisateur.isEmailVerifie());
                contexte.getClaims().claim("name", utilisateur.getNom());
            });
        };
    }
}
