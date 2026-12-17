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
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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

    private static final DateTimeFormatter DATE_AFFICHEE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String EMAIL = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
    private static final String TELEPHONE = "^[+0-9 ./()-]{6,25}$";
    /** Nombre de colonnes montrees dans la liste des fiches (les suivantes sont dans la fiche). */
    private static final int COLONNES_DANS_LA_LISTE = 4;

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
     */
    public record ChampSaisi(StudioChamp champ, String valeur, List<Option> options, String erreur) {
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
     */
    public static class SaisieInvalide extends ErreurMetier {

        private final transient List<ChampSaisi> champs;

        /**
         * @param champs le formulaire tel que tape, avec les messages d'erreur
         */
        public SaisieInvalide(List<ChampSaisi> champs) {
            super("La fiche n'est pas enregistrée : corrigez les champs signalés.");
            this.champs = champs;
        }

        /** @return le formulaire a reafficher */
        public List<ChampSaisi> getChamps() {
            return champs;
        }
    }

    private final StudioAppDepot apps;
    private final StudioChampDepot champs;
    private final StudioFicheDepot fiches;
    private final JournalService journal;
    private final ObjectMapper json;

    /**
     * Constructeur appele par Spring.
     *
     * @param apps    les apps du Studio
     * @param champs  leurs champs
     * @param fiches  leurs fiches
     * @param journal pour noter les changements importants (apps et champs)
     * @param json    pour lire et ecrire les valeurs des fiches
     */
    public StudioService(StudioAppDepot apps, StudioChampDepot champs, StudioFicheDepot fiches,
                         JournalService journal, ObjectMapper json) {
        this.apps = apps;
        this.champs = champs;
        this.fiches = fiches;
        this.journal = journal;
        this.json = json;
    }

    // ================================================================ apps

    /**
     * Les apps du Studio d'une organisation.
     *
     * @param organisation l'organisation
     * @return ses apps, par nom
     */
    @Transactional(readOnly = true)
    public List<StudioApp> appsDe(Organisation organisation) {
        return apps.findByOrganisationOrderByNomAsc(organisation);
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
            lien = app(admin, appLieeId).getId();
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
     * @param app        l'app (deja verifiee pour l'organisation)
     * @param recherche  le texte cherche dans toutes les cases (vide : tout)
     * @return la liste prete a afficher, triee par titre
     */
    @Transactional(readOnly = true)
    public Liste liste(StudioApp app, String recherche) {
        List<StudioChamp> tous = champs.findByAppOrderByOrdreAscIdAsc(app);
        List<StudioChamp> colonnes = tous.subList(0, Math.min(COLONNES_DANS_LA_LISTE, tous.size()));
        Map<Long, Map<String, String>> titresLies = titresDesFichesLiees(app.getOrganisation(), colonnes);
        String cherche = texte(recherche).toLowerCase(Locale.ROOT);
        List<StudioFiche> toutes = fiches.findByAppOrderByIdAsc(app);
        List<Ligne> lignes = new ArrayList<>();
        for (StudioFiche fiche : toutes) {
            Map<String, String> valeurs = lire(fiche);
            List<Cellule> cellules = new ArrayList<>();
            for (StudioChamp champ : colonnes) {
                cellules.add(cellule(champ, valeurs.get(cle(champ)), titresLies.get(champ.getId())));
            }
            if (cherche.isEmpty() || contient(cellules, cherche)) {
                lignes.add(new Ligne(fiche.getId(), cellules));
            }
        }
        lignes.sort(Comparator.comparing(
                (Ligne ligne) -> ligne.cellules().isEmpty() ? "" : ligne.cellules().get(0).texte().toLowerCase(Locale.ROOT)));
        return new Liste(colonnes, lignes, toutes.size());
    }

    /**
     * Le formulaire d'une fiche : vide pour une nouvelle fiche, rempli pour
     * une fiche existante.
     *
     * @param app     l'app (deja verifiee pour l'organisation)
     * @param ficheId le numero de la fiche, ou null pour une nouvelle
     * @return un element par champ, avec sa valeur et ses options
     * @throws Introuvable si la fiche n'est pas de cette app
     */
    @Transactional(readOnly = true)
    public List<ChampSaisi> formulaire(StudioApp app, Long ficheId) {
        Map<String, String> valeurs = ficheId == null ? Map.of() : lire(fiche(app, ficheId));
        List<ChampSaisi> formulaire = new ArrayList<>();
        for (StudioChamp champ : champs.findByAppOrderByOrdreAscIdAsc(app)) {
            formulaire.add(new ChampSaisi(champ, valeurs.get(cle(champ)), options(app.getOrganisation(), champ), null));
        }
        return formulaire;
    }

    /**
     * Enregistre une fiche (nouvelle ou modifiee) apres avoir verifie chaque valeur.
     *
     * @param moi     le membre connecte (tout membre peut le faire)
     * @param app     l'app (deja verifiee pour l'organisation)
     * @param ficheId le numero de la fiche a modifier, ou null pour en creer une
     * @param saisie  ce que le formulaire a envoye : « c12 » → valeur du champ 12
     * @return le numero de la fiche enregistree
     * @throws SaisieInvalide si une valeur ne respecte pas les regles de son champ
     * @throws Introuvable    si la fiche n'est pas de cette app
     */
    @Transactional
    public Long enregistrer(Membre moi, StudioApp app, Long ficheId, Map<String, String> saisie) {
        StudioFiche existante = ficheId == null ? null : fiche(app, ficheId);
        // On part des valeurs existantes : celles d'un champ supprime restent en place.
        Map<String, String> valeurs = existante == null ? new LinkedHashMap<>() : new LinkedHashMap<>(lire(existante));
        List<ChampSaisi> formulaire = new ArrayList<>();
        boolean erreur = false;
        for (StudioChamp champ : champs.findByAppOrderByOrdreAscIdAsc(app)) {
            String tape = saisie.get("c" + champ.getId());
            String message = null;
            try {
                String propre = verifier(app.getOrganisation(), champ, tape);
                if (propre == null) {
                    valeurs.remove(cle(champ));
                } else {
                    valeurs.put(cle(champ), propre);
                }
            } catch (ErreurMetier refus) {
                message = refus.getMessage();
                erreur = true;
            }
            formulaire.add(new ChampSaisi(champ, tape, options(app.getOrganisation(), champ), message));
        }
        if (erreur) {
            throw new SaisieInvalide(formulaire);
        }
        String enJson = ecrire(valeurs);
        if (enJson.length() > 20000) {
            throw new ErreurMetier("Cette fiche est trop longue : raccourcissez les textes.");
        }
        String auteur = moi.getUtilisateur().getEmail();
        if (existante == null) {
            return fiches.save(new StudioFiche(app, enJson, auteur)).getId();
        }
        existante.modifier(enJson, auteur);
        return existante.getId();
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
     * @throws ErreurMetier si ce n'est pas un nombre
     */
    private static String nombre(String valeur) {
        try {
            return new BigDecimal(valeur.replace(" ", "").replace(',', '.')).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException pasUnNombre) {
            throw new ErreurMetier("Ce n'est pas un nombre (exemple : 12,5).");
        }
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
     * @throws ErreurMetier si la fiche n'existe pas ou si l'app liee a ete supprimee
     */
    private String lien(Organisation organisation, StudioChamp champ, String valeur) {
        if (champ.getAppLiee() == null) {
            throw new ErreurMetier("L'app liée à ce champ a été supprimée.");
        }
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
            case DATE -> new Cellule(LocalDate.parse(valeur).format(DATE_AFFICHEE), null);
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
    private List<Option> options(Organisation organisation, StudioChamp champ) {
        if (champ.getType() == TypeChamp.CHOIX) {
            return champ.listeDesChoix().stream().map(c -> new Option(c, c)).toList();
        }
        if (champ.getType() == TypeChamp.LIEN && champ.getAppLiee() != null) {
            return titres(organisation, champ.getAppLiee()).entrySet().stream()
                    .map(e -> new Option(e.getKey(), e.getValue()))
                    .sorted(Comparator.comparing(o -> o.libelle().toLowerCase(Locale.ROOT)))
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
    private Map<Long, Map<String, String>> titresDesFichesLiees(Organisation organisation, List<StudioChamp> colonnes) {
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
    private StudioChamp champ(StudioApp app, Long champId) {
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
    private StudioFiche fiche(StudioApp app, Long ficheId) {
        return fiches.findByIdAndApp(ficheId, app).orElseThrow(() -> new Introuvable("Cette fiche n'existe pas."));
    }

    /**
     * La cle d'un champ dans les valeurs d'une fiche : son numero, en texte.
     *
     * @param champ le champ
     * @return par exemple « 12 »
     */
    private static String cle(StudioChamp champ) {
        return champ.getId().toString();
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
    private Map<String, String> lire(StudioFiche fiche) {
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
    private String ecrire(Map<String, String> valeurs) {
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
