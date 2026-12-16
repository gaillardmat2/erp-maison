package fr.erpmaison.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Envoie un e-mail par l'API web de Brevo.
 *
 * <p>Pourquoi une API web et pas SMTP : Render bloque les ports SMTP sur ses
 * services gratuits. L'API passe par HTTPS, comme une page web — c'est la voie
 * deja utilisee par Presences.</p>
 *
 * <p>Sans cle Brevo (poste de developpement, tests), rien ne part : le message
 * est ecrit dans les journaux du serveur et {@link #envoyer} renvoie false.
 * C'est a l'appelant de prevoir une autre voie (afficher le lien a
 * l'administrateur, par exemple).</p>
 */
@Service
public class CourrielService {

    private static final Logger LOG = LoggerFactory.getLogger(CourrielService.class);
    /** L'adresse de l'API de Brevo qui envoie un e-mail. */
    private static final String ADRESSE_BREVO = "https://api.brevo.com/v3/smtp/email";

    /** Transforme le message en texte JSON, le format attendu par Brevo. */
    private final ObjectMapper json;
    /** La cle d'API Brevo (secrete) ; vide si l'envoi n'est pas configure. */
    private final String cle;
    private final String expediteur;
    private final String nomExpediteur;
    /** Le client web qui appelle Brevo ; abandonne apres 10 s sans connexion. */
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /**
     * Constructeur appele par Spring, qui lit les reglages erp.courriel.* de
     * la configuration (vides par defaut).
     *
     * @param json          l'outil JSON fourni par Spring
     * @param cle           la cle d'API Brevo
     * @param expediteur    l'adresse e-mail qui apparait comme expediteur
     * @param nomExpediteur le nom qui apparait comme expediteur
     */
    public CourrielService(ObjectMapper json,
                           @Value("${erp.courriel.brevo-cle:}") String cle,
                           @Value("${erp.courriel.expediteur:}") String expediteur,
                           @Value("${erp.courriel.nom-expediteur:ERP maison}") String nomExpediteur) {
        this.json = json;
        this.cle = cle;
        this.expediteur = expediteur;
        this.nomExpediteur = nomExpediteur;
    }

    /**
     * Dit si l'envoi d'e-mails est configure.
     *
     * @return true si la cle Brevo et l'adresse d'expediteur sont renseignees
     */
    public boolean estActif() {
        return !cle.isBlank() && !expediteur.isBlank();
    }

    /**
     * Envoie un e-mail en texte simple. Ne leve jamais d'erreur : un e-mail
     * qui ne part pas ne doit pas faire echouer l'action en cours. Chaque cas
     * (envoye, refuse, echec) est ecrit dans les journaux du serveur.
     *
     * @param destinataire l'adresse e-mail du destinataire
     * @param sujet        l'objet de l'e-mail
     * @param texte        le contenu, en texte simple
     * @return true si Brevo a accepte l'e-mail ; false si l'envoi n'est pas
     *         configure, si Brevo l'a refuse ou si l'appel a echoue
     */
    public boolean envoyer(String destinataire, String sujet, String texte) {
        if (!estActif()) {
            LOG.info("[E-MAIL NON ENVOYÉ : envoi non configuré] à {} — {}\n{}", destinataire, sujet, texte);
            return false;
        }
        try {
            Map<String, Object> message = Map.of(
                    "sender", Map.of("name", nomExpediteur, "email", expediteur),
                    "to", List.of(Map.of("email", destinataire)),
                    "subject", sujet,
                    "textContent", texte);
            HttpRequest requete = HttpRequest.newBuilder(URI.create(ADRESSE_BREVO))
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", cle)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(message)))
                    .build();
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 == 2) {
                LOG.info("[E-MAIL] envoyé à {} : {}", destinataire, sujet);
                return true;
            }
            LOG.error("[E-MAIL] Brevo a refusé l'envoi à {} (code {}) : {}", destinataire,
                    reponse.statusCode(), reponse.body());
            return false;
        } catch (InterruptedException interruption) {
            Thread.currentThread().interrupt();
            LOG.error("[E-MAIL] envoi interrompu pour {}", destinataire);
            return false;
        } catch (Exception erreur) {
            LOG.error("[E-MAIL] échec de l'envoi à {} : {}", destinataire, erreur.getMessage());
            return false;
        }
    }
}
