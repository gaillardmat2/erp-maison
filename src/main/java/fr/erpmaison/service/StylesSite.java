package fr.erpmaison.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Les reglages de style de l'editeur visuel du site (sections, blocs, theme) :
 * quelles valeurs sont permises, et comment elles deviennent du CSS.
 *
 * <p>Securite : un editeur ne tape jamais de CSS. Il choisit dans des listes
 * (« fondu », « ombre douce »...) ou donne des nombres et des couleurs, que
 * l'on verifie un par un ; tout ce qui n'est pas reconnu est simplement
 * ignore. Le CSS est ensuite fabrique ICI, a partir de ces valeurs sures :
 * impossible d'y glisser autre chose.</p>
 *
 * <p>Le meme travail est fait dans le navigateur par
 * <code>static/js/site-styles.js</code> (pour l'aperçu en direct de l'editeur) :
 * les deux doivent rester d'accord. Les classes CSS sont dans
 * <code>static/css/site.css</code>.</p>
 */
public final class StylesSite {

    /** Une couleur : « # » suivi de 6 chiffres hexadecimaux. */
    private static final Pattern COULEUR = Pattern.compile("#[0-9a-fA-F]{6}");

    /**
     * Le CSS d'une section ou d'un bloc : des classes et des variables CSS.
     *
     * @param classes les classes a ajouter (« anim anim-fondu ombre-douce »)
     * @param css     les variables CSS, pour l'attribut style (« --pad:24px;--rayon:12px; »)
     */
    public record Css(String classes, String css) {
    }

    /** Une regle : la cle d'un reglage, et ce qui est permis pour sa valeur. */
    private record Regle(String cle, Predicate<String> permise) {
    }

    // Les listes de valeurs permises, partagees par les sections et les blocs.
    private static final Set<String> FONDS = Set.of("aucun", "couleur", "degrade", "image");
    private static final Set<String> ANIMATIONS = Set.of("aucune", "fondu", "monte", "gauche", "droite", "zoom",
            "rebond", "flou");

    /** Les reglages permis pour un bloc. */
    private static final List<Regle> REGLES_BLOC = List.of(
            new Regle("align", parmi("gauche", "centre", "droite")),
            new Regle("taille", parmi("s", "m", "l", "xl", "xxl")),
            new Regle("police", parmi("texte", "titre", "serif", "manuscrite", "impact")),
            new Regle("gras", parmi("normal", "gras")),
            new Regle("couleurTexte", StylesSite::estCouleur),
            new Regle("fond", FONDS::contains),
            new Regle("fondCouleur", StylesSite::estCouleur),
            new Regle("fondCouleur2", StylesSite::estCouleur),
            new Regle("angle", entre(0, 360)),
            new Regle("fondImage", entre(1, Integer.MAX_VALUE)),
            new Regle("voile", entre(0, 80)),
            new Regle("marge", entre(0, 120)),
            new Regle("rayon", entre(0, 60)),
            new Regle("ombre", parmi("aucune", "douce", "forte", "lueur")),
            new Regle("bordure", entre(0, 8)),
            new Regle("bordureCouleur", StylesSite::estCouleur),
            new Regle("largeur", entre(20, 100)),
            new Regle("hauteur", entre(0, 1200)),
            new Regle("animation", ANIMATIONS::contains),
            new Regle("delai", entre(0, 3000)),
            new Regle("duree", entre(200, 3000)),
            new Regle("survol", parmi("aucun", "souleve", "zoom", "lueur")),
            new Regle("verre", parmi("non", "oui")));

    /** Les reglages permis pour une section. */
    private static final List<Regle> REGLES_SECTION = List.of(
            new Regle("fond", FONDS::contains),
            new Regle("fondCouleur", StylesSite::estCouleur),
            new Regle("fondCouleur2", StylesSite::estCouleur),
            new Regle("angle", entre(0, 360)),
            new Regle("fondImage", entre(1, Integer.MAX_VALUE)),
            new Regle("voile", entre(0, 80)),
            new Regle("fixe", parmi("non", "oui")),
            new Regle("marge", entre(0, 240)),
            new Regle("ecart", entre(0, 96)),
            new Regle("largeur", parmi("etroite", "normale", "large", "pleine")),
            new Regle("hauteur", parmi("auto", "moyenne", "grande", "ecran")),
            new Regle("alignVertical", parmi("haut", "centre", "bas")),
            new Regle("couleurTexte", StylesSite::estCouleur),
            new Regle("animation", ANIMATIONS::contains),
            new Regle("delai", entre(0, 3000)));

