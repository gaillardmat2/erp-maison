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

    private final String adresse;

    public LiensPublics(@Value("${erp.adresse-publique}") String adresse) {
        this.adresse = adresse.endsWith("/") ? adresse.substring(0, adresse.length() - 1) : adresse;
    }

    /** vers("/invitation/abc") donne « https://.../invitation/abc ». */
    public String vers(String chemin) {
        return adresse + chemin;
    }
}
