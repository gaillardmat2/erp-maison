package fr.erpmaison.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.erpmaison.erreur.ErreurMetier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Le vrai client de Claude : un appel HTTPS a l'API « Messages » d'Anthropic
 * (https://api.anthropic.com/v1/messages), avec la cle lue dans la variable
 * d'environnement ANTHROPIC_API_KEY. Aucune bibliotheque en plus : le client
 * HTTP de Java et Jackson (deja la pour le JSON) suffisent.
 *
 * <p>Sans cle, l'Atelier IA affiche comment la configurer, et rien n'est envoye.</p>
 */
@Component
public class ClientClaudeHttp implements ClientClaude {

    private static final Logger JOURNAL = LoggerFactory.getLogger(ClientClaudeHttp.class);

    /** L'adresse de l'API « Messages ». */
    private static final URI ADRESSE = URI.create("https://api.anthropic.com/v1/messages");

    /** La version de l'API attendue par Anthropic (en-tete obligatoire). */
    private static final String VERSION_API = "2023-06-01";

    /** L'attente maximale d'une seule reponse de Claude. */
    private static final Duration ATTENTE_MAX = Duration.ofSeconds(120);

    /** La longueur maximale d'une reponse de Claude (en « jetons », environ 3/4 de mot). */
    private static final int LONGUEUR_MAXIMALE = 4096;

    private final ObjectMapper json;
    private final String cle;
    private final String modele;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /**
     * Prepare le client.
     *
     * @param json   pour lire et ecrire le JSON
     * @param cle    la cle d'API d'Anthropic (vide : IA desactivee)
     * @param modele le modele de Claude a utiliser (« claude-sonnet-5-5 »)
     */
    public ClientClaudeHttp(ObjectMapper json, @Value("${erp.ia.cle:}") String cle,
                            @Value("${erp.ia.modele:claude-sonnet-5-5}") String modele) {
        this.json = json;
        // Espaces autour retires : une cle collee avec un retour a la ligne serait refusee.
        this.cle = cle.trim();
        this.modele = modele.trim();
    }

    /**
     * Dit si une cle d'API est configuree.
     *
     * @return true si la cle n'est pas vide
     */
    @Override
    public boolean estConfigure() {
        return !cle.isEmpty();
    }

    /**
     * Envoie la demande a Claude et attend sa reponse (construire une app
     * demande parfois plusieurs dizaines de secondes).
     *
     * @param demande le corps de la demande (system, tools, messages)
     * @param attente le temps maximal d'attente (deux minutes au plus)
     * @return la reponse de Claude, en JSON
     * @throws ErreurMetier si l'IA n'est pas configuree, ou si l'appel echoue
     */
    @Override
    public JsonNode envoyer(ObjectNode demande, Duration attente) {
        if (!estConfigure()) {
            throw new ErreurMetier("L'IA n'est pas configurée : ajoutez la variable ANTHROPIC_API_KEY dans Render.");
        }
        demande.put("model", modele);
        demande.put("max_tokens", LONGUEUR_MAXIMALE);
        try {
            HttpRequest requete = HttpRequest.newBuilder(ADRESSE)
                    .timeout(attente.compareTo(ATTENTE_MAX) > 0 ? ATTENTE_MAX : attente)
                    .header("x-api-key", cle)
                    .header("anthropic-version", VERSION_API)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(demande)))
                    .build();
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() != 200) {
                // Le detail (sans la cle) va dans les journaux ; la personne recoit une phrase claire.
                JOURNAL.warn("Claude a repondu {} : {}", reponse.statusCode(), reponse.body());
                throw new ErreurMetier(messagePour(reponse.statusCode()));
            }
            return json.readTree(reponse.body());
        } catch (IOException panne) {
            JOURNAL.warn("Appel a Claude impossible : {}", panne.getMessage());
            throw new ErreurMetier("Claude ne répond pas pour le moment. Réessayez dans un instant.");
        } catch (InterruptedException interruption) {
            // On remet le drapeau « interrompu » : c'est la regle en Java quand on l'attrape.
            Thread.currentThread().interrupt();
            throw new ErreurMetier("La demande à Claude a été interrompue. Réessayez.");
        }
    }

    /**
     * La phrase a montrer pour un code d'erreur de l'API.
     *
     * @param code le code HTTP renvoye par l'API (401, 429, 529...)
     * @return une explication simple, en francais
     */
    static String messagePour(int code) {
        return switch (code) {
            case 401, 403 -> "La clé ANTHROPIC_API_KEY est refusée par Anthropic : vérifiez-la dans Render.";
            // Un 400 vient souvent d'un credit epuise (« credit balance is too low ») ou d'une conversation trop longue.
            case 400 -> "Claude a refusé la demande : vérifiez le crédit du compte sur console.anthropic.com, "
                    + "ou commencez une nouvelle conversation.";
            case 404 -> "Le modèle de Claude demandé n'existe pas : vérifiez la variable ERP_IA_MODELE dans Render.";
            case 413 -> "La conversation est devenue trop longue : commencez-en une nouvelle.";
            case 429 -> "Trop de demandes à Claude en peu de temps. Patientez une minute.";
            case 529, 503, 500 -> "Claude est surchargé pour le moment. Réessayez dans un instant.";
            default -> "Claude a répondu par une erreur (" + code + "). Réessayez.";
        };
    }
}