    /** Les polices proposees, par nom → nom de la famille chez Bunny Fonts (sans suivi des visiteurs). */
    public static final Map<String, String> POLICES = polices();

    /**
     * Les themes prets a l'emploi : nom → reglages. La personne peut ensuite
     * changer chaque couleur et chaque police.
     */
    public static final Map<String, Map<String, String>> THEMES = themes();

    private StylesSite() {
    }

    // ======================================================== verification

    /**
     * Garde seulement les reglages permis d'un bloc.
     *
     * @param style  les reglages envoyes par l'editeur (peut etre null)
     * @param images les numeros des images du site (une image de fond doit en faire partie)
     * @return les reglages propres (les valeurs inconnues sont retirees)
     */
    public static Map<String, String> verifierBloc(Map<String, String> style, Set<Long> images) {
        return verifier(style, REGLES_BLOC, images);
    }

    /**
     * Garde seulement les reglages permis d'une section.
     *
     * @param style  les reglages envoyes par l'editeur (peut etre null)
     * @param images les numeros des images du site
     * @return les reglages propres
     */
    public static Map<String, String> verifierSection(Map<String, String> style, Set<Long> images) {
        return verifier(style, REGLES_SECTION, images);
    }

    /**
     * Garde seulement les reglages permis du theme du site, en completant avec
     * le theme de depart pour ce qui manque.
     *
     * @param theme   les reglages envoyes (peut etre null)
     * @param couleur la couleur du site, utilisee si aucun theme n'est choisi
     * @return le theme complet et propre
     */
    public static Map<String, String> verifierTheme(Map<String, String> theme, String couleur) {
        Map<String, String> propre = new LinkedHashMap<>(themeParDefaut(couleur));
        Map<String, String> donne = theme == null ? Map.of() : theme;
        String modele = donne.get("modele");
        if (modele != null && THEMES.containsKey(modele)) {
            propre.putAll(THEMES.get(modele));
            propre.put("modele", modele);
        }
        for (String cle : List.of("primaire", "secondaire", "fond", "surface", "texte")) {
            if (estCouleur(donne.get(cle))) {
                propre.put(cle, donne.get(cle).trim().toLowerCase(Locale.ROOT));
            }
        }
        for (String cle : List.of("policeTitre", "policeTexte")) {
            if (POLICES.containsKey(donne.get(cle))) {
                propre.put(cle, donne.get(cle));
            }
        }
        if (entre(0, 32).test(donne.get("arrondi"))) {
            propre.put("arrondi", Integer.toString(Integer.parseInt(donne.get("arrondi").trim())));
        }
        if (parmi("plein", "contour", "pilule").test(donne.get("bouton"))) {
            propre.put("bouton", donne.get("bouton"));
        }
        return propre;
    }

    /**
     * Applique des regles a des reglages.
     *
     * @param style  les reglages envoyes
     * @param regles les regles permises
     * @param images les numeros des images du site
     * @return les reglages qui passent les regles, dans l'ordre des regles
     */
    private static Map<String, String> verifier(Map<String, String> style, List<Regle> regles, Set<Long> images) {
        Map<String, String> propre = new LinkedHashMap<>();
        if (style == null) {
            return propre;
        }
        for (Regle regle : regles) {
            String valeur = style.get(regle.cle());
            if (valeur == null || !regle.permise().test(valeur.trim())) {
                continue;
            }
            String nette = valeur.trim();
            if (regle.cle().equals("fondImage") && !images.contains(Long.valueOf(nette))) {
                continue; // une image qui n'est pas (ou plus) dans la galerie du site
            }
            propre.put(regle.cle(), nette);
        }
        return propre;
    }

    /**
     * Une regle « une valeur de cette liste ».
     *
     * @param valeurs les valeurs permises
     * @return la regle
     */
    private static Predicate<String> parmi(String... valeurs) {
        Set<String> permises = Set.of(valeurs);
        return valeur -> valeur != null && permises.contains(valeur);
    }

    /**
     * Une regle « un nombre entier entre min et max ».
     *
     * @param min le plus petit nombre permis
     * @param max le plus grand nombre permis
     * @return la regle
     */
    private static Predicate<String> entre(int min, int max) {
        return valeur -> {
            if (valeur == null || !valeur.trim().matches("\\d{1,10}")) {
                return false;
            }
            long nombre = Long.parseLong(valeur.trim());
            return nombre >= min && nombre <= max;
        };
    }

