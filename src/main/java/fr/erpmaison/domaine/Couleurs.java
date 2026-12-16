package fr.erpmaison.domaine;

import java.util.List;

/**
 * La palette des tuiles : apps du lanceur et raccourcis d'administration.
 *
 * <p>La meme que dans Presences, pour que les deux applications se
 * ressemblent. Chaque couleur est assez franche pour porter un texte blanc,
 * en mode clair comme en mode sombre.</p>
 */
public final class Couleurs {

    /**
     * Constructeur prive : cette classe ne sert qu'a ranger des constantes,
     * on ne cree jamais d'objet {@code Couleurs}.
     */
    private Couleurs() {
    }

    public static final String BLEU = "#2563EB";
    public static final String VIOLET = "#7C3AED";
    public static final String ORANGE = "#EA580C";
    public static final String VERT = "#16A34A";
    public static final String SARCELLE = "#0D9488";
    public static final String CYAN = "#0891B2";
    public static final String ROSE = "#DB2777";
    public static final String AMBRE = "#D97706";
    public static final String INDIGO = "#4F46E5";
    public static final String BRIQUE = "#C2410C";

    /** Toutes les couleurs, dans l'ordre ou le formulaire les propose. */
    public static final List<String> TOUTES = List.of(
            BLEU, VIOLET, ORANGE, VERT, SARCELLE, CYAN, ROSE, AMBRE, INDIGO, BRIQUE);

    /**
     * La couleur demandee si elle fait partie de la palette, sinon le bleu.
     * Protege contre une valeur trafiquee dans le formulaire : on n'enregistre
     * jamais une couleur qui ne vient pas de la palette.
     *
     * @param couleur la couleur envoyee par le formulaire (« #2563eb ») ; peut
     *                etre null, avoir des espaces autour ou etre en minuscules
     * @return la couleur de la palette correspondante, ecrite comme dans
     *         {@link #TOUTES}, ou {@link #BLEU} si elle n'en fait pas partie
     */
    public static String valide(String couleur) {
        if (couleur == null) {
            return BLEU;
        }
        for (String c : TOUTES) {
            if (c.equalsIgnoreCase(couleur.trim())) {
                return c;
            }
        }
        return BLEU;
    }
}
