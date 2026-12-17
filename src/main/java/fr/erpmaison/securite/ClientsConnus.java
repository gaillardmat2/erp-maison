package fr.erpmaison.securite;

import fr.erpmaison.depot.SiteCodeDepot;
import fr.erpmaison.domaine.SiteCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Les applications autorisees a utiliser la connexion unique de l'ERP.
 *
 * <p>Deux sortes d'apps :</p>
 * <ul>
 *   <li>Presences, gardee en memoire. Elle n'est enregistree que si ses deux
 *       reglages sont renseignes (variables ERP_PRESENCES_ADRESSE et
 *       ERP_PRESENCES_SECRET) ;</li>
 *   <li>les sites codes (etape 7), inscrits par les administrateurs des
 *       organisations et lus en base (table site_code) a chaque demande : un
 *       site desinscrit ou une cle changee comptent aussitot.</li>
 * </ul>
 *
 * <p>Une app est reconnue par deux choses :</p>
 * <ul>
 *   <li>son identifiant et son secret (un mot de passe partage entre l'ERP et
 *       l'app), qu'elle presente pour obtenir le badge d'une personne ;</li>
 *   <li>son adresse de retour : l'ERP ne renvoie la personne connectee que la,
 *       jamais vers un autre site.</li>
 * </ul>
 */
@Component
public class ClientsConnus implements RegisteredClientRepository {

    /** L'identifiant de Presences aupres de l'ERP. */
    public static final String PRESENCES = "presences";

    /** Les apps connues, rangees par identifiant. */
    private final Map<String, RegisteredClient> clients = new HashMap<>();

    /** Pour chaque app connue, sa page de connexion (ou l'on revient apres la fin de session). */
    private final Map<String, String> pagesDeConnexion = new HashMap<>();

    /** Les sites codes inscrits par les organisations. */
    private final SiteCodeDepot sitesCodes;

    /**
     * Enregistre Presences si ses deux reglages sont renseignes.
     *
     * @param adressePresences l'adresse publique de Presences
     *                         (« https://presences-78m8.onrender.com »), vide si non configuree
     * @param secret           le secret partage avec Presences, vide si non configure
     * @param chiffreur        chiffre le secret avant de le garder en memoire, comme un mot de passe
     * @param sitesCodes       les sites codes inscrits en base
     */
    public ClientsConnus(@Value("${erp.presences.adresse:}") String adressePresences,
                         @Value("${erp.presences.secret:}") String secret,
                         PasswordEncoder chiffreur, SiteCodeDepot sitesCodes) {
        this.sitesCodes = sitesCodes;
        if (!adressePresences.isBlank() && !secret.isBlank()) {
            // Espaces autour retires : un retour a la ligne colle avec l'adresse
            // fausserait l'adresse de retour de la connexion unique.
            String propre = adressePresences.trim();
            String adresse = propre.endsWith("/") ? propre.substring(0, propre.length() - 1) : propre;
            save(RegisteredClient.withId(PRESENCES)
                    .clientId(PRESENCES)
                    .clientName("Présences")
                    // Espaces autour retires, comme partout ailleurs (un secret
                    // colle avec un retour a la ligne en trop marcherait ici et
                    // pas pour l'annuaire).
                    .clientSecret(chiffreur.encode(secret.trim()))
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    // L'adresse ou Spring Security, dans Presences, attend la reponse.
                    .redirectUri(adresse + "/login/oauth2/code/erp")
                    .scope(OidcScopes.OPENID)
                    .scope(OidcScopes.PROFILE)
                    .scope(OidcScopes.EMAIL)
                    // Pas d'ecran « Autorisez-vous Presences a... » : c'est notre propre app.
                    .clientSettings(ClientSettings.builder().requireAuthorizationConsent(false).build())
                    .build());
            pagesDeConnexion.put(PRESENCES, adresse + "/login?deconnecte");
        }
    }

    /**
     * La page de connexion d'une app connue. Sert a la page « fin de session »
     * pour renvoyer la personne vers l'app, et seulement vers une app connue :
     * jamais vers une adresse choisie par celui qui a fabrique le lien.
     *
     * @param clientId l'identifiant de l'app (« presences »)
     * @return l'adresse de sa page de connexion, ou vide si l'app est inconnue
     */
    public Optional<String> pageDeConnexion(String clientId) {
        if (clientId == null) {
            return Optional.empty();
        }
        if (pagesDeConnexion.containsKey(clientId)) {
            return Optional.of(pagesDeConnexion.get(clientId));
        }
        return sitesCodes.findByClientId(clientId).map(SiteCode::getPageDeconnexion);
    }

    /**
     * Garde une app en memoire.
     *
     * @param client l'app a enregistrer
     */
    @Override
    public void save(RegisteredClient client) {
        clients.put(client.getId(), client);
    }

    /**
     * Cherche une app par son identifiant interne.
     *
     * @param id l'identifiant interne de l'app (le meme que celui qu'elle presente)
     * @return l'app, ou null si elle est inconnue
     */
    @Override
    public RegisteredClient findById(String id) {
        return findByClientId(id);
    }

    /**
     * Cherche une app par l'identifiant qu'elle presente a l'ERP. Ici, les deux
     * identifiants sont les memes.
     *
     * @param clientId l'identifiant presente par l'app (« presences », « site-k3x9... »)
     * @return l'app, ou null si elle est inconnue
     */
    @Override
    public RegisteredClient findByClientId(String clientId) {
        if (clientId == null) {
            return null;
        }
        RegisteredClient enMemoire = clients.get(clientId);
        if (enMemoire != null) {
            return enMemoire;
        }
        return sitesCodes.findByClientId(clientId)
                // Le site d'une organisation desactivee ne fonctionne plus.
                .filter(site -> site.getOrganisation().isActive())
                .map(ClientsConnus::client).orElse(null);
    }

    /**
     * Decrit un site code a Spring Authorization Server. Avec une adresse de
     * retour, il peut faire se connecter les membres (« code d'autorisation »,
     * comme Presences) ; sans, il ne sert qu'a l'API (HTTP Basic), et toute
     * demande de connexion est refusee.
     *
     * @param site le site code
     * @return sa description pour la connexion unique
     */
    private static RegisteredClient client(SiteCode site) {
        RegisteredClient.Builder description = RegisteredClient.withId(site.getClientId())
                .clientId(site.getClientId())
                .clientName(site.getNom())
                // Deja chiffre avec BCrypt a l'inscription (SiteCodeService).
                .clientSecret(site.getSecretChiffre())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .clientSettings(ClientSettings.builder().requireAuthorizationConsent(false).build());
        if (site.getAdresseRetour() != null) {
            description.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri(site.getAdresseRetour())
                    .scope(OidcScopes.OPENID)
                    .scope(OidcScopes.PROFILE)
                    .scope(OidcScopes.EMAIL);
        } else {
            // Spring demande au moins une sorte d'acces. Celle-ci (« rafraichir
            // un jeton ») ne donne rien : sans connexion, aucun jeton n'a jamais
            // ete remis a ce site. Il ne se sert que de l'API (HTTP Basic).
            description.authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN);
        }
        return description.build();
    }
}
