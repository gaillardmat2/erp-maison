package fr.erpmaison.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.erpmaison.depot.StudioAppDepot;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.StudioFiche;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.domaine.VueApp;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Collator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Le Studio : creer des apps a l'ecran (etape 5).
 *
 * <p>Une app a des champs, et des fiches qui remplissent ces champs. Cette
 * classe regroupe toutes les regles :</p>
 * <ul>
 *   <li>qui peut faire quoi : les proprietaires et administrateurs creent les
 *       apps et leurs champs ; tous les membres ajoutent, modifient et
 *       suppriment les fiches ;</li>
 *   <li>ce qu'une valeur doit respecter, selon la sorte de champ (date valable,
 *       e-mail bien forme, choix permis...) ;</li>
 *   <li>comment une valeur s'affiche (date en jj/mm/aaaa, « Oui » / « Non »,
 *       titre de la fiche liee...).</li>
 * </ul>
 *
 * <p>Isolation : une app est toujours cherchee dans l'organisation de la
 * personne connectee, une fiche ou un champ toujours dans son app. Un numero
 * trafique dans l'adresse ne mene donc jamais chez un autre club.</p>
 */
@Service
public class StudioService {

    /** La forme d'une date a l'ecran : 16/12/2026 (en base, elle est rangee 2026-12-16). */
    private static final DateTimeFormatter DATE_AFFICHEE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /**
     * Le modele d'une adresse e-mail (expression reguliere) : du texte sans
     * espace, un @, puis un nom de domaine avec au moins un point.
     */
    private static final String EMAIL = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
    /**
     * Le modele d'un numero de telephone : de 6 a 25 caracteres pris parmi les
     * chiffres, le +, l'espace, le point, la barre oblique, les parentheses et le tiret.
     */
    private static final String TELEPHONE = "^[+0-9 ./()-]{6,25}$";
    /** Nombre de colonnes montrees dans la liste des fiches (les suivantes sont dans la fiche). */
    private static final int COLONNES_DANS_LA_LISTE = 4;

    /** La taille maximale d'une fiche enregistree (en caracteres JSON), comme la colonne en base. */
    static final int TAILLE_MAXIMALE_FICHE = 20000;

    /**
     * Une valeur proposee dans une liste deroulante (choix, ou fiche liee).
     *
     * @param valeur  ce qui est enregistre
     * @param libelle ce qui est affiche
     */
    public record Option(String valeur, String libelle) {
    }

    /**
     * Un champ du formulaire d'une fiche, pret a afficher.
     *
     * @param champ   le champ
     * @param valeur  la valeur actuelle (ou celle tapee, si le formulaire revient avec une erreur)
     * @param options pour CHOIX et LIEN, les valeurs proposees ; vide sinon
     * @param erreur  le message d'erreur de ce champ, ou null
     * @param cache   true pour un champ « lien » vers une app cachee a la
     *                personne : on ne lui montre pas les fiches de cette app,
     *                et elle ne peut pas changer ce champ
     */
    public record ChampSaisi(StudioChamp champ, String valeur, List<Option> options, String erreur, boolean cache) {
    }

    /**
     * Une case de la liste des fiches.
     *
     * @param texte ce qui est affiche
     * @param lien  une adresse si la case est cliquable (mailto:, tel:, fiche liee), sinon null
     */
    public record Cellule(String texte, String lien) {
    }

    /**
     * Une ligne de la liste des fiches.
     *
     * @param id       le numero de la fiche
     * @param cellules ses cases, une par colonne
     */
    public record Ligne(Long id, List<Cellule> cellules) {
    }

    /**
     * La liste des fiches d'une app, prete a afficher.
     *
     * @param colonnes les champs montres en colonnes
     * @param lignes   les fiches retenues par la recherche
     * @param total    le nombre total de fiches de l'app (sans recherche)
     */
    public record Liste(List<StudioChamp> colonnes, List<Ligne> lignes, int total) {
    }

    /**
     * Le formulaire d'une fiche est revenu avec des erreurs : on le reaffiche
     * avec ce que la personne avait tape et un message par champ fautif.
     *
     * <p>C'est une exception : la lancer depuis {@link #enregistrer} annule la
     * transaction, donc rien n'est enregistre. StudioController l'attrape et
     * reaffiche le formulaire au lieu de la laisser a GestionErreurs.</p>
     */
    public static class SaisieInvalide extends ErreurMetier {

        /**
         * Le formulaire a reafficher. « transient » : une exception Java peut
         * etre convertie en octets (serialisee) ; ce mot dit d'ignorer alors
         * cette liste, dont les objets ne savent pas l'etre.
         */
        private final transient List<ChampSaisi> champs;

        /**
         * Cree l'erreur, avec le message general affiche en haut de la page.
         *
         * @param champs  le formulaire tel que tape, avec les messages d'erreur
         * @param message le message general, ou null pour le message par
         *                defaut (« corrigez les champs signales »)
         */
        public SaisieInvalide(List<ChampSaisi> champs, String message) {
            super(message == null ? "La fiche n'est pas enregistrée : corrigez les champs signalés." : message);
            this.champs = champs;
        }

        /** @return le formulaire a reafficher */
        public List<ChampSaisi> getChamps() {
            return champs;
        }
    }

    // Les outils dont le service a besoin, fournis par Spring au constructeur.
    private final StudioAppDepot apps;
    private final StudioChampDepot champs;
    private final StudioFicheDepot fiches;
    private final JournalService journal;
    private final ObjectMapper json;
    private final AccesStudioService acces;

    /**
     * Constructeur appele par Spring.
     *
     * @param apps    les apps du Studio
     * @param champs  leurs champs
     * @param fiches  leurs fiches
     * @param journal pour noter les changements importants (apps et champs)
     * @param json    pour lire et ecrire les valeurs des fiches
     * @param acces   pour savoir quelles apps la personne peut voir (champs « lien »)
     */
    public StudioService(StudioAppDepot apps, StudioChampDepot champs, StudioFicheDepot fiches,
                         JournalService journal, ObjectMapper json, AccesStudioService acces) {
        this.apps = apps;
        this.champs = champs;
        this.fiches = fiches;
        this.journal = journal;
        this.json = json;
        this.acces = acces;
    }

