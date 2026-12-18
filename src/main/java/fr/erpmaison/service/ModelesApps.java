package fr.erpmaison.service;

import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.domaine.VueApp;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Les modeles d'apps du Studio : des apps toutes pretes pour un club
 * (Contacts, Inscriptions, Cotisations, Materiel, Agenda), creees en un clic
 * avec leurs champs, leur vue et, si on le demande, quelques fiches d'exemple.
 *
 * <p>Un modele n'est qu'un point de depart : une fois creee, l'app est une app
 * du Studio comme les autres (on peut renommer, ajouter ou supprimer des champs).</p>
 *
 * <pre>
 *   Studio ── « Partir d'un modèle » ── Cotisations ── [Créer]
 *                                         │
 *        ModelesApps.creer ──► StudioService.creerApp      (l'app)
 *                          ──► StudioService.ajouterChamp  (un appel par champ)
 *                          ──► StudioService.changerVue    (la vue du modele)
 *                          ──► StudioService.enregistrer   (les exemples, si demande)
 * </pre>
 */
@Service
public class ModelesApps {

    /**
     * Un champ d'un modele.
     *
     * @param nom         le nom du champ (« Montant »)
     * @param type        sa sorte
     * @param obligatoire true s'il faut le remplir
     * @param choix       pour CHOIX : les valeurs permises, une par ligne ; null sinon
     * @param liensVers   pour un lien vers une autre app : les noms d'apps a chercher, dans
     *                    l'ordre de preference (« Inscriptions », puis « Contacts »). Si aucune
     *                    n'existe dans l'organisation, le champ devient un simple texte.
     */
    public record ChampModele(String nom, TypeChamp type, boolean obligatoire, String choix, List<String> liensVers) {

        /**
         * Un champ simple (ni liste de choix, ni lien).
         *
         * @param nom         le nom du champ
         * @param type        sa sorte
         * @param obligatoire true s'il faut le remplir
         */
        public ChampModele(String nom, TypeChamp type, boolean obligatoire) {
            this(nom, type, obligatoire, null, List.of());
        }

        /** @return le libelle de sa sorte, pour l'apercu du modele (« Liste de choix ») */
        public String getLibelle() {
            return liensVers.isEmpty() ? type.getLibelle() : "Lien vers " + String.join(" ou ", liensVers);
        }
    }

    /**
     * Un modele d'app.
     *
     * @param code        son identifiant dans l'adresse (« cotisations »)
     * @param nom         le nom de l'app creee
     * @param icone       un emoji pour la tuile du modele
     * @param description la phrase d'explication de l'app
     * @param couleur     la couleur de sa tuile (une couleur de la palette)
     * @param vue         la vue dans laquelle elle s'ouvre
     * @param champs      ses champs, dans l'ordre
     * @param exemples    quelques fiches d'exemple : nom du champ → valeur (format enregistre :
     *                    « 2026-12-18 », « 35 », « true »)
     */
    public record Modele(String code, String nom, String icone, String description, String couleur, VueApp vue,
                         List<ChampModele> champs, List<Map<String, String>> exemples) {
    }

    /**
     * Le resultat d'une creation.
     *
     * @param app      l'app creee
     * @param exemples le nombre de fiches d'exemple ajoutees (0 si on n'en voulait pas ; parfois
     *                 moins que prevu, quand un exemple ne trouve pas sa fiche liee)
     */
    public record Creation(StudioApp app, int exemples) {
    }

    /** Les cotisations, le materiel... se rattachent de preference aux eleves, sinon aux contacts. */
    private static final List<String> VERS_LES_MEMBRES = List.of("Inscriptions", "Contacts");

    private final StudioService studio;

    /**
     * Constructeur appele par Spring.
     *
     * @param studio les regles du Studio (creation d'app, de champs, de fiches)
     */
    public ModelesApps(StudioService studio) {
        this.studio = studio;
    }

    /**
     * Tous les modeles, dans l'ordre ou ils sont proposes. Les dates des exemples
     * sont calculees a partir d'aujourd'hui : l'agenda d'exemple tombe dans les
     * deux semaines qui viennent (aujourd'hui, dans 5 jours, dans 12 jours).
     *
     * @return les modeles
     */
    public List<Modele> modeles() {
        LocalDate aujourdhui = LocalDate.now();
        String saison = aujourdhui.getMonthValue() >= 8
                ? aujourdhui.getYear() + "-" + (aujourdhui.getYear() + 1)
                : (aujourdhui.getYear() - 1) + "-" + aujourdhui.getYear();
        return List.of(
                new Modele("contacts", "Contacts", "📇",
                        "Les élèves, parents, moniteurs et bénévoles du club", Couleurs.BLEU, VueApp.CARTES,
                        List.of(new ChampModele("Nom", TypeChamp.TEXTE, true),
                                new ChampModele("Prénom", TypeChamp.TEXTE, false),
                                new ChampModele("Rôle", TypeChamp.CHOIX, false,
                                        "Élève\nParent\nMoniteur\nBénévole\nAutre", List.of()),
                                new ChampModele("Téléphone", TypeChamp.TELEPHONE, false),
                                new ChampModele("E-mail", TypeChamp.EMAIL, false),
                                new ChampModele("Notes", TypeChamp.NOTES, false)),
                        List.of(Map.of("Nom", "Dupont", "Prénom", "Léa", "Rôle", "Élève",
                                        "Téléphone", "0470 12 34 56"),
                                Map.of("Nom", "Lambert", "Prénom", "Marc", "Rôle", "Moniteur",
                                        "E-mail", "marc.lambert@exemple.be"),
                                Map.of("Nom", "Dupont", "Prénom", "Sophie", "Rôle", "Parent",
                                        "Notes", "Maman de Léa"))),
                new Modele("inscriptions", "Inscriptions", "📝",
                        "Les élèves inscrits : groupe, certificat médical, droit à l'image", Couleurs.VERT,
                        VueApp.GRILLE,
                        List.of(new ChampModele("Élève", TypeChamp.TEXTE, true),
                                new ChampModele("Date de naissance", TypeChamp.DATE, false),
                                new ChampModele("Groupe", TypeChamp.CHOIX, false, "Enfants\nAdos\nAdultes", List.of()),
                                new ChampModele("Parent ou responsable", TypeChamp.TEXTE, false),
                                new ChampModele("Téléphone", TypeChamp.TELEPHONE, false),
                                new ChampModele("E-mail", TypeChamp.EMAIL, false),
                                new ChampModele("Certificat médical", TypeChamp.OUI_NON, false),
                                new ChampModele("Droit à l'image", TypeChamp.OUI_NON, false),
                                new ChampModele("Inscrit le", TypeChamp.DATE, false)),
                        List.of(Map.of("Élève", "Léa Dupont", "Date de naissance", "2016-04-12", "Groupe", "Enfants",
                                        "Parent ou responsable", "Sophie Dupont", "Certificat médical", "true",
                                        "Droit à l'image", "true", "Inscrit le", aujourdhui.withDayOfMonth(1).toString()),
                                Map.of("Élève", "Tom Renard", "Date de naissance", "2011-09-30", "Groupe", "Ados",
                                        "Certificat médical", "false", "Droit à l'image", "true"),
                                Map.of("Élève", "Nadia Benali", "Groupe", "Adultes", "Certificat médical", "true",
                                        "Droit à l'image", "false"))),
                new Modele("cotisations", "Cotisations", "💶",
                        "Qui a payé sa cotisation, combien et quand", Couleurs.AMBRE, VueApp.GRILLE,
                        List.of(new ChampModele("Membre", TypeChamp.LIEN, true, null, VERS_LES_MEMBRES),
                                new ChampModele("Saison", TypeChamp.TEXTE, false),
                                new ChampModele("Montant", TypeChamp.NOMBRE, true),
                                new ChampModele("Payée", TypeChamp.OUI_NON, false),
                                new ChampModele("Payée le", TypeChamp.DATE, false),
                                new ChampModele("Moyen de paiement", TypeChamp.CHOIX, false,
                                        "Virement\nBancontact\nEspèces", List.of())),
                        List.of(Map.of("Membre", "Léa Dupont", "Saison", saison, "Montant", "180", "Payée", "true",
                                        "Payée le", aujourdhui.minusDays(10).toString(), "Moyen de paiement", "Virement"),
                                Map.of("Membre", "Tom Renard", "Saison", saison, "Montant", "180", "Payée", "false"),
                                Map.of("Membre", "Nadia Benali", "Saison", saison, "Montant", "220", "Payée", "true",
                                        "Payée le", aujourdhui.minusDays(3).toString(), "Moyen de paiement", "Espèces"))),
                new Modele("materiel", "Matériel", "🥋",
                        "Ce que le club possède, son état et à qui il est prêté", Couleurs.SARCELLE, VueApp.GRILLE,
                        List.of(new ChampModele("Objet", TypeChamp.TEXTE, true),
                                new ChampModele("Catégorie", TypeChamp.CHOIX, false,
                                        "Tatamis\nProtections\nArmes d'entraînement\nTextile\nAutre", List.of()),
                                new ChampModele("Quantité", TypeChamp.NOMBRE, false),
                                new ChampModele("État", TypeChamp.CHOIX, false, "Neuf\nBon\nUsé\nÀ remplacer", List.of()),
                                new ChampModele("Prêté à", TypeChamp.TEXTE, false),
                                new ChampModele("Prêté le", TypeChamp.DATE, false),
                                new ChampModele("Rendu", TypeChamp.OUI_NON, false)),
                        List.of(Map.of("Objet", "Tatamis 2 cm", "Catégorie", "Tatamis", "Quantité", "40", "État", "Bon"),
                                Map.of("Objet", "Bokken", "Catégorie", "Armes d'entraînement", "Quantité", "12",
                                        "État", "Usé", "Prêté à", "Tom Renard",
                                        "Prêté le", aujourdhui.minusDays(7).toString(), "Rendu", "false"),
                                Map.of("Objet", "Gants de frappe", "Catégorie", "Protections", "Quantité", "8",
                                        "État", "À remplacer"))),
                new Modele("agenda", "Agenda", "📅",
                        "Cours, stages, compétitions et passages de grade", Couleurs.VIOLET, VueApp.CALENDRIER,
                        List.of(new ChampModele("Événement", TypeChamp.TEXTE, true),
                                new ChampModele("Date", TypeChamp.DATE, true),
                                new ChampModele("Type", TypeChamp.CHOIX, false,
                                        "Cours\nStage\nCompétition\nPassage de grade\nRéunion\nFête", List.of()),
                                new ChampModele("Lieu", TypeChamp.TEXTE, false),
                                new ChampModele("Notes", TypeChamp.NOTES, false)),
                        List.of(Map.of("Événement", "Stage de Noël", "Date", aujourdhui.plusDays(5).toString(),
                                        "Type", "Stage", "Lieu", "Dojo"),
                                Map.of("Événement", "Passage de grade", "Date", aujourdhui.plusDays(12).toString(),
                                        "Type", "Passage de grade"),
                                Map.of("Événement", "Réunion des moniteurs", "Date", aujourdhui.toString(),
                                        "Type", "Réunion")))
        );
    }

    /**
     * Un modele, d'apres son code.
     *
     * @param code le code du modele (« agenda »)
     * @return le modele
     * @throws Introuvable si aucun modele n'a ce code
     */
    public Modele modele(String code) {
        return modeles().stream().filter(m -> m.code().equals(code)).findFirst()
                .orElseThrow(() -> new Introuvable("Ce modèle d'app n'existe pas."));
    }

    /**
     * Cree une app a partir d'un modele : l'app, ses champs, sa vue et, si on le
     * demande, ses fiches d'exemple. Si une app porte deja ce nom, la nouvelle
     * s'appelle « Cotisations (2) ». Tout se fait en une fois : en cas de
     * probleme, rien n'est cree.
     *
     * @param admin        le proprietaire ou administrateur qui la cree (deja verifie)
     * @param code         le code du modele
     * @param avecExemples true pour ajouter quelques fiches d'exemple
     * @return l'app creee et le nombre de fiches d'exemple ajoutees
     * @throws Introuvable si le modele n'existe pas
     */
    @Transactional
    public Creation creer(Membre admin, String code, boolean avecExemples) {
        Modele modele = modele(code);
        List<StudioApp> existantes = studio.appsDe(admin.getOrganisation());
        StudioApp app = studio.creerApp(admin, nomLibre(modele.nom(), existantes), modele.description(),
                modele.couleur());

        for (ChampModele champ : modele.champs()) {
            Optional<StudioApp> cible = appLiee(champ, existantes);
            if (cible.isPresent()) {
                studio.ajouterChamp(admin, app.getId(), champ.nom(), TypeChamp.LIEN, champ.obligatoire(), null,
                        cible.get().getId());
            } else {
                // Un lien sans app vers laquelle pointer devient un simple texte (« Membre » tape a la main).
                TypeChamp type = champ.type() == TypeChamp.LIEN ? TypeChamp.TEXTE : champ.type();
                studio.ajouterChamp(admin, app.getId(), champ.nom(), type, champ.obligatoire(), champ.choix(), null);
            }
        }
        // Une app neuve s'ouvre en tableur : on ne change la vue que si le modele en veut une autre.
        if (app.getVue() != modele.vue()) {
            studio.changerVue(admin, app.getId(), modele.vue());
        }
        int exemples = avecExemples ? ajouterExemples(admin, app, modele) : 0;
        return new Creation(app, exemples);
    }

    /**
     * L'app vers laquelle un champ « lien » du modele doit pointer : la premiere
     * de ses preferences qui existe dans l'organisation (nom identique, sans
     * tenir compte des majuscules).
     *
     * @param champ      le champ du modele
     * @param existantes les apps de l'organisation (sans les brouillons)
     * @return l'app trouvee, ou rien (le champ deviendra un texte)
     */
    private static Optional<StudioApp> appLiee(ChampModele champ, List<StudioApp> existantes) {
        for (String nom : champ.liensVers()) {
            Optional<StudioApp> trouvee = existantes.stream()
                    .filter(a -> a.getNom().equalsIgnoreCase(nom)).findFirst();
            if (trouvee.isPresent()) {
                return trouvee;
            }
        }
        return Optional.empty();
    }

    /**
     * Un nom qu'aucune app de l'organisation ne porte encore : « Agenda », sinon
     * « Agenda (2) », « Agenda (3) »...
     *
     * @param nom        le nom voulu
     * @param existantes les apps de l'organisation
     * @return le nom libre
     */
    static String nomLibre(String nom, List<StudioApp> existantes) {
        Set<String> pris = existantes.stream().map(a -> a.getNom().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        String essai = nom;
        for (int n = 2; pris.contains(essai.toLowerCase(Locale.ROOT)); n++) {
            essai = nom + " (" + n + ")";
        }
        return essai;
    }

    /**
     * Ajoute les fiches d'exemple d'un modele. Les valeurs passent par les memes
     * verifications qu'une saisie a l'ecran. Pour un champ devenu « lien », on
     * prend la fiche de l'app liee qui porte exactement ce titre (« Léa Dupont »,
     * creee par les exemples des Inscriptions). Sinon le lien reste vide, et
     * l'exemple est saute si ce champ est obligatoire : on ne rattache jamais un
     * exemple a une vraie fiche du club (une fausse cotisation sur un vrai eleve).
     *
     * @param admin  le proprietaire ou administrateur
     * @param app    l'app qui vient d'etre creee
     * @param modele son modele
     * @return le nombre de fiches d'exemple ajoutees
     */
    private int ajouterExemples(Membre admin, StudioApp app, Modele modele) {
        List<StudioChamp> sesChamps = studio.champsDe(app);
        Map<String, StudioChamp> parNom = new HashMap<>();
        Map<Long, List<StudioService.Option>> fichesLiees = new HashMap<>();
        for (StudioChamp champ : sesChamps) {
            parNom.put(champ.getNom(), champ);
            if (champ.getType() == TypeChamp.LIEN) {
                fichesLiees.put(champ.getId(), studio.options(app.getOrganisation(), champ));
            }
        }
        int ajoutees = 0;
        for (Map<String, String> exemple : modele.exemples()) {
            Map<String, String> saisie = new HashMap<>();
            for (Map.Entry<String, String> valeur : exemple.entrySet()) {
                StudioChamp champ = parNom.get(valeur.getKey());
                if (champ == null) {
                    continue;
                }
                if (champ.getType() == TypeChamp.LIEN) {
                    ficheLiee(fichesLiees.get(champ.getId()), valeur.getValue())
                            .ifPresent(numero -> saisie.put("c" + champ.getId(), numero));
                } else {
                    saisie.put("c" + champ.getId(), valeur.getValue());
                }
            }
            boolean complet = sesChamps.stream()
                    .noneMatch(c -> c.isObligatoire() && !saisie.containsKey("c" + c.getId()));
            if (complet) {
                studio.enregistrer(admin, app, null, saisie);
                ajoutees++;
            }
        }
        return ajoutees;
    }

    /**
     * Choisit la fiche liee d'un exemple : celle qui porte exactement ce titre.
     *
     * @param options les fiches de l'app liee (numero → titre)
     * @param titre   le titre voulu (« Léa Dupont »)
     * @return le numero de la fiche (en texte), ou rien si aucune fiche ne porte ce titre
     */
    static Optional<String> ficheLiee(List<StudioService.Option> options, String titre) {
        return options.stream().filter(o -> o.libelle().equalsIgnoreCase(titre)).map(StudioService.Option::valeur)
                .findFirst();
    }
}
