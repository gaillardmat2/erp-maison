package fr.erpmaison.service;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Transforme un nom en identifiant lisible pour les adresses :
 * « Aiki-Jutsu Ciney » donne « aiki-jutsu-ciney ».
 */
public final class Slugs {

    /** Constructeur prive : cette classe ne sert que par sa methode statique. */
    private Slugs() {
    }

    /**
     * Fabrique le slug d'un nom : accents retires, minuscules, tout ce qui
     * n'est ni lettre ni chiffre remplace par un tiret, pas de tiret au debut
     * ni a la fin, 50 caracteres au plus.
     *
     * @param nom le nom a transformer (« Aiki-Jutsu Ciney ») ; peut etre null
     * @return le slug (« aiki-jutsu-ciney ») ; « organisation » si le nom est
     *         null ou ne contient aucune lettre ni chiffre
     */
    public static String depuis(String nom) {
        if (nom == null) {
            return "organisation";
        }
        String sansAccents = Normalizer.normalize(nom, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        String slug = sansAccents.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            return "organisation";
        }
        return slug.length() > 50 ? slug.substring(0, 50).replaceAll("-+$", "") : slug;
    }
}
