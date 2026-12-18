package fr.erpmaison.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * La mise en page d'une page du site, telle que l'editeur visuel la construit
 * et telle qu'elle est rangee (en JSON) dans la colonne site_page.blocs.
 *
 * <p>Une page est une suite de <strong>sections</strong> (des bandes, du haut
 * vers le bas). Chaque section a l'une de ces deux formes :</p>
 * <ul>
 *   <li><strong>COLONNES</strong> : 1 a 4 colonnes cote a cote, chacune une pile
 *       de blocs. Sur telephone, les colonnes passent l'une sous l'autre.</li>
 *   <li><strong>LIBRE</strong> : les blocs sont poses ou l'on veut, comme sur une
 *       diapositive (position en % de la largeur et en pixels depuis le haut).
 *       Sur telephone, ils se rangent l'un sous l'autre, du haut vers le bas.</li>
 * </ul>
 *
 * <p>Chaque section et chaque bloc ont un « style » : des reglages simples
 * (fond, marges, animation...) ranges comme « nom → valeur ». Ils sont
 * verifies par {@link StylesSite} : seules des valeurs connues sont gardees.</p>
 *
 * @param sections les sections, de haut en bas
 */
public record MiseEnPage(List<Section> sections) {

    /** La forme « colonnes » d'une section. */
    public static final String COLONNES = "COLONNES";

    /** La forme « placement libre » d'une section. */
    public static final String LIBRE = "LIBRE";

    /**
     * Une section (une bande de la page).
     *
     * @param id       un identifiant court, stable (« s3f9a »), pour que l'editeur s'y retrouve
     * @param mode     COLONNES ou LIBRE
     * @param hauteur  LIBRE : la hauteur de la zone, en pixels (120 a 2000) ; COLONNES : ignoree
     * @param style    les reglages de la section (fond, marges, largeur...)
     * @param colonnes COLONNES : les colonnes (1 a 4) ; LIBRE : vide
     * @param elements LIBRE : les blocs poses librement ; COLONNES : vide
     */
    public record Section(String id, String mode, int hauteur, Map<String, String> style,
                          List<Colonne> colonnes, List<Element> elements) {

        /**
         * Tous les blocs de la section, dans l'ordre de lecture : colonne par
         * colonne ; en placement libre, du haut vers le bas puis de gauche a droite.
         *
         * @return les blocs, dans l'ordre
         */
        public List<Element> dansLOrdre() {
            List<Element> tous = new ArrayList<>();
            if (LIBRE.equals(mode)) {
                tous.addAll(elements == null ? List.of() : elements);
                tous.sort(Comparator.comparingDouble(Element::y).thenComparingDouble(Element::x));
            } else if (colonnes != null) {
                colonnes.stream().filter(c -> c != null && c.elements() != null).forEach(c -> tous.addAll(c.elements()));
            }
            return tous;
        }
    }

    /**
     * Une colonne d'une section en colonnes.
     *
     * @param taille   sa largeur relative (1 a 3) : deux colonnes de taille 2 et 1
     *                 prennent les deux tiers et le tiers de la largeur
     * @param elements ses blocs, de haut en bas
     */
    public record Colonne(int taille, List<Element> elements) {
    }

    /**
     * Un bloc place dans une section.
     *
     * @param id      un identifiant court, stable (« b81c2 »)
     * @param type    la sorte de bloc (nom de {@link fr.erpmaison.domaine.TypeBloc} : « TITRE »...)
     * @param valeurs son contenu : les cases de sa sorte (« texte », « image »...)
     * @param style   ses reglages (taille du texte, fond, ombre, animation...)
     * @param x       LIBRE : la position depuis la gauche, en % de la largeur (0 a 95)
     * @param y       LIBRE : la position depuis le haut, en pixels (0 a 2000)
     * @param l       LIBRE : la largeur, en % de la largeur de la section (5 a 100)
     */
    public record Element(String id, String type, Map<String, String> valeurs, Map<String, String> style,
                          double x, double y, double l) {
    }

    /**
     * Tous les blocs de la page, dans l'ordre de lecture (section par section).
     * Leur place dans cette liste est leur « numero », utilise par exemple par
     * les formulaires du site public.
     *
     * @return les blocs, dans l'ordre
     */
    public List<Element> elementsDansLOrdre() {
        List<Element> tous = new ArrayList<>();
        if (sections != null) {
            sections.forEach(s -> tous.addAll(s.dansLOrdre()));
        }
        return tous;
    }
}
