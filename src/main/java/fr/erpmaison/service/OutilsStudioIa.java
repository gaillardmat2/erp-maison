package fr.erpmaison.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.erpmaison.depot.ConversationIaDepot;
import fr.erpmaison.depot.StudioAppDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.domaine.ConversationIa;
import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.StudioFiche;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.domaine.VueApp;
import fr.erpmaison.erreur.ErreurMetier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Les « outils » que Claude peut utiliser dans l'Atelier IA pour construire une
 * app du Studio : la nommer, definir ses champs, choisir sa vue, y mettre des
 * fiches d'exemple. Claude ne touche jamais la base lui-meme : il DEMANDE un
 * outil (avec ses parametres en JSON), et c'est ce code qui verifie la demande
 * puis l'execute, avec les memes regles que l'ecran du Studio.
 *
 * <p>Garde-fous :</p>
 * <ul>
 *   <li>Claude ne travaille que sur l'app de SA conversation, toujours un
 *       brouillon : il ne peut ni lire ni modifier les autres apps du club
 *       (il voit seulement leurs noms et leurs champs, pour s'en inspirer ou
 *       faire un champ « lien ») ;</li>
 *   <li>chaque demande est verifiee AVANT d'agir : une demande fautive renvoie
 *       un message a Claude (qui corrige), sans rien modifier ;</li>
 *   <li>des limites (20 champs, 50 fiches d'exemple) evitent qu'une reponse
 *       emballee remplisse la base.</li>
 * </ul>
 */
@Service
public class OutilsStudioIa {

    /** Le nombre maximal de champs d'une app construite par l'IA. */
    static final int CHAMPS_MAX = 20;

    /** Le nombre maximal de fiches d'exemple dans un brouillon. */
    static final int FICHES_MAX = 50;

    /** Le nombre maximal de fiches ajoutees en un seul appel d'outil. */
    static final int FICHES_PAR_APPEL = 15;

    /** La longueur maximale du texte renvoye par lister_apps (un club avec beaucoup d'apps). */
    private static final int LISTE_MAX = 6000;

    /** Les couleurs de tuile, par nom (ce que Claude ecrit) → code (ce que la base garde). */
    private static final Map<String, String> COULEURS = Map.of(
            "bleu", Couleurs.BLEU, "violet", Couleurs.VIOLET, "orange", Couleurs.ORANGE,
            "vert", Couleurs.VERT, "sarcelle", Couleurs.SARCELLE, "cyan", Couleurs.CYAN,
            "rose", Couleurs.ROSE, "ambre", Couleurs.AMBRE, "indigo", Couleurs.INDIGO,
            "brique", Couleurs.BRIQUE);

    /**
     * Le resultat d'un outil, renvoye a Claude.
     *
     * @param texte  ce qui s'est passe (ou pourquoi c'est refuse), en francais
     * @param erreur true si la demande a ete refusee (Claude doit corriger)
     */
    public record Resultat(String texte, boolean erreur) {

        /**
         * Un resultat reussi.
         *
         * @param texte ce qui a ete fait
         * @return le resultat
         */
        static Resultat ok(String texte) {
            return new Resultat(texte, false);
        }

        /**
         * Un refus.
         *
         * @param texte pourquoi la demande est refusee
         * @return le resultat
         */
        static Resultat refus(String texte) {
            return new Resultat(texte, true);
        }
    }

    private final ObjectMapper json;
    private final StudioService studio;
    private final StudioAppDepot apps;
    private final StudioChampDepot champs;
    private final StudioFicheDepot fiches;
    private final JournalService journal;
    private final ConversationIaDepot conversations;

    /**
     * Prepare les outils.
     *
     * @param json    pour fabriquer le JSON des definitions
     * @param studio  les regles du Studio (verification des valeurs des fiches)
     * @param apps    les apps du Studio
     * @param champs  leurs champs
     * @param fiches  leurs fiches
     * @param journal le journal de l'organisation
     * @param conversations les conversations de l'Atelier IA
     */
    public OutilsStudioIa(ObjectMapper json, StudioService studio, StudioAppDepot apps, StudioChampDepot champs,
                          StudioFicheDepot fiches, JournalService journal, ConversationIaDepot conversations) {
        this.json = json;
        this.studio = studio;
        this.apps = apps;
        this.champs = champs;
        this.fiches = fiches;
        this.journal = journal;
        this.conversations = conversations;
    }

    // ======================================================== definitions

    /**
     * La liste des outils, au format attendu par l'API d'Anthropic : pour
     * chacun, un nom, une description (c'est elle qui explique a Claude quand
     * et comment s'en servir) et le schema JSON de ses parametres.
     *
     * @return le tableau JSON des outils
     */
    public ArrayNode definitions() {
        ArrayNode outils = json.createArrayNode();

        ObjectNode nommer = outil(outils, "nommer_app",
                "Crée l'app (en brouillon) si elle n'existe pas encore, ou change son nom, sa description et sa "
                        + "couleur. À appeler en premier.");
        ObjectNode p = proprietes(nommer, "nom");
        texte(p, "nom", "Nom court de l'app, 80 caractères au plus (ex. « Matériel », « Stages d'été »).");
        texte(p, "description", "Une phrase qui dit à quoi sert l'app, 200 caractères au plus.");
        enumeration(p, "couleur", "Couleur de la tuile.", COULEURS.keySet().stream().sorted().toList());

        ObjectNode definir = outil(outils, "definir_champs",
                "Remplace TOUS les champs de l'app par cette liste, dans l'ordre (le premier sert de titre aux "
                        + "fiches). Attention : les fiches d'exemple existantes sont effacées, remettez-en ensuite "
                        + "avec ajouter_fiches. 20 champs au plus.");
        ObjectNode champ = json.createObjectNode().put("type", "object");
        ObjectNode pc = champ.putObject("properties");
        texte(pc, "nom", "Nom du champ, 60 caractères au plus (ex. « Date », « Téléphone du parent »).");
        enumeration(pc, "type", "Sorte de champ : TEXTE (court), NOTES (long), NOMBRE, DATE, OUI_NON (case à "
                        + "cocher), CHOIX (liste de valeurs), EMAIL, TELEPHONE, LIEN (une fiche d'une autre app).",
                List.of("TEXTE", "NOTES", "NOMBRE", "DATE", "OUI_NON", "CHOIX", "EMAIL", "TELEPHONE", "LIEN"));
        pc.putObject("obligatoire").put("type", "boolean").put("description", "true s'il doit être rempli.");
        ObjectNode choix = pc.putObject("choix");
        choix.put("type", "array").put("description", "Pour CHOIX seulement : les valeurs possibles.");
        choix.putObject("items").put("type", "string");
        texte(pc, "app_liee", "Pour LIEN seulement : le nom exact d'une app existante du club (voir lister_apps).");
        champ.putArray("required").add("nom").add("type");
        ObjectNode liste = proprietes(definir, "champs").putObject("champs");
        liste.put("type", "array").put("description", "Les champs, dans l'ordre d'affichage.");
        liste.set("items", champ);

        ObjectNode vue = outil(outils, "choisir_vue",
                "Choisit comment l'app s'ouvre : GRILLE (tableur, comme Excel : inventaires, cotisations, "
                        + "scores), CALENDRIER (demande un champ DATE : agenda, stages, compétitions), CARTES "
                        + "(une carte par fiche avec boutons e-mail / appel / WhatsApp : contacts, moniteurs, "
                        + "parents) ou LISTE (liste simple avec recherche).");
        enumeration(proprietes(vue, "vue"), "vue", "La vue principale.",
                List.of("GRILLE", "CALENDRIER", "CARTES", "LISTE"));

        ObjectNode ajouter = outil(outils, "ajouter_fiches",
                "Ajoute des fiches d'exemple réalistes pour que l'aperçu montre l'app en situation (3 à 6 "
                        + "suffisent). Chaque fiche associe le NOM d'un champ à sa valeur, en texte : dates au "
                        + "format AAAA-MM-JJ, nombres avec un point (12.5), OUI_NON en « true » ou « false », "
                        + "CHOIX avec une valeur exacte de la liste. Laissez les champs LIEN vides. N'utilisez "
                        + "jamais de vraies personnes : des prénoms et des numéros fictifs.");
        ObjectNode lesFiches = proprietes(ajouter, "fiches").putObject("fiches");
        lesFiches.put("type", "array").put("description",
                "Les fiches à ajouter (" + FICHES_PAR_APPEL + " au plus par appel).");
        lesFiches.putObject("items").put("type", "object")
                .put("description", "Nom du champ → valeur.")
                .putObject("additionalProperties").put("type", "string");

        outil(outils, "vider_fiches", "Efface toutes les fiches d'exemple de l'app.");
        outil(outils, "lister_apps",
                "Liste les autres apps (publiées) du club avec leurs champs : pour s'en inspirer ou créer un "
                        + "champ LIEN vers l'une d'elles.");
        return outils;
    }

    /**
     * Ajoute un outil sans parametre a la liste.
     *
     * @param outils      la liste des outils
     * @param nom         son nom (« choisir_vue »)
     * @param description ce qu'il fait, pour Claude
     * @return la definition ajoutee (pour y mettre des parametres)
     */
    private ObjectNode outil(ArrayNode outils, String nom, String description) {
        ObjectNode outil = outils.addObject().put("name", nom).put("description", description);
        outil.putObject("input_schema").put("type", "object").putObject("properties");
        return outil;
    }

    /**
     * Les proprietes (parametres) d'un outil, en marquant lesquels sont obligatoires.
     *
     * @param outil        la definition de l'outil
     * @param obligatoires les noms des parametres obligatoires
     * @return l'objet ou ajouter les parametres
     */
    private static ObjectNode proprietes(ObjectNode outil, String... obligatoires) {
        ObjectNode schema = (ObjectNode) outil.get("input_schema");
        ArrayNode requis = schema.putArray("required");
        for (String nom : obligatoires) {
            requis.add(nom);
        }
        return (ObjectNode) schema.get("properties");
    }

    /**
     * Declare un parametre texte.
     *
     * @param proprietes  les parametres de l'outil
     * @param nom         le nom du parametre
     * @param description ce qu'il faut y mettre
     */
    private static void texte(ObjectNode proprietes, String nom, String description) {
        proprietes.putObject(nom).put("type", "string").put("description", description);
    }

    /**
     * Declare un parametre texte limite a quelques valeurs.
     *
     * @param proprietes  les parametres de l'outil
     * @param nom         le nom du parametre
     * @param description ce qu'il faut y mettre
     * @param valeurs     les valeurs permises
     */
    private static void enumeration(ObjectNode proprietes, String nom, String description, List<String> valeurs) {
        ArrayNode permises = proprietes.putObject(nom).put("type", "string").put("description", description)
                .putArray("enum");
        valeurs.forEach(permises::add);
    }

    // ========================================================== execution

    /**
     * Execute un outil demande par Claude. Toute la demande est verifiee avant
     * d'agir : en cas de refus, rien n'est modifie et le message explique a
     * Claude quoi corriger. Une seule transaction par outil.
     *
     * @param admin          la personne qui discute (proprietaire ou administrateur)
     * @param conversationId le numero de la conversation (son app, si elle existe deja, est celle a construire)
     * @param nom            le nom de l'outil (« definir_champs »)
     * @param entree       ses parametres, tels que Claude les a ecrits
     * @return ce qui s'est passe, a renvoyer a Claude
     */
    @Transactional
    public Resultat executer(Membre admin, Long conversationId, String nom, JsonNode entree) {
        JsonNode parametres = entree == null ? json.createObjectNode() : entree;
        // La conversation est relue ICI, dans la transaction de l'outil : ses changements
        // (l'app creee...) sont ainsi bien enregistres. On reverifie aussi les droits.
        ConversationIa conversation = conversations.findByIdAndMembre(conversationId, admin).orElse(null);
        if (conversation == null || !admin.peutAdministrer()) {
            return Resultat.refus("Cette conversation n'est plus accessible.");
        }
        if (conversation.isTerminee()) {
            return Resultat.refus("L'app est publiée : la conversation est terminée.");
        }
        try {
            return switch (nom) {
                case "nommer_app" -> nommer(admin, conversation, parametres);
                case "lister_apps" -> listerApps(admin);
                case "definir_champs" -> definirChamps(admin, brouillon(conversation), parametres.path("champs"));
                case "choisir_vue" -> choisirVue(brouillon(conversation), parametres.path("vue").asText(""));
                case "ajouter_fiches" -> ajouterFiches(admin, brouillon(conversation), parametres.path("fiches"));
                case "vider_fiches" -> viderFiches(brouillon(conversation));
                default -> Resultat.refus("Outil inconnu : " + nom + ".");
            };
        } catch (ErreurMetier refus) {
            // Lancee seulement AVANT toute modification (verifications) : rien a defaire.
            return Resultat.refus(refus.getMessage());
        }
    }

    /**
     * L'app de la conversation, qui doit exister et etre encore un brouillon.
     *
     * @param conversation la conversation
     * @return son app
     * @throws ErreurMetier si l'app n'existe pas encore, ou est deja publiee
     */
    private static StudioApp brouillon(ConversationIa conversation) {
        StudioApp app = conversation.getApp();
        if (app == null) {
            throw new ErreurMetier("L'app n'existe pas encore : appelez d'abord nommer_app.");
        }
        if (!app.isBrouillon()) {
            throw new ErreurMetier("L'app est déjà publiée : elle ne peut plus être modifiée ici.");
        }
        return app;
    }

    /**
     * Outil « nommer_app » : cree le brouillon, ou change son nom, sa description et sa couleur.
     *
     * @param admin        la personne qui discute
     * @param conversation la conversation
     * @param parametres   nom, description (facultative), couleur (facultative)
     * @return ce qui a ete fait
     */
    private Resultat nommer(Membre admin, ConversationIa conversation, JsonNode parametres) {
        // Retours a la ligne et tabulations remplaces par des espaces : un nom tient sur une ligne.
        String nom = uneLigne(parametres.path("nom").asText(""));
        String description = uneLigne(parametres.path("description").asText(""));
        if (nom.isEmpty() || nom.length() > 80) {
            return Resultat.refus("Le nom doit faire de 1 à 80 caractères.");
        }
        if (description.length() > 200) {
            return Resultat.refus("La description fait 200 caractères au plus.");
        }
        String couleur = COULEURS.get(parametres.path("couleur").asText("").toLowerCase(Locale.ROOT));
        StudioApp app = conversation.getApp();
        if (app == null) {
            app = new StudioApp(admin.getOrganisation(), nom, description.isEmpty() ? null : description,
                    couleur == null ? Couleurs.BLEU : couleur);
            app.setBrouillon(true);
            conversation.setApp(apps.save(app));
            journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(),
                    "Brouillon d'app créé (Atelier IA)", nom);
            return Resultat.ok("Brouillon « " + nom + " » créé. Définissez maintenant ses champs.");
        }
        brouillon(conversation);
        app.renommer(nom, description.isEmpty() ? null : description);
        if (couleur != null) {
            app.setCouleur(couleur);
        }
        return Resultat.ok("App renommée « " + nom + " ».");
    }

    /**
     * Outil « lister_apps » : les apps publiees du club et leurs champs.
     *
     * @param admin la personne qui discute
     * @return la liste, en texte
     */
    private Resultat listerApps(Membre admin) {
        List<StudioApp> publiees = studio.appsDe(admin.getOrganisation());
        if (publiees.isEmpty()) {
            return Resultat.ok("Le club n'a encore aucune autre app.");
        }
        StringBuilder texte = new StringBuilder("Apps du club :\n");
        for (StudioApp app : publiees) {
            texte.append("- ").append(app.getNom()).append(" : ");
            List<String> noms = champs.findByAppOrderByOrdreAscIdAsc(app).stream()
                    .map(c -> c.getNom() + " (" + c.getType().name() + ")").toList();
            texte.append(noms.isEmpty() ? "aucun champ" : String.join(", ", noms)).append('\n');
        }
        String resultat = texte.toString();
        return Resultat.ok(resultat.length() > LISTE_MAX ? resultat.substring(0, LISTE_MAX) + "\n(liste coupée)" : resultat);
    }

    /**
     * Met un texte sur une seule ligne : retours a la ligne, tabulations et
     * espaces en trop deviennent un seul espace.
     *
     * @param texte le texte (peut etre vide)
     * @return le texte sur une ligne, sans espaces autour
     */
    private static String uneLigne(String texte) {
        return texte.replaceAll("\\s+", " ").trim();
    }

    /**
     * Outil « definir_champs » : remplace tous les champs (et efface les fiches d'exemple).
     *
     * @param admin la personne qui discute
     * @param app   le brouillon
     * @param liste les champs demandes (tableau JSON)
     * @return ce qui a ete fait, ou le premier probleme trouve
     */
    private Resultat definirChamps(Membre admin, StudioApp app, JsonNode liste) {
        if (!liste.isArray() || liste.isEmpty()) {
            return Resultat.refus("Donnez au moins un champ.");
        }
        if (liste.size() > CHAMPS_MAX) {
            return Resultat.refus(CHAMPS_MAX + " champs au plus.");
        }
        // 1. Tout verifier d'abord, sans rien toucher.
        List<StudioChamp> nouveaux = new ArrayList<>();
        Set<String> nomsVus = new HashSet<>();
        int ordre = 1;
        for (JsonNode demande : liste) {
            String nom = uneLigne(demande.path("nom").asText(""));
            if (nom.isEmpty() || nom.length() > 60) {
                return Resultat.refus("Champ n°" + ordre + " : le nom doit faire de 1 à 60 caractères.");
            }
            if (!nomsVus.add(nom.toLowerCase(Locale.ROOT))) {
                return Resultat.refus("Deux champs s'appellent « " + nom + " » : donnez des noms différents.");
            }
            TypeChamp type;
            try {
                type = TypeChamp.valueOf(demande.path("type").asText("").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException inconnu) {
                return Resultat.refus("Champ « " + nom + " » : sorte inconnue « " + demande.path("type").asText() + " ».");
            }
            String choix = null;
            if (type == TypeChamp.CHOIX) {
                // Chaque choix sur une ligne (ils sont ranges un par ligne), sans doublon.
                List<String> valeurs = new ArrayList<>();
                demande.path("choix").forEach(v -> {
                    String valeur = uneLigne(v.asText(""));
                    if (!valeur.isEmpty() && !valeurs.contains(valeur)) {
                        valeurs.add(valeur);
                    }
                });
                choix = String.join("\n", valeurs);
                if (valeurs.isEmpty() || choix.length() > 2000) {
                    return Resultat.refus("Champ « " + nom + " » : donnez la liste des choix (2000 caractères au plus).");
                }
            }
            Long lien = null;
            if (type == TypeChamp.LIEN) {
                String cible = demande.path("app_liee").asText("").trim();
                lien = studio.appsDe(admin.getOrganisation()).stream()
                        .filter(a -> a.getNom().equalsIgnoreCase(cible)).map(StudioApp::getId).findFirst()
                        .orElse(null);
                if (lien == null) {
                    return Resultat.refus("Champ « " + nom + " » : aucune app du club ne s'appelle « " + cible
                            + " » (voir lister_apps).");
                }
            }
            // Un LIEN n'est jamais obligatoire ici : les fiches d'exemple le laissent vide.
            boolean obligatoire = type != TypeChamp.LIEN && demande.path("obligatoire").asBoolean(false);
            nouveaux.add(new StudioChamp(app, nom, type, obligatoire, ordre, choix, lien));
            ordre++;
        }
        // 2. Puis remplacer : anciennes fiches et anciens champs effaces, nouveaux champs enregistres.
        fiches.deleteByApp(app);
        champs.deleteAll(champs.findByAppOrderByOrdreAscIdAsc(app));
        champs.flush(); // les anciens d'abord, avant d'inserer les nouveaux
        champs.saveAll(nouveaux);
        if (!studio.vuesPossibles(app).contains(app.getVue())) {
            app.setVue(VueApp.GRILLE); // plus de champ date : le calendrier n'a plus de sens
        }
        List<String> resume = nouveaux.stream()
                .map(c -> c.getNom() + " (" + c.getType().name() + (c.isObligatoire() ? ", obligatoire" : "") + ")")
                .toList();
        return Resultat.ok(nouveaux.size() + " champ(s) : " + String.join(", ", resume)
                + ". Les fiches d'exemple ont été effacées.");
    }

    /**
     * Outil « choisir_vue » : la vue principale du brouillon.
     *
     * @param app le brouillon
     * @param vue la vue demandee (« GRILLE »...)
     * @return ce qui a ete fait, ou pourquoi c'est impossible
     */
    private Resultat choisirVue(StudioApp app, String vue) {
        VueApp choisie;
        try {
            choisie = VueApp.valueOf(vue.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException inconnue) {
            return Resultat.refus("Vue inconnue : « " + vue + " ».");
        }
        if (!studio.vuesPossibles(app).contains(choisie)) {
            return Resultat.refus("Le calendrier demande un champ DATE : ajoutez-en un avec definir_champs.");
        }
        app.setVue(choisie);
        return Resultat.ok("Vue principale : " + choisie.getLibelle() + ".");
    }

    /**
     * Outil « ajouter_fiches » : des fiches d'exemple. Toutes sont verifiees
     * d'abord ; a la premiere valeur fautive, rien n'est ajoute.
     *
     * @param admin  la personne qui discute (notee comme auteur)
     * @param app    le brouillon
     * @param liste  les fiches demandees (tableau JSON d'objets « nom du champ → valeur »)
     * @return ce qui a ete fait, ou la premiere erreur
     */
    private Resultat ajouterFiches(Membre admin, StudioApp app, JsonNode liste) {
        if (!liste.isArray() || liste.isEmpty()) {
            return Resultat.refus("Donnez au moins une fiche.");
        }
        if (liste.size() > FICHES_PAR_APPEL) {
            return Resultat.refus(FICHES_PAR_APPEL + " fiches au plus par appel.");
        }
        if (fiches.countByApp(app) + liste.size() > FICHES_MAX) {
            return Resultat.refus(FICHES_MAX + " fiches d'exemple au plus dans un brouillon.");
        }
        List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(app);
        if (sesChamps.isEmpty()) {
            return Resultat.refus("L'app n'a pas encore de champ : appelez d'abord definir_champs.");
        }
        // Nom du champ (en minuscules) → champ, pour retrouver ceux que Claude nomme.
        Map<String, StudioChamp> parNom = new LinkedHashMap<>();
        sesChamps.forEach(c -> parNom.put(c.getNom().toLowerCase(Locale.ROOT), c));

        List<String> enJson = new ArrayList<>();
        int numero = 1;
        for (JsonNode demande : liste) {
            if (!demande.isObject()) {
                return Resultat.refus("Fiche n°" + numero + " : chaque fiche est un objet « nom du champ → valeur ».");
            }
            Map<String, String> valeurs = new LinkedHashMap<>();
            for (Iterator<Map.Entry<String, JsonNode>> it = demande.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> paire = it.next();
                if (!parNom.containsKey(paire.getKey().trim().toLowerCase(Locale.ROOT))) {
                    return Resultat.refus("Fiche n°" + numero + " : il n'y a pas de champ « " + paire.getKey() + " ».");
                }
            }
            for (StudioChamp champ : sesChamps) {
                String tape = valeurDe(demande, champ.getNom());
                if (champ.getType() == TypeChamp.OUI_NON && tape != null
                        && List.of("non", "no", "0", "faux").contains(tape.trim().toLowerCase(Locale.ROOT))) {
                    tape = "false"; // le Studio ne connait que « true » et « false » : « non » voudrait dire OUI
                }
                if (champ.getType() == TypeChamp.LIEN) {
                    continue; // les liens restent vides dans les exemples
                }
                try {
                    String propre = studio.verifier(app.getOrganisation(), champ, tape);
                    if (propre != null) {
                        valeurs.put(StudioService.cle(champ), propre);
                    }
                } catch (ErreurMetier refus) {
                    return Resultat.refus("Fiche n°" + numero + ", champ « " + champ.getNom() + " » : "
                            + refus.getMessage());
                }
            }
            String texte = studio.ecrire(valeurs);
            if (texte.length() > StudioService.TAILLE_MAXIMALE_FICHE) {
                return Resultat.refus("Fiche n°" + numero + " trop longue.");
            }
            enJson.add(texte);
            numero++;
        }
        for (String valeurs : enJson) {
            fiches.save(new StudioFiche(app, valeurs, admin.getUtilisateur().getEmail()));
        }
        return Resultat.ok(enJson.size() + " fiche(s) ajoutée(s) ; l'app en a maintenant " + fiches.countByApp(app) + ".");
    }

    /**
     * La valeur donnee par Claude pour un champ, en cherchant son nom sans
     * tenir compte des majuscules ni des espaces autour.
     *
     * @param fiche la fiche demandee (objet JSON)
     * @param nom   le nom du champ
     * @return la valeur en texte, ou null si elle n'est pas donnee
     */
    private static String valeurDe(JsonNode fiche, String nom) {
        for (Iterator<Map.Entry<String, JsonNode>> it = fiche.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> paire = it.next();
            if (paire.getKey().trim().equalsIgnoreCase(nom)) {
                return paire.getValue().isNull() ? null : paire.getValue().asText();
            }
        }
        return null;
    }

    /**
     * Outil « vider_fiches » : efface les fiches d'exemple.
     *
     * @param app le brouillon
     * @return ce qui a ete fait
     */
    private Resultat viderFiches(StudioApp app) {
        fiches.deleteByApp(app);
        return Resultat.ok("Toutes les fiches d'exemple ont été effacées.");
    }
}
