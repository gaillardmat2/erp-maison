package fr.erpmaison.web;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Affiche une date a l'heure belge, dans les gabarits :
 * {@code th:text="${@dates.texte(evenement.quand)}"} donne « 16/12/2026 13:45 ».
 *
 * <p>La base enregistre des instants (sans fuseau) : c'est ici, et seulement
 * ici, qu'ils deviennent une heure lisible.</p>
 */
@Component("dates")
public class Dates {

    private static final ZoneId BRUXELLES = ZoneId.of("Europe/Brussels");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /**
     * Ecrit un instant en date et heure de Bruxelles.
     *
     * @param instant le moment a afficher ; peut etre null
     * @return la date au format « 16/12/2026 13:45 », ou une chaine vide si
     *         l'instant est null
     */
    public String texte(Instant instant) {
        return instant == null ? "" : FORMAT.format(instant.atZone(BRUXELLES));
    }
}
