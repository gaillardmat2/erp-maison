package fr.erpmaison.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.Duration;

/**
 * La porte vers Claude (l'API d'Anthropic), pour l'Atelier IA.
 *
 * <p>C'est une interface : en vrai, {@link ClientClaudeHttp} appelle l'API sur
 * Internet ; dans les tests, un faux client renvoie des reponses ecrites
 * d'avance (aucun appel reel, aucun frais, et des tests qui ne dependent pas
 * du reseau).</p>
 */
public interface ClientClaude {

    /**
     * Dit si l'IA est utilisable (une cle d'API est configuree).
     *
     * @return true si on peut appeler Claude
     */
    boolean estConfigure();

    /**
     * Envoie une demande a l'API « Messages » et renvoie sa reponse.
     *
     * @param demande le corps de la demande, en JSON : system, tools, messages
     *                (le modele et la longueur maximale sont ajoutes ici)
     * @param attente le temps maximal d'attente de la reponse (le reste du
     *                temps accorde a l'echange : l'Atelier ne depasse jamais sa limite)
     * @return la reponse de Claude, en JSON : « content » (textes et demandes
     *         d'outils) et « stop_reason » : « tool_use » (il attend le resultat
     *         de ses outils), « end_turn » (il a fini), ou « max_tokens » (reponse
     *         coupee car trop longue ; ses demandes d'outils peuvent etre incompletes)
     * @throws fr.erpmaison.erreur.ErreurMetier si Claude ne repond pas, ou
     *         repond par une erreur (cle refusee, trop de demandes...)
     */
    JsonNode envoyer(ObjectNode demande, Duration attente);
}
