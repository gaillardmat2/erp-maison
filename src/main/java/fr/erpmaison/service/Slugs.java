package fr.erpmaison.service;

import java.text.Normalizer;

/**
 * Transforme un nom en identifiant lisible pour les adresses :
 * « Aiki-Jutsu Ciney » donne « aiki-jutsu-ciney ».
 */
public final class Slugs {

    private Slugs() {
    }

    public static String depuis(String nom) {
        if (nom == null) {
            return "organisation";
        }
        String sansAccents = Normalizer.normalize(nom, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        String slug = sansAccents.toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            return "organisation";
        }
        return slug.length() > 50 ? slug.substring(0, 50).replaceAll("-+$", "") : slug;
    }
}