    /**
     * Dit si un texte est une couleur « #rrggbb ».
     *
     * @param valeur le texte
     * @return true si c'est une couleur
     */
    static boolean estCouleur(String valeur) {
        return valeur != null && COULEUR.matcher(valeur.trim()).matches();
    }

    // ============================================================ rendu CSS

    /**
     * Le CSS d'un bloc, a partir de ses reglages deja verifies.
     *
     * @param style   les reglages du bloc
     * @param adresse le debut des adresses du site (« /s/club »), pour les images de fond
     * @return ses classes et ses variables CSS
     */
    public static Css cssBloc(Map<String, String> style, String adresse) {
        Set<String> classes = new LinkedHashSet<>();
        StringBuilder css = new StringBuilder();
        Map<String, String> s = style == null ? Map.of() : style;
        ajouterClasse(classes, s, "align", "align-");
        ajouterClasse(classes, s, "taille", "taille-");
        ajouterClasse(classes, s, "police", "police-");
        if ("gras".equals(s.get("gras"))) {
            classes.add("gras");
        }
        ajouterClasse(classes, s, "ombre", "ombre-");
        ajouterClasse(classes, s, "survol", "survol-");
        if ("oui".equals(s.get("verre"))) {
            classes.add("verre");
        }
        fond(s, adresse, classes, css);
        variable(css, "--texte-bloc", s.get("couleurTexte"));
        pixels(css, "--pad", s.get("marge"));
        pixels(css, "--rayon", s.get("rayon"));
        if (s.containsKey("bordure") && !"0".equals(s.get("bordure"))) {
            css.append("--bord:").append(s.get("bordure")).append("px solid ")
                    .append(s.getOrDefault("bordureCouleur", "#d0d4e4")).append(';');
        }
        if (s.containsKey("largeur")) {
            css.append("--lmax:").append(s.get("largeur")).append("%;");
        }
        pixels(css, "--hmin", s.get("hauteur"));
        animation(s, classes, css);
        return new Css(String.join(" ", classes), css.toString());
    }

    /**
     * Le CSS d'une section, a partir de ses reglages deja verifies.
     *
     * @param style   les reglages de la section
     * @param adresse le debut des adresses du site, pour les images de fond
     * @return ses classes et ses variables CSS
     */
    public static Css cssSection(Map<String, String> style, String adresse) {
        Set<String> classes = new LinkedHashSet<>();
        StringBuilder css = new StringBuilder();
        Map<String, String> s = style == null ? Map.of() : style;
        classes.add("largeur-" + s.getOrDefault("largeur", "normale"));
        ajouterClasse(classes, s, "hauteur", "hauteur-");
        ajouterClasse(classes, s, "alignVertical", "vertical-");
        if ("oui".equals(s.get("fixe"))) {
            classes.add("fond-fixe");
        }
        fond(s, adresse, classes, css);
        variable(css, "--texte-section", s.get("couleurTexte"));
        pixels(css, "--marge-section", s.get("marge"));
        pixels(css, "--ecart", s.get("ecart"));
        animation(s, classes, css);
        return new Css(String.join(" ", classes), css.toString());
    }

    /**
     * Le fond : une couleur, un degrade, ou une image avec un voile sombre
     * (pour que le texte reste lisible par-dessus).
     *
     * @param s       les reglages
     * @param adresse le debut des adresses du site
     * @param classes les classes (on y ajoute « avec-fond »)
     * @param css     les variables CSS (on y ajoute --fond-bloc)
     */
    private static void fond(Map<String, String> s, String adresse, Set<String> classes, StringBuilder css) {
        String fond = s.getOrDefault("fond", "aucun");
        String c1 = s.getOrDefault("fondCouleur", "#6c47ff");
        String c2 = s.getOrDefault("fondCouleur2", "#db2777");
        String valeur = switch (fond) {
            case "couleur" -> c1;
            case "degrade" -> "linear-gradient(" + s.getOrDefault("angle", "135") + "deg," + c1 + "," + c2 + ")";
            case "image" -> {
                if (!s.containsKey("fondImage")) {
                    yield null;
                }
                double voile = Integer.parseInt(s.getOrDefault("voile", "35")) / 100.0;
                yield "linear-gradient(rgba(0,0,0," + voile + "),rgba(0,0,0," + voile + ")),url('" + adresse
                        + "/images/" + s.get("fondImage") + "') center/cover no-repeat";
            }
            default -> null;
        };
        if (valeur != null) {
            classes.add("avec-fond");
            if ("image".equals(fond)) {
                classes.add("fond-image"); // texte clair par defaut sur une photo
            }
            css.append("--fond-bloc:").append(valeur).append(';');
        }
    }

