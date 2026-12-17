package fr.erpmaison.web.api;

import fr.erpmaison.domaine.SiteCode;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.erreur.Introuvable;
import fr.erpmaison.service.SiteCodeService;
import fr.erpmaison.service.StudioService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * L'API du Studio pour les sites codes (etape 7). Le site s'identifie en
 * « HTTP Basic » avec son identifiant et sa cle secrete (ConfigApiApps) ;
 * il ne voit que les apps que l'administrateur lui a permises, app par app.
 *
 * <ul>
 *   <li>{@code GET /api/studio/apps/{id}/fiches} : les champs et les fiches (droit « lire ») ;</li>
 *   <li>{@code POST /api/studio/apps/{id}/fiches} : cree une fiche (droit « creer »),
 *       corps JSON {@code {"c12": "Lea", "c13": "lea@exemple.be"}}.</li>
 * </ul>
 *
 * <p>Les reponses sont en JSON, les erreurs aussi ({@link ErreursApi}).</p>
 */
@RestController
@RequestMapping("/api/studio/apps/{appId}/fiches")
public class StudioApiController {

    private final SiteCodeService sitesCodes;
    private final StudioService studio;

    /**
     * Un champ de l'app, tel que l'API le decrit.
     *
     * @param cle         la cle a utiliser dans les valeurs (« c12 »)
     * @param nom         son nom (« E-mail »)
     * @param type        sa sorte (TEXTE, NOTES, NOMBRE, DATE, OUI_NON, CHOIX, EMAIL, TELEPHONE)
     * @param obligatoire true s'il faut le remplir
     * @param choix       pour CHOIX, les valeurs permises ; vide sinon
     */
    public record Champ(String cle, String nom, String type, boolean obligatoire, List<String> choix) {
    }

    /**
     * La reponse de la lecture : l'app, ses champs et ses fiches.
     *
     * @param app     le numero et le nom de l'app
     * @param champs  ses champs (sans les « liens » vers d'autres apps)
     * @param fiches  ses fiches, valeurs brutes (dates aaaa-mm-jj, nombres avec un point)
     */
    public record Lecture(Map<String, Object> app, List<Champ> champs, List<StudioService.FicheBrute> fiches) {
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param sitesCodes les sites codes et leurs droits
     * @param studio     les apps du Studio
     */
    public StudioApiController(SiteCodeService sitesCodes, StudioService studio) {
        this.sitesCodes = sitesCodes;
        this.studio = studio;
    }

    /**
     * Les champs et les fiches d'une app.
     *
     * @param appId   le numero de l'app
     * @param appelant le site connecte (son identifiant)
     * @return 200 avec l'app, ses champs et ses fiches ; 404 si l'app n'existe
     *         pas ou si le site n'a pas le droit de la lire
     */
    @GetMapping
    public Lecture lire(@PathVariable Long appId, Principal appelant) {
        StudioApp app = sitesCodes.appPermise(site(appelant), appId, false);
        Map<String, Object> description = new HashMap<>();
        description.put("id", app.getId());
        description.put("nom", app.getNom());
        List<Champ> champs = studio.champsDe(app).stream()
                .filter(champ -> champ.getType() != TypeChamp.LIEN)
                .map(StudioApiController::champ)
                .toList();
        return new Lecture(description, champs, studio.fichesBrutes(app));
    }

    /**
     * Cree une fiche, avec les memes verifications que dans l'ERP.
     *
     * @param appId    le numero de l'app
     * @param valeurs  le corps JSON : cle du champ (« c12 ») → valeur
     * @param appelant le site connecte (son identifiant)
     * @return 201 avec le numero de la fiche creee ; 400 avec un message par
     *         champ fautif ; 404 si l'app n'existe pas ou n'est pas permise
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> creer(@PathVariable Long appId,
                                                     @RequestBody Map<String, Object> valeurs, Principal appelant) {
        SiteCode site = site(appelant);
        StudioApp app = sitesCodes.appPermise(site, appId, true);
        Map<String, String> saisie = new HashMap<>();
        valeurs.forEach((cle, valeur) -> saisie.put(cle, valeur == null ? null : String.valueOf(valeur)));
        String auteur = "site codé : " + site.getNom();
        Long id = studio.enregistrerDepuisSite(app, saisie, auteur.length() > 160 ? auteur.substring(0, 160) : auteur);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    /**
     * Le site code connecte a l'API.
     *
     * @param appelant l'identite donnee par Spring Security (l'identifiant du site)
     * @return le site code
     * @throws Introuvable si l'appelant n'est pas un site code (Presences, par
     *                     exemple, n'a pas acces au Studio)
     */
    private SiteCode site(Principal appelant) {
        return sitesCodes.parIdentifiant(appelant.getName())
                .orElseThrow(() -> new Introuvable("Seuls les sites codés utilisent l'API du Studio."));
    }

    /**
     * Decrit un champ pour l'API.
     *
     * @param champ le champ de l'app
     * @return sa description
     */
    private static Champ champ(StudioChamp champ) {
        return new Champ("c" + champ.getId(), champ.getNom(), champ.getType().name(), champ.isObligatoire(),
                champ.listeDesChoix());
    }
}
