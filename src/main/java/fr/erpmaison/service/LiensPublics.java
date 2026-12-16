package fr.erpmaison.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Construit les liens envoyes par e-mail : « https://erp-maison.onrender.com/invitation/... ».
 *
 * <p>L'adresse publique vient de la variable ERP_ADRESSE_PUBLIQUE. Une valeur
 * fausse rend tous les liens des e-mails inutilisables.</p>
 */
@Component
public class LiensPublics {

    /** L'adresse publique de l'ERP, sans « / » final. */
    private final String adresse;

    /**
     * Constructeur appele par Spring, qui lit l'adresse dans la configuration
     * (erp.adresse-publique). Un « / » final eventuel est retire, pour ne pas
     * fabriquer des liens avec deux barres (« ...com//invitation »).
     *
     * @param adresse l'adresse publique, par exemple « https://erp-maison.onrender.com »
     */
    public LiensPublics(@Value("${erp.adresse-publique}") String adresse) {
        this.adresse = adresse.endsWith("/") ? adresse.substring(0, adresse.length() - 1) : adresse;
    }

    /**
     * Fabrique un lien complet a partir d'un chemin de l'ERP.
     * Exemple : vers("/invitation/abc") donne « https://.../invitation/abc ».
     *
     * @param chemin le chemin dans l'ERP, qui commence par « / »
     * @return le lien complet, utilisable dans un e-mail
     */
    public String vers(String chemin) {
        return adresse + chemin;
    }
}