    /**
     * L'animation d'apparition (jouee quand l'element arrive a l'ecran).
     *
     * @param s       les reglages
     * @param classes les classes (on y ajoute « anim anim-fondu »)
     * @param css     les variables CSS (delai et duree)
     */
    private static void animation(Map<String, String> s, Set<String> classes, StringBuilder css) {
        String animation = s.getOrDefault("animation", "aucune");
        if (!"aucune".equals(animation)) {
            classes.add("anim");
            classes.add("anim-" + animation);
            if (s.containsKey("delai")) {
                css.append("--delai:").append(s.get("delai")).append("ms;");
            }
            if (s.containsKey("duree")) {
                css.append("--duree:").append(s.get("duree")).append("ms;");
            }
        }
    }

    /**
     * Ajoute une classe « prefixe + valeur » si le reglage est donne.
     *
     * @param classes les classes
     * @param s       les reglages
     * @param cle     le reglage (« align »)
     * @param prefixe le debut de la classe (« align- »)
     */
    private static void ajouterClasse(Set<String> classes, Map<String, String> s, String cle, String prefixe) {
        if (s.containsKey(cle)) {
            classes.add(prefixe + s.get(cle));
        }
    }

    /**
     * Ajoute une variable CSS si la valeur est donnee.
     *
     * @param css    les variables CSS
     * @param nom    le nom de la variable (« --texte-bloc »)
     * @param valeur la valeur, ou null
     */
    private static void variable(StringBuilder css, String nom, String valeur) {
        if (valeur != null) {
            css.append(nom).append(':').append(valeur).append(';');
        }
    }

    /**
     * Ajoute une variable CSS en pixels si le nombre est donne.
     *
     * @param css    les variables CSS
     * @param nom    le nom de la variable
     * @param valeur le nombre, ou null
     */
    private static void pixels(StringBuilder css, String nom, String valeur) {
        if (valeur != null) {
            css.append(nom).append(':').append(valeur).append("px;");
        }
    }

    // ================================================================ theme

    /**
     * Les variables CSS du theme, posees sur la page entiere.
     *
     * @param theme le theme (deja verifie par {@link #verifierTheme})
     * @return les variables CSS (« --couleur:#6c47ff;--police:'Inter',sans-serif;... »)
     */
    public static String cssTheme(Map<String, String> theme) {
        return "--couleur:" + theme.get("primaire") + ";--couleur2:" + theme.get("secondaire")
                + ";--fond:" + theme.get("fond") + ";--surface:" + theme.get("surface")
                + ";--texte:" + theme.get("texte") + ";--rayon-theme:" + theme.get("arrondi") + "px"
                + ";--police:" + famille(theme.get("policeTexte")) + ";--police-titre:" + famille(theme.get("policeTitre"))
                + ";";
    }

    /**
     * La classe du style des boutons du theme.
     *
     * @param theme le theme
     * @return « boutons-plein », « boutons-contour » ou « boutons-pilule »
     */
    public static String classeTheme(Map<String, String> theme) {
        return "boutons-" + theme.get("bouton");
    }

    /**
     * L'adresse de la feuille des polices du theme chez Bunny Fonts (un service
     * europeen qui ne suit pas les visiteurs), plus les polices « serif »,
     * « manuscrite » et « impact » si la page s'en sert.
     *
     * @param theme      le theme
     * @param pageEntiere true pour charger toutes les polices proposees (l'editeur)
     * @return l'adresse de la feuille de style des polices
     */
    public static String adressePolices(Map<String, String> theme, boolean pageEntiere) {
        Set<String> noms = new LinkedHashSet<>();
        noms.add(theme.get("policeTitre"));
        noms.add(theme.get("policeTexte"));
        noms.addAll(List.of("Lora", "Caveat", "Bebas Neue"));
        if (pageEntiere) {
            noms.addAll(POLICES.keySet());
        }
        List<String> familles = new ArrayList<>();
        for (String nom : noms) {
            familles.add(nom.toLowerCase(Locale.ROOT).replace(' ', '-') + ":400,600,800");
        }
        return "https://fonts.bunny.net/css?family=" + String.join("|", familles) + "&display=swap";
    }