    // ================================================================ apps

    /**
     * Les apps du Studio d'une organisation, sans les brouillons de l'Atelier IA.
     *
     * @param organisation l'organisation
     * @return ses apps publiees, par nom
     */
    @Transactional(readOnly = true)
    public List<StudioApp> appsDe(Organisation organisation) {
        return apps.findByOrganisationAndBrouillonFalseOrderByNomAsc(organisation);
    }

    /**
     * Une app de l'organisation de la personne connectee.
     *
     * @param moi le membre connecte
     * @param id  le numero de l'app
     * @return l'app
     * @throws Introuvable si elle n'existe pas dans cette organisation
     */
    @Transactional(readOnly = true)
    public StudioApp app(Membre moi, Long id) {
        return apps.findByIdAndOrganisation(id, moi.getOrganisation())
                .orElseThrow(() -> new Introuvable("Cette app n'existe pas, ou n'est pas de votre organisation."));
    }

    /**
     * Cree une app vide.
     *
     * @param admin       le proprietaire ou administrateur qui la cree (deja verifie)
     * @param nom         son nom
     * @param description une phrase d'explication (facultative)
     * @param couleur     la couleur de sa tuile
     * @return l'app creee
     * @throws ErreurMetier si le nom est vide ou trop long
     */
    @Transactional
    public StudioApp creerApp(Membre admin, String nom, String description, String couleur) {
        String propre = texte(nom);
        if (propre.isEmpty() || propre.length() > 80) {
            throw new ErreurMetier("Donnez un nom à l'app (80 caractères au plus).");
        }
        String explication = texte(description);
        if (explication.length() > 200) {
            throw new ErreurMetier("La description fait 200 caractères au plus.");
        }
        StudioApp app = apps.save(new StudioApp(admin.getOrganisation(), propre,
                explication.isEmpty() ? null : explication, Couleurs.valide(couleur)));
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "App Studio créée", propre);
        return app;
    }

    /**
     * Supprime une app, ses champs et toutes ses fiches. Les champs LIEN des
     * autres apps qui pointaient vers elle sont delies (ils restent, vides).
     *
     * @param admin le proprietaire ou administrateur (deja verifie)
     * @param id    le numero de l'app
     * @throws Introuvable si elle n'existe pas dans cette organisation
     */
    @Transactional
    public void supprimerApp(Membre admin, Long id) {
        // Ses acces particuliers (studio_acces) disparaissent avec elle :
        // la base les efface d'elle-meme (« on delete cascade », migration V5).
        StudioApp app = app(admin, id);
        for (StudioChamp lien : champs.findByAppLiee(app.getId())) {
            lien.delier();
        }
        fiches.deleteByApp(app);
        champs.deleteAll(champs.findByAppOrderByOrdreAscIdAsc(app));
        apps.delete(app);
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "App Studio supprimée",
                app.getNom());
    }

    /**
     * Les vues qui ont du sens pour une app : le calendrier seulement si elle a
     * un champ date (c'est lui qui place les fiches dans les jours).
     *
     * @param app l'app
     * @return les vues possibles, dans l'ordre des onglets
     */
    @Transactional(readOnly = true)
    public List<VueApp> vuesPossibles(StudioApp app) {
        boolean uneDate = champs.findByAppOrderByOrdreAscIdAsc(app).stream()
                .anyMatch(champ -> champ.getType() == TypeChamp.DATE);
        return Arrays.stream(VueApp.values()).filter(vue -> vue != VueApp.CALENDRIER || uneDate).toList();
    }

    /**
     * Change la vue principale d'une app (celle qui s'ouvre quand on clique sa tuile).
     *
     * @param admin le proprietaire ou administrateur (deja verifie)
     * @param appId le numero de l'app
     * @param vue   la nouvelle vue
     * @throws Introuvable  si l'app n'est pas de son organisation
     * @throws ErreurMetier si c'est le calendrier et que l'app n'a pas de champ date
     */
    @Transactional
    public void changerVue(Membre admin, Long appId, VueApp vue) {
        StudioApp app = app(admin, appId);
        if (!vuesPossibles(app).contains(vue)) {
            throw new ErreurMetier("Le calendrier demande un champ « Date » : ajoutez-en un d'abord.");
        }
        app.setVue(vue);
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Vue d'app Studio changée",
                app.getNom() + " → " + vue.getLibelle());
    }

    // ============================================================== champs

    /**
     * Les champs d'une app, dans l'ordre d'affichage.
     *
     * @param app l'app (deja verifiee pour l'organisation)
     * @return ses champs
     */
    @Transactional(readOnly = true)
    public List<StudioChamp> champsDe(StudioApp app) {
        return champs.findByAppOrderByOrdreAscIdAsc(app);
    }

    /**
     * Ajoute un champ a la fin d'une app.
     *
     * @param admin       le proprietaire ou administrateur (deja verifie)
     * @param appId       le numero de l'app
     * @param nom         le nom du champ
     * @param type        sa sorte
     * @param obligatoire true s'il doit etre rempli
     * @param choix       pour CHOIX, les valeurs permises (une par ligne)
     * @param appLieeId   pour LIEN, le numero de l'app dont on choisira une fiche
     * @throws ErreurMetier si quelque chose manque ou ne va pas
     */
    @Transactional
    public void ajouterChamp(Membre admin, Long appId, String nom, TypeChamp type, boolean obligatoire,
                             String choix, Long appLieeId) {
        StudioApp app = app(admin, appId);
        String propre = texte(nom);
        if (propre.isEmpty() || propre.length() > 60) {
            throw new ErreurMetier("Donnez un nom au champ (60 caractères au plus).");
        }
        if (type == null) {
            throw new ErreurMetier("Choisissez la sorte de champ.");
        }
        String listeDeChoix = null;
        Long lien = null;
        if (type == TypeChamp.CHOIX) {
            listeDeChoix = texte(choix);
            if (listeDeChoix.isEmpty() || listeDeChoix.length() > 2000) {
                throw new ErreurMetier("Écrivez les choix possibles, un par ligne (2000 caractères au plus).");
            }
        }
        if (type == TypeChamp.LIEN) {
            if (appLieeId == null) {
                throw new ErreurMetier("Choisissez l'app vers laquelle ce champ pointe.");
            }
            StudioApp cible = app(admin, appLieeId);
            if (cible.isBrouillon()) {
                throw new ErreurMetier("Cette app est encore un brouillon de l'Atelier IA : publiez-la d'abord.");
            }
            lien = cible.getId();
        }
        List<StudioChamp> existants = champs.findByAppOrderByOrdreAscIdAsc(app);
        int ordre = existants.isEmpty() ? 1 : existants.get(existants.size() - 1).getOrdre() + 1;
        champs.save(new StudioChamp(app, propre, type, obligatoire, ordre, listeDeChoix, lien));
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Champ ajouté",
                app.getNom() + " : " + propre + " (" + type.getLibelle() + ")");
    }

    /**
     * Supprime un champ. Les valeurs deja saisies restent dans les fiches mais
     * ne s'affichent plus.
     *
     * @param admin   le proprietaire ou administrateur (deja verifie)
     * @param appId   le numero de l'app
     * @param champId le numero du champ
     * @throws Introuvable si l'app ou le champ n'existe pas
     */
    @Transactional
    public void supprimerChamp(Membre admin, Long appId, Long champId) {
        StudioApp app = app(admin, appId);
        StudioChamp champ = champ(app, champId);
        champs.delete(champ);
        journal.noter(admin.getOrganisation(), admin.getUtilisateur().getEmail(), "Champ supprimé",
                app.getNom() + " : " + champ.getNom());
    }

    /**
     * Fait monter un champ d'une place (il echange sa place avec le precedent).
     * Le premier champ sert de titre aux fiches.
     *
     * @param admin   le proprietaire ou administrateur (deja verifie)
     * @param appId   le numero de l'app
     * @param champId le numero du champ
     * @throws Introuvable si l'app ou le champ n'existe pas
     */
    @Transactional
    public void monterChamp(Membre admin, Long appId, Long champId) {
        StudioApp app = app(admin, appId);
        List<StudioChamp> liste = champs.findByAppOrderByOrdreAscIdAsc(app);
        for (int i = 1; i < liste.size(); i++) {
            if (liste.get(i).getId().equals(champId)) {
                // On renumerote tout (1, 2, 3...) en echangeant les deux : ainsi,
                // meme deux champs qui auraient le meme numero se departagent.
                StudioChamp precedent = liste.get(i - 1);
                liste.set(i - 1, liste.get(i));
                liste.set(i, precedent);
                for (int j = 0; j < liste.size(); j++) {
                    liste.get(j).setOrdre(j + 1);
                }
                return;
            }
        }
        champ(app, champId); // Introuvable si le champ n'est pas de cette app ; sinon il est deja premier.
    }

    // ============================================================== fiches

    /**
     * La liste des fiches d'une app, filtree par une recherche.
     *
     * @param moi        le membre connecte : une case « lien » vers une app qui
     *                   lui est cachee affiche « (app cachée) », sans titre ni lien
     * @param app        l'app (deja verifiee pour l'organisation et les droits)
     * @param recherche  le texte cherche dans les colonnes affichees (vide : tout)
     * @return la liste prete a afficher, triee sur le premier champ (nombres et
     *         dates dans leur ordre naturel, textes par ordre alphabetique)
     */
    @Transactional(readOnly = true)
    public Liste liste(Membre moi, StudioApp app, String recherche) {
        return liste(app, recherche, acces.numerosVisibles(moi));
    }

    /**
     * Les fiches d'une app pour un bloc « liste » d'un site public : les
     * premieres colonnes, sans les champs « lien » (le public ne voit aucune
     * autre app), limitees a un nombre de fiches.
     *
     * @param app    l'app (deja verifiee pour l'organisation du site)
     * @param nombre combien de fiches au plus
     * @return la liste prete a afficher
     */
    @Transactional(readOnly = true)
    public Liste listePublique(StudioApp app, int nombre) {
        Liste complete = liste(app, "", Set.of());
        List<Integer> gardees = new ArrayList<>();
        for (int i = 0; i < complete.colonnes().size(); i++) {
            if (complete.colonnes().get(i).getType() != TypeChamp.LIEN) {
                gardees.add(i);
            }
        }
        List<StudioChamp> colonnes = gardees.stream().map(complete.colonnes()::get).toList();
        List<Ligne> lignes = complete.lignes().stream().limit(Math.max(0, nombre))
                .map(ligne -> new Ligne(ligne.id(), gardees.stream().map(ligne.cellules()::get).toList()))
                .toList();
        return new Liste(colonnes, lignes, complete.total());
    }

    /**
     * La liste des fiches, pour qui voit les apps donnees.
     *
     * @param app          l'app
     * @param recherche    le texte cherche (vide : tout)
     * @param appsVisibles les numeros des apps visibles (pour les champs « lien »)
     * @return la liste prete a afficher
     */
    private Liste liste(StudioApp app, String recherche, Set<Long> appsVisibles) {
        List<StudioChamp> tous = champs.findByAppOrderByOrdreAscIdAsc(app);
        List<StudioChamp> colonnes = tous.subList(0, Math.min(COLONNES_DANS_LA_LISTE, tous.size()));
        Map<Long, Map<String, String>> titresLies = titresDesFichesLiees(app.getOrganisation(), colonnes);
        String cherche = texte(recherche).toLowerCase(Locale.ROOT);
        List<StudioFiche> toutes = fiches.findByAppOrderByIdAsc(app);
        List<Ligne> lignes = new ArrayList<>();
        // Le tri suit le premier champ (le titre). La cle de tri de chaque
        // fiche est rangee par numero de fiche (les numeros sont uniques).
        StudioChamp premier = colonnes.isEmpty() ? null : colonnes.get(0);
        Map<Long, Object> clesDeTri = new HashMap<>();
        for (StudioFiche fiche : toutes) {
            Map<String, String> valeurs = lire(fiche);
            List<Cellule> cellules = new ArrayList<>();
            for (StudioChamp champ : colonnes) {
                Cellule cellule = cellule(champ, valeurs.get(cle(champ)), titresLies.get(champ.getId()));
                if (lienCache(champ, appsVisibles) && !cellule.texte().isEmpty()) {
                    // App liee cachee : ni le titre de la fiche, ni le lien.
                    cellule = new Cellule("(app cachée)", null);
                }
                cellules.add(cellule);
            }
            if (cherche.isEmpty() || contient(cellules, cherche)) {
                lignes.add(new Ligne(fiche.getId(), cellules));
                clesDeTri.put(fiche.getId(), premier == null ? null
                        : cleDeTri(premier, valeurs.get(cle(premier)), cellules.get(0).texte()));
            }
        }
        Collator alphabet = alphabetFrancais();
        lignes.sort((a, b) -> comparer(clesDeTri.get(a.id()), clesDeTri.get(b.id()), alphabet));
        return new Liste(colonnes, lignes, toutes.size());
    }

    /**
     * Le formulaire d'une fiche : vide pour une nouvelle fiche, rempli pour
     * une fiche existante.
     *
     * @param moi     le membre connecte (pour les champs « lien » vers une app cachee)
     * @param app     l'app (deja verifiee pour l'organisation et les droits)
     * @param ficheId le numero de la fiche, ou null pour une nouvelle
     * @return un element par champ, avec sa valeur et ses options
     * @throws Introuvable si la fiche n'est pas de cette app
     */
    @Transactional(readOnly = true)
    public List<ChampSaisi> formulaire(Membre moi, StudioApp app, Long ficheId) {
        Map<String, String> valeurs = ficheId == null ? Map.of() : lire(fiche(app, ficheId));
        Set<Long> appsVisibles = acces.numerosVisibles(moi);
        List<ChampSaisi> formulaire = new ArrayList<>();
        for (StudioChamp champ : champs.findByAppOrderByOrdreAscIdAsc(app)) {
            formulaire.add(champSaisi(app, champ, valeurs.get(cle(champ)), null, appsVisibles));
        }
        return formulaire;
    }

    /**
     * Enregistre une fiche (nouvelle ou modifiee) apres avoir verifie chaque valeur.
     *
     * Un champ « lien » vers une app cachee a la personne n'est pas touche :
     * il garde sa valeur (le formulaire ne le lui proposait pas).
     *
     * @param moi     le membre connecte (droit de modifier deja verifie)
     * @param app     l'app (deja verifiee pour l'organisation)
     * @param ficheId le numero de la fiche a modifier, ou null pour en creer une
     * @param saisie  ce que le formulaire a envoye : « c12 » → valeur du champ 12
     * @return le numero de la fiche enregistree
     * @throws SaisieInvalide si une valeur ne respecte pas les regles de son champ
     * @throws Introuvable    si la fiche n'est pas de cette app
     */
    @Transactional
    public Long enregistrer(Membre moi, StudioApp app, Long ficheId, Map<String, String> saisie) {
        return enregistrer(app, ficheId, saisie, moi.getUtilisateur().getEmail(), acces.numerosVisibles(moi));
    }

    /**
     * Le formulaire d'une app du Studio pour un bloc « formulaire » d'un site
     * public : tous les champs sauf les « liens » (le public ne voit aucune
     * autre app ; a l'enregistrement, ils restent vides).
     *
     * @param app l'app (deja verifiee pour l'organisation du site)
     * @return un element par champ, vide
     */
    @Transactional(readOnly = true)
    public List<ChampSaisi> formulairePublic(StudioApp app) {
        List<ChampSaisi> formulaire = new ArrayList<>();
        for (StudioChamp champ : champs.findByAppOrderByOrdreAscIdAsc(app)) {
            if (champ.getType() != TypeChamp.LIEN) { // le public ne voit aucune autre app
                formulaire.add(champSaisi(app, champ, null, null, Set.of()));
            }
        }
        return formulaire;
    }

    /**
     * Enregistre une nouvelle fiche envoyee par le formulaire d'un site public.
     * Memes verifications que pour un membre ; les champs « lien » restent vides.
     *
     * @param app     l'app qui recoit l'envoi (deja verifiee pour l'organisation du site)
     * @param saisie  ce que le formulaire a envoye : « c12 » → valeur du champ 12
     * @param auteur  ce qui est note comme auteur (« site : Cours d'essai »)
     * @return le numero de la fiche creee
     * @throws SaisieInvalide si une valeur ne respecte pas les regles de son champ
     */
    @Transactional
    public Long enregistrerDepuisSite(StudioApp app, Map<String, String> saisie, String auteur) {
        return enregistrer(app, null, saisie, auteur, Set.of());
    }

    /**
     * Enregistre une fiche : le travail commun aux membres et aux sites.
     *
     * @param app          l'app
     * @param ficheId      la fiche a modifier, ou null pour en creer une
     * @param saisie       ce que le formulaire a envoye
     * @param auteur       qui est note comme auteur
     * @param appsVisibles les apps visibles par l'auteur : un champ « lien »
     *                     vers une autre app n'est pas touche
     * @return le numero de la fiche enregistree
     */
    private Long enregistrer(StudioApp app, Long ficheId, Map<String, String> saisie, String auteur,
                             Set<Long> appsVisibles) {
        StudioFiche existante = ficheId == null ? null : fiche(app, ficheId);
        // On part des valeurs existantes : celles d'un champ supprime restent en place.
        Map<String, String> valeurs = existante == null ? new LinkedHashMap<>() : new LinkedHashMap<>(lire(existante));
        List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(app);
        Map<Long, String> erreurs = new HashMap<>();
        for (StudioChamp champ : sesChamps) {
            if (lienCache(champ, appsVisibles)) {
                continue; // champ cache a cette personne : on garde la valeur existante
            }
            try {
                String propre = verifier(app.getOrganisation(), champ, saisie.get("c" + champ.getId()));
                if (propre == null) {
                    valeurs.remove(cle(champ));
                } else {
                    valeurs.put(cle(champ), propre);
                }
            } catch (ErreurMetier refus) {
                erreurs.put(champ.getId(), refus.getMessage());
            }
        }
        if (!erreurs.isEmpty()) {
            throw new SaisieInvalide(reaffichage(app, sesChamps, saisie, erreurs, valeurs, appsVisibles), null);
        }
        String enJson = ecrire(valeurs);
        if (enJson.length() > TAILLE_MAXIMALE_FICHE) {
            throw new SaisieInvalide(reaffichage(app, sesChamps, saisie, Map.of(), valeurs, appsVisibles),
                    "Cette fiche est trop longue : raccourcissez les textes.");
        }
        if (existante == null) {
            return fiches.save(new StudioFiche(app, enJson, auteur)).getId();
        }
        existante.modifier(enJson, auteur);
        return existante.getId();
    }

    /**
     * Le formulaire a reafficher apres un refus : ce que la personne a tape,
     * et un message sous chaque champ fautif. Les options des listes ne sont
     * calculees qu'ici, en cas d'erreur : une fiche bien remplie n'en a pas besoin.
     *
     * @param app       l'app
     * @param sesChamps ses champs, dans l'ordre
     * @param saisie    ce que le formulaire a envoye
     * @param erreurs   numero de champ → message d'erreur
     * @param valeurs   les valeurs de la fiche (pour les champs caches, que la
     *                  personne n'a pas pu taper)
     * @param appsVisibles les numeros des apps que la personne peut voir
     * @return le formulaire a reafficher
     */
    private List<ChampSaisi> reaffichage(StudioApp app, List<StudioChamp> sesChamps, Map<String, String> saisie,
                                         Map<Long, String> erreurs, Map<String, String> valeurs,
                                         Set<Long> appsVisibles) {
        List<ChampSaisi> formulaire = new ArrayList<>();
        for (StudioChamp champ : sesChamps) {
            String valeur = lienCache(champ, appsVisibles) ? valeurs.get(cle(champ)) : saisie.get("c" + champ.getId());
            formulaire.add(champSaisi(app, champ, valeur, erreurs.get(champ.getId()), appsVisibles));
        }
        return formulaire;
    }

    /**
     * Prepare un champ du formulaire. Pour un champ « lien » vers une app
     * cachee a la personne, aucune option : elle ne doit pas decouvrir les
     * fiches de cette app.
     *
     * @param app          l'app de la fiche
     * @param champ        le champ
     * @param valeur       sa valeur actuelle ou tapee
     * @param erreur       son message d'erreur, ou null
     * @param appsVisibles les numeros des apps que la personne peut voir
     * @return le champ pret a afficher
     */
    private ChampSaisi champSaisi(StudioApp app, StudioChamp champ, String valeur, String erreur,
                                  Set<Long> appsVisibles) {
        boolean cache = lienCache(champ, appsVisibles);
        List<Option> options = cache ? List.of() : options(app.getOrganisation(), champ);
        return new ChampSaisi(champ, valeur, options, erreur, cache);
    }

    /**
     * Dit si un champ est un « lien » vers une app que la personne ne peut pas voir.
     *
     * @param champ        le champ
     * @param appsVisibles les numeros des apps que la personne peut voir
     * @return true si c'est un lien vers une app cachee a la personne
     */
    static boolean lienCache(StudioChamp champ, Set<Long> appsVisibles) {
        return champ.getType() == TypeChamp.LIEN && champ.getAppLiee() != null
                && !appsVisibles.contains(champ.getAppLiee());
    }

    /**
     * Supprime une fiche.
     *
     * @param moi     le membre connecte (tout membre peut le faire)
     * @param app     l'app (deja verifiee pour l'organisation)
     * @param ficheId le numero de la fiche
     * @throws Introuvable si la fiche n'est pas de cette app
     */
    @Transactional
    public void supprimerFiche(Membre moi, StudioApp app, Long ficheId) {
        StudioFiche fiche = fiche(app, ficheId);
        String titre = titre(fiche, champs.findByAppOrderByOrdreAscIdAsc(app));
        fiches.delete(fiche);
        journal.noter(moi.getOrganisation(), moi.getUtilisateur().getEmail(), "Fiche supprimée",
                app.getNom() + " : " + titre);
    }

    /**
     * Une fiche telle que l'API la donne aux sites codes : ses valeurs brutes,
     * comme elles sont enregistrees (dates « 2026-12-16 », nombres « 12.5 »,
     * oui/non « true »), rangees par cle de champ (« c12 »).
     *
     * @param id      le numero de la fiche
     * @param creeLe  le moment de sa creation
     * @param valeurs cle du champ (« c12 ») → valeur ; un champ vide n'y est pas
     */
    public record FicheBrute(Long id, Instant creeLe, Map<String, String> valeurs) {
    }

    /**
     * Les fiches d'une app pour l'API des sites codes, sans les champs
     * « lien » (un site code ne voit que les apps qui lui sont permises).
     *
     * @param app l'app (droit de lecture deja verifie)
     * @return ses fiches, de la plus ancienne a la plus recente
     */
    @Transactional(readOnly = true)
    public List<FicheBrute> fichesBrutes(StudioApp app) {
        List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(app).stream()
                .filter(champ -> champ.getType() != TypeChamp.LIEN).toList();
        List<FicheBrute> resultat = new ArrayList<>();
        for (StudioFiche fiche : fiches.findByAppOrderByIdAsc(app)) {
            Map<String, String> valeurs = lire(fiche);
            Map<String, String> brutes = new LinkedHashMap<>();
            for (StudioChamp champ : sesChamps) {
                String valeur = valeurs.get(cle(champ));
                if (valeur != null) {
                    brutes.put("c" + champ.getId(), valeur);
                }
            }
            resultat.add(new FicheBrute(fiche.getId(), fiche.getCreeLe(), brutes));
        }
        return resultat;
    }

    /**
     * Le nombre de fiches d'une app (pour les tuiles).
     *
     * @param app l'app
     * @return combien de fiches elle a
     */
    @Transactional(readOnly = true)
    public long nombreDeFiches(StudioApp app) {
        return fiches.countByApp(app);
    }

    // ======================================================== regles par type

    /**
     * Verifie une valeur tapee et la met sous sa forme enregistree.
     *
     * @param organisation l'organisation (pour verifier une fiche liee)
     * @param champ        le champ
     * @param tape         ce que la personne a tape (peut etre null ou vide)
     * @return la valeur a enregistrer, ou null si le champ est laisse vide
     * @throws ErreurMetier avec un message clair si la valeur ne convient pas
     */
    String verifier(Organisation organisation, StudioChamp champ, String tape) {
        String valeur = texte(tape);
        if (champ.getType() == TypeChamp.OUI_NON) {
            // Une case non cochee n'envoie rien : c'est « non ».
            return valeur.isEmpty() || valeur.equalsIgnoreCase("false") ? "false" : "true";
        }
        if (champ.getType() == TypeChamp.LIEN && champ.getAppLiee() == null) {
            // L'app liee a ete supprimee : le champ ne peut plus rien recevoir,
            // et il ne doit pas empecher d'enregistrer la fiche, meme s'il etait obligatoire.
            return null;
        }
        if (valeur.isEmpty()) {
            if (champ.isObligatoire()) {
                throw new ErreurMetier("Ce champ est obligatoire.");
            }
            return null;
        }
        return switch (champ.getType()) {
            case TEXTE -> limite(valeur, 200);
            case NOTES -> limite(valeur, 4000);
            case NOMBRE -> nombre(valeur);
            case DATE -> date(valeur);
            case CHOIX -> {
                if (!champ.listeDesChoix().contains(valeur)) {
                    throw new ErreurMetier("Choisissez une valeur de la liste.");
                }
                yield valeur;
            }
            case EMAIL -> {
                if (valeur.length() > 160 || !valeur.matches(EMAIL)) {
                    throw new ErreurMetier("Adresse e-mail invalide (exemple : lina@club.be).");
                }
                yield valeur.toLowerCase(Locale.ROOT);
            }
            case TELEPHONE -> {
                if (!valeur.matches(TELEPHONE)) {
                    throw new ErreurMetier("Numéro invalide : chiffres, espaces et + seulement (exemple : +32 470 12 34 56).");
                }
                yield valeur;
            }
            case LIEN -> lien(organisation, champ, valeur);
            case OUI_NON -> "true"; // deja traite plus haut ; present pour que le compilateur voie tous les cas
        };
    }

    /**
     * Refuse un texte trop long.
     *
     * @param valeur le texte
     * @param max    le nombre de caracteres permis
     * @return le texte, s'il n'est pas trop long
     * @throws ErreurMetier s'il l'est
     */
    private static String limite(String valeur, int max) {
        if (valeur.length() > max) {
            throw new ErreurMetier(max + " caractères au plus (" + valeur.length() + " tapés).");
        }
        return valeur;
    }

    /**
     * Verifie un nombre et le met sous une forme unique (point decimal).
     *
     * @param valeur le nombre tape (« 12,5 » ou « 1 000 » sont acceptes)
     * @return le nombre, par exemple « 12.5 »
     * @throws ErreurMetier si ce n'est pas un nombre, ou s'il est trop long
     *                      (plus de 30 caracteres), trop grand (plus de 30
     *                      chiffres avant la virgule) ou trop precis (plus de
     *                      10 chiffres apres)
     */
    private static String nombre(String valeur) {
        String propre = valeur.replace(" ", "").replace(',', '.');
        // Garde-fou : « 1e999999999 » est un nombre valable pour Java, mais
        // l'ecrire en entier ferait un texte d'un milliard de chiffres, de quoi
        // saturer la memoire du serveur. On limite donc sa taille AVANT tout calcul.
        if (propre.length() > 30) {
            throw new ErreurMetier("Nombre trop long (30 caractères au plus).");
        }
        BigDecimal nombre;
        try {
            nombre = new BigDecimal(propre).stripTrailingZeros();
        } catch (NumberFormatException pasUnNombre) {
            throw new ErreurMetier("Ce n'est pas un nombre (exemple : 12,5).");
        } catch (ArithmeticException horsLimites) {
            // « 100e2147483647 » : en retirant ses zeros, l'echelle du nombre
            // deborde des limites de Java.
            throw new ErreurMetier("Nombre trop grand (30 chiffres avant la virgule au plus).");
        }
        // scale() = nombre de chiffres apres la virgule (negatif pour un
        // nombre rond : 1E+11 a une scale de -11) ; precision() - scale() =
        // nombre de chiffres avant la virgule. On calcule en long pour ne
        // pas deborder si la scale est enorme.
        if (nombre.scale() > 10) {
            throw new ErreurMetier("Nombre trop précis (10 chiffres après la virgule au plus).");
        }
        if ((long) nombre.precision() - nombre.scale() > 30) {
            throw new ErreurMetier("Nombre trop grand (30 chiffres avant la virgule au plus).");
        }
        return nombre.toPlainString();
    }

    /**
     * Verifie une date (le champ date du navigateur envoie « 2026-12-16 »).
     *
     * @param valeur la date tapee
     * @return la date sous la forme aaaa-mm-jj
     * @throws ErreurMetier si ce n'est pas une date valable
     */
    private static String date(String valeur) {
        try {
            return LocalDate.parse(valeur).toString();
        } catch (DateTimeParseException pasUneDate) {
            throw new ErreurMetier("Date invalide.");
        }
    }

    /**
     * Verifie qu'une fiche liee existe bien dans l'app liee (de la meme organisation).
     *
     * @param organisation l'organisation
     * @param champ        le champ LIEN
     * @param valeur       le numero de la fiche choisie
     * @return le numero de la fiche, en texte
     * @throws ErreurMetier si la fiche n'existe pas (ou si l'app liee vient
     *                      d'etre supprimee par quelqu'un d'autre)
     */
    private String lien(Organisation organisation, StudioChamp champ, String valeur) {
        // Un champ sans app liee n'arrive pas ici : verifier() le laisse vide.
        try {
            Long id = Long.valueOf(valeur);
            StudioApp liee = apps.findByIdAndOrganisation(champ.getAppLiee(), organisation)
                    .orElseThrow(() -> new ErreurMetier("L'app liée à ce champ a été supprimée."));
            return fiches.findByIdAndApp(id, liee).map(f -> f.getId().toString())
                    .orElseThrow(() -> new ErreurMetier("Cette fiche n'existe plus."));
        } catch (NumberFormatException pasUnNumero) {
            throw new ErreurMetier("Choisissez une fiche de la liste.");
        }
    }

    // ============================================================ affichage

    /**
     * La case d'une liste pour une valeur : texte lisible et, si utile, lien.
     *
     * @param champ      le champ
     * @param valeur     la valeur enregistree (peut etre null)
     * @param titresLies pour LIEN, les titres des fiches de l'app liee (numero → titre)
     * @return la case a afficher
     */
    Cellule cellule(StudioChamp champ, String valeur, Map<String, String> titresLies) {
        if (valeur == null || valeur.isEmpty()) {
            return new Cellule(champ.getType() == TypeChamp.OUI_NON ? "Non" : "", null);
        }
        return switch (champ.getType()) {
            case DATE -> new Cellule(dateAffichee(valeur), null);
            case OUI_NON -> new Cellule("true".equals(valeur) ? "Oui" : "Non", null);
            case NOMBRE -> new Cellule(valeur.replace('.', ','), null);
            case EMAIL -> new Cellule(valeur, "mailto:" + valeur);
            case TELEPHONE -> new Cellule(valeur, "tel:" + valeur.replaceAll("[^+0-9]", ""));
            case LIEN -> {
                String titre = titresLies == null ? null : titresLies.get(valeur);
                yield titre == null
                        ? new Cellule("(fiche supprimée)", null)
                        : new Cellule(titre, "/studio/apps/" + champ.getAppLiee() + "/fiches/" + valeur);
            }
            default -> new Cellule(valeur, null);
        };
    }

    /**
     * Le titre d'une fiche : la valeur de son premier champ, ou « Fiche n° 12 ».
     *
     * @param fiche  la fiche
     * @param champs les champs de son app, dans l'ordre
     * @return le titre a afficher
     */
    public String titre(StudioFiche fiche, List<StudioChamp> champs) {
        String defaut = "Fiche n° " + fiche.getId();
        if (champs.isEmpty() || champs.get(0).getType() == TypeChamp.LIEN) {
            return defaut;
        }
        String valeur = lire(fiche).get(cle(champs.get(0)));
        String texte = cellule(champs.get(0), valeur, null).texte();
        return texte.isEmpty() ? defaut : texte;
    }

    /**
     * Les options d'une liste deroulante : les choix d'un champ CHOIX, ou les
     * fiches de l'app liee pour un champ LIEN.
     *
     * @param organisation l'organisation
     * @param champ        le champ
     * @return les options, triees ; vide pour les autres sortes de champs
     */
    List<Option> options(Organisation organisation, StudioChamp champ) {
        if (champ.getType() == TypeChamp.CHOIX) {
            return champ.listeDesChoix().stream().map(c -> new Option(c, c)).toList();
        }
        if (champ.getType() == TypeChamp.LIEN && champ.getAppLiee() != null) {
            return titres(organisation, champ.getAppLiee()).entrySet().stream()
                    .map(e -> new Option(e.getKey(), e.getValue()))
                    .sorted(Comparator.comparing(Option::libelle, alphabetFrancais()))
                    .toList();
        }
        return List.of();
    }

    /**
     * Pour chaque colonne LIEN, les titres des fiches de l'app liee.
     *
     * @param organisation l'organisation
     * @param colonnes     les champs affiches
     * @return numero du champ → (numero de fiche → titre)
     */
    Map<Long, Map<String, String>> titresDesFichesLiees(Organisation organisation, List<StudioChamp> colonnes) {
        Map<Long, Map<String, String>> resultat = new HashMap<>();
        for (StudioChamp champ : colonnes) {
            if (champ.getType() == TypeChamp.LIEN && champ.getAppLiee() != null) {
                resultat.put(champ.getId(), titres(organisation, champ.getAppLiee()));
            }
        }
        return resultat;
    }

    /**
     * Les titres de toutes les fiches d'une app.
     *
     * @param organisation l'organisation (l'app doit en faire partie)
     * @param appId        le numero de l'app
     * @return numero de fiche (en texte) → titre ; vide si l'app n'existe plus
     */
    private Map<String, String> titres(Organisation organisation, Long appId) {
        Map<String, String> titres = new LinkedHashMap<>();
        apps.findByIdAndOrganisation(appId, organisation).ifPresent(app -> {
            List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(app);
            for (StudioFiche fiche : fiches.findByAppOrderByIdAsc(app)) {
                titres.put(fiche.getId().toString(), titre(fiche, sesChamps));
            }
        });
        return titres;
    }

    // ========================================================== outils

    /**
     * Un champ de l'app.
     *
     * @param app     l'app
     * @param champId le numero du champ
     * @return le champ
     * @throws Introuvable s'il n'est pas de cette app
     */
    StudioChamp champ(StudioApp app, Long champId) {
        return champs.findByIdAndApp(champId, app).orElseThrow(() -> new Introuvable("Ce champ n'existe pas."));
    }

    /**
     * Une fiche de l'app.
     *
     * @param app     l'app
     * @param ficheId le numero de la fiche
     * @return la fiche
     * @throws Introuvable si elle n'est pas de cette app
     */
    StudioFiche fiche(StudioApp app, Long ficheId) {
        return fiches.findByIdAndApp(ficheId, app).orElseThrow(() -> new Introuvable("Cette fiche n'existe pas."));
    }

    /**
     * La cle d'un champ dans les valeurs d'une fiche : son numero, en texte.
     *
     * @param champ le champ
     * @return par exemple « 12 »
     */
    static String cle(StudioChamp champ) {
        return champ.getId().toString();
    }

    /**
     * Un comparateur de textes en francais, comme un dictionnaire : « Émile »
     * avant « zoé », majuscules ignorees, accents departageant les egalites.
     * On en fabrique un neuf a chaque fois : getInstance rend une copie, que
     * setStrength modifie ; partager un seul objet obligerait a le regler une
     * fois pour toutes sans jamais y toucher ensuite.
     *
     * @return le comparateur de textes
     */
    private static Collator alphabetFrancais() {
        Collator alphabet = Collator.getInstance(Locale.FRENCH);
        alphabet.setStrength(Collator.SECONDARY);
        return alphabet;
    }

    /**
     * Affiche une date enregistree (aaaa-mm-jj) en jj/mm/aaaa. Une date abimee
     * (modifiee hors de l'ERP) s'affiche telle quelle au lieu de faire
     * echouer toute la liste.
     *
     * @param valeur la date enregistree
     * @return la date a afficher
     */
    private static String dateAffichee(String valeur) {
        try {
            return LocalDate.parse(valeur).format(DATE_AFFICHEE);
        } catch (DateTimeParseException dateAbimee) {
            return valeur;
        }
    }

    /**
     * La valeur sur laquelle trier une fiche : le nombre pour un champ nombre,
     * la date pour un champ date, sinon le texte affiche. Une valeur abimee
     * (modifiee hors de l'ERP, illisible) est triee comme du texte.
     *
     * @param premier       le premier champ de l'app
     * @param valeur        la valeur enregistree de ce champ (peut etre null)
     * @param texteAffiche  le texte affiche dans la premiere colonne
     * @return un BigDecimal, une LocalDate ou un texte ; null si la valeur est
     *         vide (rangee a la fin), sauf pour oui/non ou une case vide se lit « Non »
     */
    private static Object cleDeTri(StudioChamp premier, String valeur, String texteAffiche) {
        if (premier.getType() == TypeChamp.OUI_NON) {
            return texteAffiche;
        }
        if (valeur == null || valeur.isEmpty()) {
            return null;
        }
        try {
            if (premier.getType() == TypeChamp.NOMBRE) {
                return new BigDecimal(valeur);
            }
            if (premier.getType() == TypeChamp.DATE) {
                return LocalDate.parse(valeur);
            }
        } catch (NumberFormatException | DateTimeParseException valeurAbimee) {
            return texteAffiche;
        }
        return texteAffiche;
    }

    /**
     * Le « rang » d'une cle de tri : les nombres d'abord, puis les dates,
     * puis les textes, et les vides tout a la fin. Deux cles de rangs
     * differents se comparent par leur rang ; cela garantit un ordre coherent
     * meme si une colonne melange nombres et textes abimes.
     *
     * @param cle la cle de tri (peut etre null)
     * @return 0 nombre, 1 date, 2 texte, 3 vide
     */
    private static int rang(Object cle) {
        if (cle == null) {
            return 3;
        }
        if (cle instanceof BigDecimal) {
            return 0;
        }
        return cle instanceof LocalDate ? 1 : 2;
    }

    /**
     * Compare deux cles de tri : d'abord par rang (nombres, dates, textes,
     * vides), puis, a rang egal, les nombres par leur valeur, les dates dans
     * l'ordre du calendrier et les textes dans l'ordre du dictionnaire.
     *
     * @param a        la premiere cle (peut etre null)
     * @param b        la seconde cle (peut etre null)
     * @param alphabet le comparateur de textes en francais
     * @return negatif si a vient avant b, positif si apres, 0 si egales
     */
    private static int comparer(Object a, Object b, Collator alphabet) {
        int ecart = Integer.compare(rang(a), rang(b));
        if (ecart != 0 || a == null) {
            return ecart;
        }
        if (a instanceof BigDecimal x) {
            return x.compareTo((BigDecimal) b);
        }
        if (a instanceof LocalDate x) {
            return x.compareTo((LocalDate) b);
        }
        return alphabet.compare((String) a, (String) b);
    }

    /**
     * Dit si une des cases contient le texte cherche.
     *
     * @param cellules les cases d'une ligne
     * @param cherche  le texte cherche, en minuscules
     * @return true si au moins une case le contient
     */
    private static boolean contient(List<Cellule> cellules, String cherche) {
        return cellules.stream().anyMatch(c -> c.texte().toLowerCase(Locale.ROOT).contains(cherche));
    }

    /**
     * Lit les valeurs d'une fiche.
     *
     * @param fiche la fiche
     * @return numero de champ → valeur
     */
    Map<String, String> lire(StudioFiche fiche) {
        try {
            return json.readValue(fiche.getValeurs(), new TypeReference<LinkedHashMap<String, String>>() { });
        } catch (JsonProcessingException illisible) {
            throw new IllegalStateException("Valeurs illisibles pour la fiche " + fiche.getId(), illisible);
        }
    }

    /**
     * Ecrit les valeurs d'une fiche en JSON.
     *
     * @param valeurs numero de champ → valeur
     * @return le JSON
     */
    String ecrire(Map<String, String> valeurs) {
        try {
            return json.writeValueAsString(valeurs);
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException("Une table de textes s'ecrit toujours en JSON", impossible);
        }
    }

    /**
     * Un texte sans espaces autour, jamais null.
     *
     * @param valeur le texte (peut etre null)
     * @return le texte nettoye, ou une chaine vide
     */
    private static String texte(String valeur) {
        return valeur == null ? "" : valeur.trim();
    }
}
