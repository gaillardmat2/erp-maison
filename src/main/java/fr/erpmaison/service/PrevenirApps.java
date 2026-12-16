package fr.erpmaison.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * Previent Presences qu'un annuaire a change (etape 4).
 *
 * <p>Le message ne contient que le slug de l'organisation : « il y a du
 * nouveau chez aiki-jutsu-ciney ». Presences vient ensuite lire elle-meme
 * l'annuaire par l'API ({@code /api/annuaire/...}). Ainsi, meme un faux
 * message ne pourrait rien faire creer : seule la lecture de l'API compte.</p>
 *
 * <p>Le message part apres l'enregistrement (jamais pour un ajout annule) et
 * dans un fil a part : l'administrateur qui ajoute un membre n'attend pas
 * Presences, qui peut mettre une minute a se reveiller sur l'offre gratuite
 * de Render. Si Presences ne repond pas, ce n'est pas grave : elle relit
 * aussi l'annuaire toutes les heures et sur demande.</p>
 */
@Component
public class PrevenirApps {

    private static final Logger LOG = LoggerFactory.getLogger(PrevenirApps.class);

    /**
     * L'evenement publie par {@link MembreService#ajouter}.
     *
     * @param organisation le slug de l'organisation dont l'annuaire a change
     */
    public record AnnuaireModifie(String organisation) {
    }

    private final String adressePresences;
    private final String secret;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    /**
     * Constructeur appele par Spring. Garde l'adresse de Presences (sans « / »
     * final) et le secret, tous deux debarrasses des espaces au debut et a la
     * fin. Si l'un des deux est vide, aucun message ne partira.
     *
     * @param adressePresences l'adresse publique de Presences (variable ERP_PRESENCES_ADRESSE), vide si non reglee
     * @param secret           le secret partage avec Presences (variable ERP_PRESENCES_SECRET), vide si non regle
     */
    public PrevenirApps(@Value("${erp.presences.adresse:}") String adressePresences,
                        @Value("${erp.presences.secret:}") String secret) {
        String adresse = adressePresences.trim();
        this.adressePresences = adresse.endsWith("/") ? adresse.substring(0, adresse.length() - 1) : adresse;
        this.secret = secret.trim();
    }

    /**
     * Recoit l'evenement une fois l'ajout enregistre, et lance l'envoi du
     * message dans un fil a part. Ne fait rien si Presences n'est pas reglee.
     *
     * @param evenement l'organisation dont l'annuaire a change
     */
    @TransactionalEventListener
    public void annuaireModifie(AnnuaireModifie evenement) {
        if (adressePresences.isEmpty() || secret.isEmpty()) {
            return;
        }
        Thread.startVirtualThread(() -> envoyer(evenement.organisation()));
    }

    /**
     * Envoie le message a Presences : POST /api/erp/annuaire-modifie, avec
     * l'identifiant « presences » et le secret partage (authentification HTTP
     * Basic). Une erreur est seulement notee dans les journaux.
     *
     * @param organisation le slug de l'organisation
     */
    void envoyer(String organisation) {
        try {
            String identifiants = Base64.getEncoder().encodeToString(
                    ("presences:" + secret).getBytes(StandardCharsets.UTF_8));
            HttpRequest requete = HttpRequest.newBuilder(URI.create(adressePresences
                            + "/api/erp/annuaire-modifie?organisation="
                            + URLEncoder.encode(organisation, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(90))
                    .header("Authorization", "Basic " + identifiants)
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<Void> reponse = http.send(requete, HttpResponse.BodyHandlers.discarding());
            if (reponse.statusCode() >= 300) {
                LOG.warn("Presences a repondu {} au signal d'annuaire de {}", reponse.statusCode(), organisation);
            }
        } catch (InterruptedException interrompu) {
            Thread.currentThread().interrupt();
        } catch (Exception erreur) {
            LOG.warn("Presences n'a pas pu etre prevenue pour {} : {}", organisation, erreur.toString());
        }
    }
}