    /**
     * Le nom CSS d'une police, avec une police de secours du systeme.
     *
     * @param nom le nom de la police (« Poppins »)
     * @return la famille CSS (« 'Poppins',system-ui,sans-serif »)
     */
    private static String famille(String nom) {
        String secours = POLICES.getOrDefault(nom, "sans-serif");
        return "'" + nom + "'," + ("serif".equals(secours) ? "Georgia,serif" : "system-ui,sans-serif");
    }

    /**
     * Le theme de depart : la couleur du site, des polices modernes.
     *
     * @param couleur la couleur du site (« #2563eb »)
     * @return le theme
     */
    private static Map<String, String> themeParDefaut(String couleur) {
        Map<String, String> theme = new LinkedHashMap<>();
        theme.put("modele", "perso");
        theme.put("primaire", estCouleur(couleur) ? couleur.toLowerCase(Locale.ROOT) : "#2563eb");
        theme.put("secondaire", "#db2777");
        theme.put("fond", "#f6f7fb");
        theme.put("surface", "#ffffff");
        theme.put("texte", "#1b1d2a");
        theme.put("policeTitre", "Poppins");
        theme.put("policeTexte", "Inter");
        theme.put("arrondi", "16");
        theme.put("bouton", "pilule");
        return theme;
    }

    /**
     * Les polices proposees, et leur genre (pour la police de secours).
     *
     * @return nom → « sans-serif » ou « serif »
     */
    private static Map<String, String> polices() {
        Map<String, String> polices = new LinkedHashMap<>();
        polices.put("Inter", "sans-serif");
        polices.put("Poppins", "sans-serif");
        polices.put("Montserrat", "sans-serif");
        polices.put("Nunito", "sans-serif");
        polices.put("Raleway", "sans-serif");
        polices.put("Oswald", "sans-serif");
        polices.put("Bebas Neue", "sans-serif");
        polices.put("Playfair Display", "serif");
        polices.put("Lora", "serif");
        polices.put("Caveat", "sans-serif");
        return Collections.unmodifiableMap(polices);
    }

    /**
     * Les themes prets a l'emploi.
     *
     * @return nom → reglages
     */
    private static Map<String, Map<String, String>> themes() {
        Map<String, Map<String, String>> themes = new LinkedHashMap<>();
        themes.put("ocean", theme("#2563eb", "#06b6d4", "#f3f8ff", "#ffffff", "#0f1e3d", "Poppins", "Inter", "16", "pilule"));
        themes.put("dojo", theme("#dc2626", "#111827", "#fbf7f2", "#ffffff", "#1c1917", "Bebas Neue", "Inter", "6", "plein"));
        themes.put("foret", theme("#15803d", "#a3e635", "#f4faf3", "#ffffff", "#14261a", "Montserrat", "Nunito", "14", "pilule"));
        themes.put("soleil", theme("#ea580c", "#db2777", "#fff8f1", "#ffffff", "#2b1608", "Poppins", "Nunito", "20", "pilule"));
        themes.put("nuit", theme("#8b5cf6", "#22d3ee", "#0f1020", "#1a1b33", "#eef0ff", "Montserrat", "Inter", "18", "contour"));
        themes.put("elegant", theme("#7c3aed", "#c2a36b", "#faf8f5", "#ffffff", "#1f1a17", "Playfair Display", "Lora", "4", "contour"));
        return Collections.unmodifiableMap(themes);
    }

    /**
     * Un theme pret a l'emploi.
     *
     * @param primaire    la couleur principale (boutons, liens)
     * @param secondaire  la couleur d'accent (degrades)
     * @param fond        le fond de la page
     * @param surface     le fond des cartes
     * @param texte       la couleur du texte
     * @param policeTitre la police des titres
     * @param policeTexte la police du texte
     * @param arrondi     l'arrondi des coins, en pixels
     * @param bouton      le style des boutons (plein, contour, pilule)
     * @return le theme
     */
    private static Map<String, String> theme(String primaire, String secondaire, String fond, String surface,
                                             String texte, String policeTitre, String policeTexte, String arrondi,
                                             String bouton) {
        Map<String, String> theme = new LinkedHashMap<>();
        theme.put("primaire", primaire);
        theme.put("secondaire", secondaire);
        theme.put("fond", fond);
        theme.put("surface", surface);
        theme.put("texte", texte);
        theme.put("policeTitre", policeTitre);
        theme.put("policeTexte", policeTexte);
        theme.put("arrondi", arrondi);
        theme.put("bouton", bouton);
        return Collections.unmodifiableMap(theme);
    }
}
