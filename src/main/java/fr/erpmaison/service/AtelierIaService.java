package fr.erpmaison.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.erpmaison.depot.ConversationIaDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.domaine.ConversationIa;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * L'Atelier IA : creer une app du Studio en discutant avec Claude.
 *
 * <p>Comment se passe un echange (voir {@link #envoyer}) :</p>
 * <ol>
 *   <li>la personne ecrit (« une app pour les stages d'ete ») ;</li>
 *   <li>on envoie a Claude toute la conversation, les consignes et la liste
 *       des outils ({@link OutilsStudioIa}) ;</li>
 *   <li>Claude repond, souvent en demandant des outils (« definir_champs »...) :
 *       on les execute, on lui renvoie les resultats, et il continue ;</li>
 *   <li>quand il a fini, il ecrit un court message : l'aperçu se recharge et
 *       montre l'app telle qu'elle est maintenant.</li>
 * </ol>
 *
 * <p>Cette classe n'est volontairement PAS transactionnelle : un echange peut
 * durer des dizaines de secondes (attente de Claude), on ne garde pas la base
 * bloquee pendant ce temps. Chaque outil a sa propre transaction.</p>
 */
@Service
public class AtelierIaService {

    /** La taille maximale d'une conversation (JSON des messages), comme la colonne en base. */
    static final int MESSAGES_MAX = 190_000;

    /** La longueur maximale d'un message de la personne. */
    static final int TEXTE_MAX = 4000;

    /** Le nombre maximal d'allers-retours avec Claude pour un seul message (garde-fou). */
    static final int TOURS_MAX = 10;

    /** La duree maximale d'un echange (garde-fou : le navigateur n'attend pas indefiniment). */
    static final long DUREE_MAX_MS = 150_000;

    /**
     * La taille au-dela de laquelle on ne relance plus Claude pendant un echange.
     * Plus petite que MESSAGES_MAX : un dernier tour (reponse, resultats d'outils)
     * peut encore ajouter quelques dizaines de milliers de caracteres, et la
     * conversation doit toujours tenir dans sa colonne (200 000).
     */
    static final int MESSAGES_PENDANT = 150_000;

    /** Le temps minimal laisse a Claude pour repondre ; moins que ca, on s'arrete. */
    static final long ATTENTE_MIN_MS = 20_000;

    private static final Logger JOURNAL = LoggerFactory.getLogger(AtelierIaService.class);

    /** Les conversations ou Claude est en train de repondre (une seule reponse a la fois par conversation). */
    private final Set<Long> enCours = ConcurrentHashMap.newKeySet();

    /**
     * Une bulle de la conversation, telle qu'on l'affiche.
     *
     * @param auteur « moi » (la personne), « claude » (sa reponse) ou « action »
     *               (un outil utilise : « Champs définis », « Vue : Calendrier »...)
     * @param texte  le texte de la bulle
     */
    public record Bulle(String auteur, String texte) {
    }

    /**
     * Ou en est une conversation, pour l'ecran.
     *
     * @param bulles   toutes les bulles, dans l'ordre
     * @param appId    le numero de l'app construite, ou null si elle n'existe pas encore
     * @param terminee true si l'app a ete publiee
     */
    public record Etat(List<Bulle> bulles, Long appId, boolean terminee) {
    }

    private final ConversationIaDepot conversations;
    private final OutilsStudioIa outils;
    private final ClientClaude claude;
    private final StudioService studio;
    private final StudioChampDepot champs;
    private final StudioFicheDepot fiches;
    private final JournalService journal;
    private final ObjectMapper json;

    /**
     * Prepare l'Atelier IA.
     *
     * @param conversations les conversations enregistrees
     * @param outils        les outils que Claude peut utiliser
     * @param claude        la porte vers Claude (l'API d'Anthropic)
     * @param studio        les apps du Studio
     * @param champs        leurs champs (pour decrire le brouillon a Claude)
     * @param fiches        leurs fiches (pour les compter)
     * @param journal       le journal de l'organisation
     * @param json          pour lire et ecrire le JSON des messages
     */
    public AtelierIaService(ConversationIaDepot conversations, OutilsStudioIa outils, ClientClaude claude,
                            StudioService studio, StudioChampDepot champs, StudioFicheDepot fiches,
                            JournalService journal, ObjectMapper json) {
        this.conversations = conversations;
        this.outils = outils;
        this.claude = claude;
        this.studio = studio;
        this.champs = champs;
        this.fiches = fiches;
        this.journal = journal;
        this.json = json;
    }

    // ============================================================ lecture

    /**
     * Dit si l'IA est utilisable (la cle ANTHROPIC_API_KEY est configuree).
     *
     * @return true si on peut discuter avec Claude
     */
    public boolean estConfigure() {
        return claude.estConfigure();
    }

    /**
     * Les conversations d'une personne (les 30 plus recentes).
     *
     * @param admin le proprietaire ou administrateur connecte
     * @return ses conversations dans cette organisation, les plus recentes d'abord
     */
    @Transactional(readOnly = true)
    public List<ConversationIa> conversations(Membre admin) {
        return conversations.findTop30ByMembreOrderByModifieLeDesc(admin);
    }

    /**
     * Une conversation de la personne.
     *
     * @param admin le proprietaire ou administrateur connecte
     * @param id    le numero de la conversation
     * @return la conversation
     * @throws Introuvable si elle n'existe pas, ou appartient a quelqu'un d'autre
     */
    @Transactional(readOnly = true)
    public ConversationIa conversation(Membre admin, Long id) {
        return conversations.findByIdAndMembre(id, admin)
                .orElseThrow(() -> new Introuvable("Cette conversation n'existe pas, ou n'est pas la vôtre."));
    }

    /**
     * Ou en est une conversation : ses bulles et son app.
     *
     * @param conversation la conversation
     * @return son etat, pret a afficher
     */
    public Etat etat(ConversationIa conversation) {
        StudioApp app = conversation.getApp();
        return new Etat(bulles(lireMessages(conversation)), app == null ? null : app.getId(),
                conversation.isTerminee());
    }

    // ======================================================= conversation

    /**
     * Commence une conversation. Le premier message n'est pas encore envoye :
     * la page de la conversation l'envoie aussitot ouverte (on voit ainsi
     * Claude « reflechir », au lieu d'une page blanche qui charge).
     *
     * @param admin   le proprietaire ou administrateur connecte
     * @param demande ce que la personne veut (« une app pour les stages »)
     * @return la conversation creee
     * @throws ErreurMetier si l'IA n'est pas configuree, ou la demande vide ou trop longue
     */
    @Transactional
    public ConversationIa commencer(Membre admin, String demande) {
        verifierConfigure();
        String texte = verifierTexte(demande);
        // Le titre : la demande sur une ligne, coupee a 117 caracteres sans couper un emoji en deux.
        String uneLigne = texte.replaceAll("\\s+", " ");
        String titre = uneLigne;
        if (uneLigne.length() > 117) {
            // Un emoji occupe deux « char » Java : on ne s'arrete pas entre les deux.
            int coupe = Character.isHighSurrogate(uneLigne.charAt(115)) ? 115 : 116;
            titre = uneLigne.substring(0, coupe) + "…";
        }
        return conversations.save(new ConversationIa(admin, titre));
    }

    /**
     * Envoie un message a Claude et le laisse travailler : il peut utiliser
     * plusieurs outils de suite avant de repondre. Ce qui est deja fait reste
     * fait, meme si Claude tombe en panne en cours de route.
     *
     * @param admin le proprietaire ou administrateur connecte
     * @param id    le numero de la conversation
     * @param texte le message de la personne
     * @return l'etat de la conversation apres la reponse
     * @throws ErreurMetier si l'IA n'est pas configuree, le texte vide ou trop
     *                      long, la conversation terminee ou trop longue, ou
     *                      si Claude ne repond pas
     * @throws Introuvable  si la conversation n'est pas a cette personne
     */
    public Etat envoyer(Membre admin, Long id, String texte) {
        verifierConfigure();
        String propre = verifierTexte(texte);
        ConversationIa conversation = conversation(admin, id);
        if (conversation.isTerminee()) {
            throw new ErreurMetier("Cette app est publiée : la conversation est terminée. Commencez-en une nouvelle.");
        }
        if (conversation.getMessages().length() > MESSAGES_MAX) {
            throw new ErreurMetier("Cette conversation est trop longue. Publiez l'app, ou commencez une nouvelle conversation.");
        }
        // Une seule reponse a la fois par conversation (double clic, deux onglets ouverts).
        if (!enCours.add(id)) {
            throw new ErreurMetier("Claude travaille déjà sur cette conversation : attendez sa réponse.");
        }
        try {
            return echanger(admin, id, propre);
        } finally {
            enCours.remove(id);
        }
    }

    /**
     * Le travail de {@link #envoyer} : les allers-retours avec Claude, jusqu'a
     * sa reponse finale ou un garde-fou (nombre de tours, duree, taille).
     *
     * @param admin la personne qui discute
     * @param id    le numero de la conversation
     * @param texte le message de la personne (deja verifie)
     * @return l'etat de la conversation apres la reponse
     * @throws ErreurMetier si Claude ne repond pas (ce qui est deja fait est garde)
     */
    private Etat echanger(Membre admin, Long id, String texte) {
        ArrayNode messages = lireMessages(conversation(admin, id));
        ajouterTexteDeLaPersonne(messages, texte);
        long limite = System.currentTimeMillis() + DUREE_MAX_MS;
        try {
            for (int tour = 0; tour < TOURS_MAX; tour++) {
                long restant = limite - System.currentTimeMillis();
                if (restant < ATTENTE_MIN_MS || taille(messages) > MESSAGES_PENDANT) {
                    break; // garde-fou : on s'arrete proprement (voir la bulle de pause plus bas)
                }
                // L'etat du brouillon est relu a chaque tour : les outils viennent peut-etre de le changer.
                JsonNode reponse = claude.envoyer(demande(admin, conversation(admin, id), messages),
                        Duration.ofMillis(restant)); // jamais plus que le temps qui reste
                JsonNode contenu = reponse.path("content");
                if (!contenu.isArray() || contenu.isEmpty()) {
                    throw new ErreurMetier("Claude a renvoyé une réponse vide. Réessayez.");
                }
                messages.addObject().put("role", "assistant").set("content", contenu);
                ArrayNode resultats = repondreAuxOutils(admin, id, contenu,
                        "tool_use".equals(reponse.path("stop_reason").asText()));
                if (resultats.isEmpty()) {
                    return etat(enregistrer(admin, id, messages)); // Claude a fini : il a ecrit sa reponse
                }
                messages.addObject().put("role", "user").set("content", resultats);
            }
            // Garde-fou atteint : on s'arrete la, la personne peut dire « continue ».
            ObjectNode pause = messages.addObject().put("role", "assistant");
            pause.putArray("content").addObject().put("type", "text")
                    .put("text", "J'ai fait beaucoup d'étapes d'un coup : regardez l'aperçu, puis dites-moi si je continue.");
            return etat(enregistrer(admin, id, messages));
        } catch (ErreurMetier panne) {
            // Ce qui est deja fait (outils executes) est garde, avec les messages qui l'expliquent.
            enregistrer(admin, id, messages);
            throw panne;
        }
    }

    /**
     * Repond a chaque demande d'outil d'une reponse de Claude. L'API exige un
     * resultat pour CHAQUE demande, sinon la conversation est refusee ensuite :
     * meme quand l'outil echoue, ou quand la reponse a ete coupee (trop longue),
     * on renvoie un resultat « erreur » qui l'explique.
     *
     * @param admin   la personne qui discute
     * @param id      le numero de la conversation
     * @param contenu les blocs de la reponse de Claude
     * @param complete true si la reponse finit normalement par des demandes
     *                 d'outils (stop_reason « tool_use ») ; false si elle a ete
     *                 coupee : ses demandes peuvent etre incompletes, on ne les execute pas
     * @return les resultats (vide si Claude n'a demande aucun outil)
     */
    private ArrayNode repondreAuxOutils(Membre admin, Long id, JsonNode contenu, boolean complete) {
        ArrayNode resultats = json.createArrayNode();
        for (JsonNode bloc : contenu) {
            if (!"tool_use".equals(bloc.path("type").asText())) {
                continue;
            }
            OutilsStudioIa.Resultat resultat;
            if (!complete) {
                resultat = new OutilsStudioIa.Resultat("Réponse coupée car trop longue : rien n'a été fait. "
                        + "Recommencez en plusieurs petites étapes (moins de fiches à la fois).", true);
            } else {
                try {
                    resultat = outils.executer(admin, id, bloc.path("name").asText(), bloc.path("input"));
                } catch (RuntimeException panne) {
                    // Une panne imprevue (base de donnees...) : rien n'est modifie (transaction annulee).
                    JOURNAL.warn("Outil {} de l'Atelier IA en panne", bloc.path("name").asText(), panne);
                    resultat = new OutilsStudioIa.Resultat("Erreur technique : cette étape n'a pas pu être faite.", true);
                }
            }
            resultats.addObject().put("type", "tool_result")
                    .put("tool_use_id", bloc.path("id").asText())
                    .put("content", resultat.texte())
                    .put("is_error", resultat.erreur());
        }
        return resultats;
    }

    /**
     * La taille d'une conversation une fois ecrite en JSON.
     *
     * @param messages les messages
     * @return le nombre de caracteres
     */
    private int taille(ArrayNode messages) {
        return messages.toString().length();
    }

    /**
     * Publie l'app construite : elle devient une app normale du Studio (visible
     * selon ses droits), et la conversation se termine. Les fiches d'exemple,
     * inventees par Claude, sont effacees, sauf si la personne veut les garder.
     *
     * @param admin           le proprietaire ou administrateur connecte
     * @param id              le numero de la conversation
     * @param garderExemples  true pour garder les fiches d'exemple
     * @return l'app publiee
     * @throws ErreurMetier si l'app n'existe pas encore, n'a aucun champ, ou est deja publiee
     */
    @Transactional
    public StudioApp publier(Membre admin, Long id, boolean garderExemples) {
        ConversationIa conversation = conversation(admin, id);
        StudioApp app = conversation.getApp();
        if (app == null || !app.isBrouillon()) {
            throw new ErreurMetier(app == null ? "Il n'y a pas encore d'app à publier : décrivez-la d'abord à Claude."
                    : "Cette app est déjà publiée.");
        }
        if (champs.findByAppOrderByOrdreAscIdAsc(app).isEmpty()) {
            throw new ErreurMetier("L'app n'a encore aucun champ : demandez à Claude de les définir.");
        }
        if (!garderExemples) {
            fiches.deleteByApp(app);
        }
        app.setBrouillon(false);
        conversation.terminer();
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "App Studio créée (Atelier IA)",
                app.getNom());
        return app;
    }

    /**
     * Abandonne une conversation : elle est effacee, et son app aussi si elle
     * etait encore un brouillon (une app publiee reste, bien sur).
     *
     * @param admin le proprietaire ou administrateur connecte
     * @param id    le numero de la conversation
     */
    @Transactional
    public void abandonner(Membre admin, Long id) {
        ConversationIa conversation = conversation(admin, id);
        StudioApp app = conversation.getApp();
        conversations.delete(conversation);
        conversations.flush(); // la conversation d'abord : elle pointe vers l'app
        if (app != null && app.isBrouillon()) {
            studio.supprimerApp(admin, app.getId());
        }
    }

    // ============================================================ interne

    /**
     * Refuse d'aller plus loin si aucune cle d'API n'est configuree.
     *
     * @throws ErreurMetier si l'IA n'est pas configuree
     */
    private void verifierConfigure() {
        if (!claude.estConfigure()) {
            throw new ErreurMetier("L'IA n'est pas configurée : un administrateur du serveur doit ajouter la "
                    + "variable ANTHROPIC_API_KEY dans Render.");
        }
    }

    /**
     * Verifie le message de la personne.
     *
     * @param texte le message
     * @return le message sans espaces autour
     * @throws ErreurMetier s'il est vide ou trop long
     */
    private static String verifierTexte(String texte) {
        String propre = texte == null ? "" : texte.trim();
        if (propre.isEmpty()) {
            throw new ErreurMetier("Écrivez d'abord votre message.");
        }
        if (propre.length() > TEXTE_MAX) {
            throw new ErreurMetier("Message trop long (" + TEXTE_MAX + " caractères au plus).");
        }
        return propre;
    }

    /**
     * Ajoute le message de la personne a la fin de la conversation. Si le
     * dernier message est deja « de la personne » (des resultats d'outils
     * apres une panne de Claude), on y ajoute le texte : l'API veut que la
     * personne et Claude parlent chacun a leur tour.
     *
     * @param messages les messages de la conversation (modifies)
     * @param texte    le message de la personne
     */
    private void ajouterTexteDeLaPersonne(ArrayNode messages, String texte) {
        JsonNode dernier = messages.isEmpty() ? null : messages.get(messages.size() - 1);
        if (dernier != null && "user".equals(dernier.path("role").asText()) && dernier.path("content").isArray()) {
            ((ArrayNode) dernier.path("content")).addObject().put("type", "text").put("text", texte);
            return;
        }
        if (dernier != null && "user".equals(dernier.path("role").asText())) {
            // Un texte seul (Claude n'a jamais repondu, panne au premier message) : on le remplace.
            ((ObjectNode) dernier).put("content", dernier.path("content").asText() + "\n\n" + texte);
            return;
        }
        messages.addObject().put("role", "user").put("content", texte);
    }

    /**
     * Fabrique la demande pour Claude : consignes, outils et messages.
     *
     * @param admin        la personne qui discute
     * @param conversation la conversation
     * @param messages     les messages a envoyer
     * @return la demande, en JSON
     */
    private ObjectNode demande(Membre admin, ConversationIa conversation, ArrayNode messages) {
        ObjectNode demande = json.createObjectNode();
        demande.putArray("system").addObject().put("type", "text").put("text", consignes(admin, conversation));
        ArrayNode definitions = outils.definitions();
        // « cache_control » sur le dernier outil : Anthropic garde les outils en memoire
        // quelques minutes, ce qui rend les echanges suivants moins chers et plus rapides.
        ((ObjectNode) definitions.get(definitions.size() - 1)).putObject("cache_control").put("type", "ephemeral");
        demande.set("tools", definitions);
        demande.set("messages", messages);
        return demande;
    }

    /**
     * Les consignes donnees a Claude (son « role ») et l'etat actuel du brouillon.
     *
     * @param admin        la personne qui discute
     * @param conversation la conversation
     * @return les consignes, en texte
     */
    String consignes(Membre admin, ConversationIa conversation) {
        StringBuilder texte = new StringBuilder();
        texte.append("Tu es l'assistant de création d'apps de l'ERP du club « ")
                .append(admin.getOrganisation().getNom()).append(" ». Nous sommes le ")
                .append(LocalDate.now(ZoneId.of("Europe/Brussels"))).append(".\n\n")
                .append("""
                        Tu construis UNE app du Studio avec tes outils, pour une personne qui ne sait pas coder.
                        Une app = un nom, des champs (les colonnes), une vue principale et des fiches (les lignes).

                        Comment travailler :
                        - Dès la première demande, construis une première version complète sans poser de question :
                          nommer_app, definir_champs (des champs utiles, pas trop : 4 à 8), choisir_vue (la plus
                          adaptée : CALENDRIER s'il y a des dates à suivre, CARTES pour des personnes à contacter,
                          GRILLE pour un inventaire ou des montants), puis ajouter_fiches (3 à 6 exemples réalistes
                          et fictifs, pour que l'aperçu montre l'app en situation).
                        - Ensuite, réponds en 2 à 4 phrases courtes : ce que tu as fait, et 2 ou 3 idées
                          d'amélioration. La personne voit l'app dans l'aperçu à côté de la conversation : ne la
                          redécris pas en entier.
                        - Aux messages suivants, modifie l'app comme demandé. definir_champs efface les fiches
                          d'exemple : remets-en après.
                        - Écris toujours en français simple, sans jargon technique (ne parle ni d'outil, ni de JSON),
                          et en texte brut : pas de Markdown (ni astérisques, ni titres, ni tableaux).
                        - Tu ne peux rien faire d'autre que construire cette app. Pour une autre demande, explique
                          gentiment que l'Atelier sert à créer des apps du Studio.
                        - Quand l'app convient, rappelle que le bouton « Publier » la met à disposition du club.
                        """);
        StudioApp app = conversation.getApp();
        if (app == null) {
            texte.append("\nÉtat actuel : l'app n'existe pas encore.");
        } else {
            texte.append("\nÉtat actuel de l'app : « ").append(app.getNom()).append(" », vue ")
                    .append(app.getVue().getLibelle()).append(", ").append(fiches.countByApp(app))
                    .append(" fiche(s). Champs : ");
            List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(app);
            texte.append(sesChamps.isEmpty() ? "aucun." : String.join(", ", sesChamps.stream()
                    .map(c -> c.getNom() + " (" + c.getType().name() + ")").toList()) + ".");
            if (!app.isBrouillon()) {
                texte.append(" L'app est publiée : tu ne peux plus la modifier.");
            }
        }
        return texte.toString();
    }

    /**
     * Lit les messages enregistres d'une conversation.
     *
     * @param conversation la conversation
     * @return les messages (un tableau JSON, vide au debut)
     */
    private ArrayNode lireMessages(ConversationIa conversation) {
        try {
            JsonNode lu = json.readTree(conversation.getMessages());
            return lu instanceof ArrayNode tableau ? tableau : json.createArrayNode();
        } catch (JsonProcessingException abime) {
            return json.createArrayNode(); // ne devrait jamais arriver : c'est nous qui l'ecrivons
        }
    }

    /**
     * Enregistre les messages de la conversation.
     *
     * @param admin    la personne qui discute
     * @param id       le numero de la conversation
     * @param messages ses messages
     * @return la conversation enregistree
     */
    private ConversationIa enregistrer(Membre admin, Long id, ArrayNode messages) {
        // Relue juste avant : un outil a peut-etre change son app pendant l'echange.
        ConversationIa conversation = conversation(admin, id);
        try {
            conversation.setMessages(json.writeValueAsString(messages));
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException("Messages impossibles à écrire en JSON", impossible);
        }
        return conversations.save(conversation);
    }

    /**
     * Transforme les messages (format de l'API) en bulles a afficher. Les
     * resultats d'outils ne s'affichent pas ; les outils utilises deviennent de
     * petites bulles « action » (« Champs définis : 5 »).
     *
     * @param messages les messages de la conversation
     * @return les bulles, dans l'ordre
     */
    List<Bulle> bulles(ArrayNode messages) {
        List<Bulle> bulles = new ArrayList<>();
        for (JsonNode message : messages) {
            boolean personne = "user".equals(message.path("role").asText());
            JsonNode contenu = message.path("content");
            if (contenu.isTextual()) {
                bulles.add(new Bulle(personne ? "moi" : "claude", contenu.asText()));
                continue;
            }
            for (JsonNode bloc : contenu) {
                String type = bloc.path("type").asText();
                if ("text".equals(type) && !bloc.path("text").asText().isBlank()) {
                    bulles.add(new Bulle(personne ? "moi" : "claude", bloc.path("text").asText()));
                } else if ("tool_use".equals(type)) {
                    bulles.add(new Bulle("action", action(bloc.path("name").asText(), bloc.path("input"))));
                }
            }
        }
        return bulles;
    }

    /**
     * Le libelle d'un outil utilise, pour la petite bulle « action ».
     *
     * @param nom    le nom de l'outil
     * @param entree ses parametres
     * @return le libelle (« Vue principale : CALENDRIER »)
     */
    private static String action(String nom, JsonNode entree) {
        return switch (nom) {
            case "nommer_app" -> "App nommée « " + entree.path("nom").asText() + " »";
            case "definir_champs" -> "Champs définis : " + entree.path("champs").size();
            case "choisir_vue" -> "Vue principale : " + entree.path("vue").asText().toLowerCase(java.util.Locale.ROOT);
            case "ajouter_fiches" -> "Fiches d'exemple ajoutées : " + entree.path("fiches").size();
            case "vider_fiches" -> "Fiches d'exemple effacées";
            case "lister_apps" -> "Coup d'œil aux autres apps du club";
            default -> nom;
        };
    }
}
