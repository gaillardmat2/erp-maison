package fr.erpmaison.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.SitePage;
import fr.erpmaison.domaine.TypeBloc;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Le contenu des pages d'un site : une suite de blocs (titre, texte, image...).
 *
 * <p>Les blocs d'une page sont ranges ensemble, en JSON, dans la colonne
 * {@code blocs} de la page : une liste d'objets dont la cle « type » donne la
 * sorte de bloc ({@link TypeBloc}) et les autres cles ses cases :</p>
 * <pre>[{"type":"TITRE","texte":"Bienvenue"},{"type":"BOUTON","texte":"Essai","lien":"contact"}]</pre>
 *
 * <p>Chaque case est verifiee selon sa sorte ({@link TypeBloc.Sorte}) avant
 * d'etre enregistree. Les droits (qui modifie le site) sont verifies par
 * {@link SiteService#page}.</p>
 */
@Service
public class BlocsService {

    /** Les blocs de la page d'accueil d'un site tout neuf. */
    static final String ACCUEIL_DE_DEPART = "[{\"type\":\"TITRE\",\"texte\":\"Bienvenue !\"},"
            + "{\"type\":\"TEXTE\",\"texte\":\"Présentez ici votre club : ce que vous pratiquez, pour qui, "
            + "et comment venir essayer.\"}]";
    /** Le nombre de blocs permis sur une page. */
    static final int BLOCS_PAR_PAGE = 40;

    private static final String EMAIL = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
    private static final String TELEPHONE = "^[+0-9 ./()-]{6,25}$";

    private final SiteService sites;
    private final AccesStudioService acces;
    private final ObjectMapper json;

    /**
     * Un bloc d'une page.
     *
     * @param type    sa sorte
     * @param valeurs ses cases remplies (nom de la case → valeur) ; une case
     *                vide n'y est pas
     */
    public record Bloc(TypeBloc type, Map<String, String> valeurs) {

        /**
         * La valeur d'une case.
         *
         * @param nom le nom de la case (« texte »)
         * @return sa valeur, ou une chaine vide si elle n'est pas remplie
         */
        public String valeur(String nom) {
            return valeurs.getOrDefault(nom, "");
        }

        /** @return true si toutes les cases obligatoires sont remplies */
        public boolean complet() {
            return type.getCases().stream().noneMatch(c -> c.obligatoire() && valeur(c.nom()).isEmpty());
        }
    }

    /**
     * Ce qu'un bloc peut designer dans le site : sert a verifier les cases
     * « image », « lien » et « app ».
     *
     * @param images       les numeros des images du site
     * @param chemins      les fins d'adresse des pages du site
     * @param apps         les numeros des apps du Studio que la personne peut voir
     *                     (bloc « liste »)
     * @param appsModifiables celles ou elle peut ajouter des fiches (bloc
     *                     « formulaire » : elle ne peut pas ouvrir au public plus
     *                     qu'elle ne peut faire elle-meme)
     */
    public record Contexte(Set<Long> images, Set<String> chemins, Set<Long> apps, Set<Long> appsModifiables) {
    }

    /**
     * Refus d'enregistrer un bloc : l'editeur reaffiche ce bloc avec ce qui a
     * ete tape et un message sous chaque case fautive.
     */
    public static class BlocInvalide extends ErreurMetier {

        private final int index;
        private final transient Map<String, String> saisie;
        private final transient Map<String, String> erreurs;

        /**
         * Cree le refus.
         *
         * @param index   la place du bloc dans la page
         * @param saisie  ce qui a ete tape (nom de la case → valeur)
         * @param erreurs nom de la case → message d'erreur
         */
        public BlocInvalide(int index, Map<String, String> saisie, Map<String, String> erreurs) {
            super("Le bloc n'est pas enregistré : corrigez les cases signalées.");
            this.index = index;
            this.saisie = saisie;
            this.erreurs = erreurs;
        }

        /** @return la place du bloc dans la page */
        public int getIndex() {
            return index;
        }

        /** @return ce qui a ete tape */
        public Map<String, String> getSaisie() {
            return saisie;
        }

        /** @return nom de la case → message d'erreur */
        public Map<String, String> getErreurs() {
            return erreurs;
        }
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param sites les regles du site (droits, pages, images)
     * @param acces pour savoir quelles apps du Studio la personne peut choisir
     * @param json  pour lire et ecrire les blocs
     */
    public BlocsService(SiteService sites, AccesStudioService acces, ObjectMapper json) {
        this.sites = sites;
        this.acces = acces;
        this.json = json;
    }

    // ============================================================ lecture

    /**
     * Les blocs d'une page.
     *
     * @param page la page
     * @return ses blocs, dans l'ordre ; un bloc d'une sorte inconnue est ignore
     */
    public List<Bloc> blocs(SitePage page) {
        List<Map<String, String>> brut;
        try {
            brut = json.readValue(page.getBlocs(), new TypeReference<List<Map<String, String>>>() { });
        } catch (JsonProcessingException illisible) {
            throw new IllegalStateException("Blocs illisibles pour la page " + page.getId(), illisible);
        }
        List<Bloc> blocs = new ArrayList<>();
        for (Map<String, String> objet : brut) {
            Map<String, String> valeurs = new LinkedHashMap<>(objet);
            String type = valeurs.remove("type");
            try {
                blocs.add(new Bloc(TypeBloc.valueOf(type), valeurs));
            } catch (IllegalArgumentException | NullPointerException sorteInconnue) {
                // Une sorte retiree du code : le bloc est simplement ignore.
            }
        }
        return blocs;
    }

    /**
     * Ce que les blocs d'une page de ce site peuvent designer, pour la
     * personne qui les modifie.
     *
     * @param moi  le membre connecte
     * @param page la page
     * @return les images, pages et apps autorisees
     */
    @Transactional(readOnly = true)
    public Contexte contexte(Membre moi, SitePage page) {
        Set<String> chemins = sites.pagesDe(page.getSite()).stream().map(SitePage::getChemin)
                .collect(Collectors.toSet());
        Set<Long> visibles = new HashSet<>();
        Set<Long> modifiables = new HashSet<>();
        for (AccesStudioService.AppVisible visible : acces.visibles(moi)) {
            visibles.add(visible.app().getId());
            if (visible.niveau().peutModifier()) {
                modifiables.add(visible.app().getId());
            }
        }
        return new Contexte(sites.numerosImages(page.getSite()), chemins, visibles, modifiables);
    }

    // ======================================================= modification

    /**
     * Ajoute un bloc vide a la fin d'une page.
     *
     * @param moi    le membre connecte
     * @param pageId le numero de la page
     * @param type   la sorte de bloc
     * @return la place du nouveau bloc dans la page
     * @throws fr.erpmaison.erreur.AccesRefuse si la personne ne peut pas modifier le site
     * @throws Introuvable  si la page n'est pas de son site
     * @throws ErreurMetier si la page a deja trop de blocs
     */
    @Transactional
    public int ajouter(Membre moi, Long pageId, TypeBloc type) {
        SitePage page = sites.page(moi, pageId);
        List<Bloc> blocs = blocs(page);
        if (blocs.size() >= BLOCS_PAR_PAGE) {
            throw new ErreurMetier("Une page a " + BLOCS_PAR_PAGE + " blocs au plus.");
        }
        blocs.add(new Bloc(type, new LinkedHashMap<>()));
        ecrire(page, blocs);
        return blocs.size() - 1;
    }

    /**
     * Enregistre les cases d'un bloc, apres les avoir verifiees.
     *
     * @param moi    le membre connecte
     * @param pageId le numero de la page
     * @param index  la place du bloc dans la page
     * @param saisie ce que le formulaire du bloc a envoye (nom de la case → valeur)
     * @throws fr.erpmaison.erreur.AccesRefuse si la personne ne peut pas modifier le site
     * @throws Introuvable  si la page ou le bloc n'existe pas
     * @throws BlocInvalide si une case ne respecte pas sa regle
     */
    @Transactional
    public void modifier(Membre moi, Long pageId, int index, Map<String, String> saisie) {
        SitePage page = sites.page(moi, pageId);
        List<Bloc> blocs = blocs(page);
        Bloc ancien = bloc(blocs, index);
        Contexte contexte = contexte(moi, page);
        Map<String, String> valeurs = new LinkedHashMap<>();
        Map<String, String> erreurs = new HashMap<>();
        Map<String, String> tape = new HashMap<>();
        for (TypeBloc.Case c : ancien.type().getCases()) {
            String brut = saisie.get(c.nom());
            tape.put(c.nom(), brut == null ? "" : brut);
            try {
                String propre = verifier(ancien.type(), c, brut, contexte);
                if (!propre.isEmpty()) {
                    valeurs.put(c.nom(), propre);
                }
            } catch (ErreurMetier refus) {
                erreurs.put(c.nom(), refus.getMessage());
            }
        }
        if (!erreurs.isEmpty()) {
            throw new BlocInvalide(index, tape, erreurs);
        }
        blocs.set(index, new Bloc(ancien.type(), valeurs));
        ecrire(page, blocs);
    }

    /**
     * Fait monter un bloc d'une place.
     *
     * @param moi    le membre connecte
     * @param pageId le numero de la page
     * @param index  la place du bloc
     * @throws fr.erpmaison.erreur.AccesRefuse si la personne ne peut pas modifier le site
     * @throws Introuvable si la page ou le bloc n'existe pas
     */
    @Transactional
    public void monter(Membre moi, Long pageId, int index) {
        SitePage page = sites.page(moi, pageId);
        List<Bloc> blocs = blocs(page);
        Bloc bloc = bloc(blocs, index);
        if (index > 0) {
            blocs.remove(index);
            blocs.add(index - 1, bloc);
            ecrire(page, blocs);
        }
    }

    /**
     * Supprime un bloc.
     *
     * @param moi    le membre connecte
     * @param pageId le numero de la page
     * @param index  la place du bloc
     * @throws fr.erpmaison.erreur.AccesRefuse si la personne ne peut pas modifier le site
     * @throws Introuvable si la page ou le bloc n'existe pas
     */
    @Transactional
    public void supprimer(Membre moi, Long pageId, int index) {
        SitePage page = sites.page(moi, pageId);
        List<Bloc> blocs = blocs(page);
        bloc(blocs, index);
        blocs.remove(index);
        ecrire(page, blocs);
    }

    // ======================================================== verification

    /**
     * Verifie une case selon sa sorte.
     *
     * @param type     la sorte du bloc (pour une case « app » : liste ou formulaire)
     * @param c        la case
     * @param brut     ce qui a ete tape (peut etre null)
     * @param contexte ce que le bloc peut designer dans le site
     * @return la valeur a enregistrer ; vide si la case est vide (et facultative)
     * @throws ErreurMetier si la valeur ne convient pas, ou si la case est
     *                      obligatoire et vide
     */
    String verifier(TypeBloc type, TypeBloc.Case c, String brut, Contexte contexte) {
        String valeur = brut == null ? "" : brut.trim();
        if (c.sorte() == TypeBloc.Sorte.CASE) {
            return "true".equals(valeur) ? "true" : "";
        }
        if (valeur.isEmpty()) {
            if (c.obligatoire()) {
                throw new ErreurMetier("Cette case est obligatoire.");
            }
            return "";
        }
        return switch (c.sorte()) {
            case LIGNE -> limite(valeur, 200);
            case ZONE -> limite(valeur, 4000);
            case TELEPHONE -> {
                if (!valeur.matches(TELEPHONE)) {
                    throw new ErreurMetier("Numéro de téléphone invalide.");
                }
                yield valeur;
            }
            case EMAIL -> {
                if (valeur.length() > 160 || !valeur.matches(EMAIL)) {
                    throw new ErreurMetier("Adresse e-mail invalide.");
                }
                yield valeur;
            }
            case IMAGE -> numeroParmi(valeur, contexte.images(), "Choisissez une image de la galerie.");
            case APP -> type == TypeBloc.FORMULAIRE
                    ? numeroParmi(valeur, contexte.appsModifiables(),
                            "Choisissez une app du Studio dont vous pouvez ajouter les fiches.")
                    : numeroParmi(valeur, contexte.apps(), "Choisissez une app du Studio de la liste.");
            case NOMBRE -> {
                try {
                    int nombre = Integer.parseInt(valeur);
                    if (nombre < 1 || nombre > 50) {
                        throw new ErreurMetier("Un nombre de 1 à 50.");
                    }
                    yield Integer.toString(nombre);
                } catch (NumberFormatException pasUnNombre) {
                    throw new ErreurMetier("Un nombre de 1 à 50.");
                }
            }
            case LIEN -> lien(valeur, contexte.chemins());
            case CASE -> valeur; // deja traite plus haut ; present pour que le compilateur voie tous les cas
        };
    }

    /**
     * Verifie la destination d'un bouton : une page du site (« contact »,
     * « /contact ») ou une adresse qui commence par https://, http://, mailto:
     * ou tel:. Tout le reste est refuse, notamment « javascript: », qui
     * executerait du code chez le visiteur.
     *
     * @param valeur  ce qui a ete tape
     * @param chemins les fins d'adresse des pages du site
     * @return la fin d'adresse de la page, ou l'adresse complete
     * @throws ErreurMetier si ce n'est ni une page du site ni une adresse permise
     */
    private static String lien(String valeur, Set<String> chemins) {
        String page = valeur.startsWith("/") ? valeur.substring(1) : valeur;
        if (chemins.contains(page)) {
            return page;
        }
        String minuscules = valeur.toLowerCase(java.util.Locale.ROOT);
        boolean permise = minuscules.startsWith("https://") || minuscules.startsWith("http://")
                || minuscules.startsWith("mailto:") || minuscules.startsWith("tel:");
        if (!permise || valeur.length() > 300 || valeur.contains(" ")) {
            throw new ErreurMetier("Indiquez une page du site (" + String.join(", ", chemins)
                    + ") ou une adresse qui commence par https://");
        }
        return valeur;
    }

    /**
     * Verifie qu'une valeur est un numero qui fait partie d'une liste permise.
     *
     * @param valeur  ce qui a ete choisi
     * @param permis  les numeros permis
     * @param message le message si ce n'est pas le cas
     * @return le numero, en texte
     * @throws ErreurMetier si ce n'est pas un numero permis
     */
    private static String numeroParmi(String valeur, Set<Long> permis, String message) {
        try {
            Long numero = Long.valueOf(valeur);
            if (permis.contains(numero)) {
                return numero.toString();
            }
        } catch (NumberFormatException pasUnNumero) {
            // meme message ci-dessous
        }
        throw new ErreurMetier(message);
    }

    /**
     * Verifie la longueur d'un texte.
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

    // ============================================================= outils

    /**
     * Un bloc de la liste, par sa place.
     *
     * @param blocs les blocs de la page
     * @param index la place demandee
     * @return le bloc
     * @throws Introuvable si cette place n'existe pas (page modifiee entre-temps)
     */
    private static Bloc bloc(List<Bloc> blocs, int index) {
        if (index < 0 || index >= blocs.size()) {
            throw new Introuvable("Ce bloc n'existe plus : la page a peut-être été modifiée entre-temps.");
        }
        return blocs.get(index);
    }

    /**
     * Ecrit les blocs dans la page, en JSON.
     *
     * @param page  la page
     * @param blocs ses blocs
     * @throws ErreurMetier si la page devient trop longue
     */
    private void ecrire(SitePage page, List<Bloc> blocs) {
        List<Map<String, String>> brut = new ArrayList<>();
        for (Bloc bloc : blocs) {
            Map<String, String> objet = new LinkedHashMap<>();
            objet.put("type", bloc.type().name());
            objet.putAll(bloc.valeurs());
            brut.add(objet);
        }
        String enJson;
        try {
            enJson = json.writeValueAsString(brut);
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException("Blocs impossibles a ecrire", impossible);
        }
        if (enJson.length() > 60000) {
            throw new ErreurMetier("Cette page est trop longue : partagez son contenu en deux pages.");
        }
        page.setBlocs(enJson);
    }
}
