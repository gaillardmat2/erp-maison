package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AccesStudioService;
import fr.erpmaison.service.GrilleService;
import fr.erpmaison.service.StudioService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Les echanges en JSON entre les vues d'une app du Studio (tableur, calendrier,
 * cartes : scripts {@code studio-grille.js}, {@code studio-calendrier.js},
 * {@code studio-cartes.js}) et le serveur : lire les fiches, enregistrer une
 * case, ajouter ou supprimer une ligne. Les pages elles-memes sont servies par
 * {@link StudioController}. Les droits sont ceux du Studio :
 * {@link AccesStudioService#pourVoir} pour lire, {@code pourModifier} pour
 * changer. En cas d'erreur, GestionErreurs repond en JSON (le script
 * l'annonce dans l'en-tete Accept).
 */
@Controller
@RequestMapping("/studio/apps/{id}")
public class StudioVuesController {

    private final Droits droits;
    private final AccesStudioService acces;
    private final GrilleService grilles;
    private final StudioService studio;

    /**
     * Ce que le script envoie pour enregistrer une case.
     *
     * @param ficheId le numero de la fiche (la ligne)
     * @param champId le numero du champ (la colonne)
     * @param valeur  ce qui a ete tape (vide : effacer)
     */
    public record CaseModifiee(Long ficheId, Long champId, String valeur) {
    }

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits  pour retrouver le membre connecte
     * @param acces   qui voit et qui modifie chaque app
     * @param grilles la grille
     * @param studio  les fiches (creation, suppression)
     */
    public StudioVuesController(Droits droits, AccesStudioService acces, GrilleService grilles,
                                  StudioService studio) {
        this.droits = droits;
        this.acces = acces;
        this.grilles = grilles;
        this.studio = studio;
    }

    /**
     * Toutes les fiches de l'app, en JSON : colonnes et lignes (une seule
     * adresse pour toutes les vues).
     *
     * @param compte la personne connectee
     * @param id     le numero de l'app
     * @return la grille
     */
    @GetMapping("/donnees")
    @ResponseBody
    public GrilleService.Grille donnees(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourVoir(moi, id);
        return grilles.grille(moi, app, acces.niveau(moi, app).peutModifier());
    }

    /**
     * Enregistre une case.
     *
     * @param compte    la personne connectee
     * @param id        le numero de l'app
     * @param modifiee  la case : fiche, champ, valeur
     * @return 200 avec la ligne a jour ; 400 avec un message si la valeur ne convient pas
     */
    @PostMapping("/cases")
    @ResponseBody
    public GrilleService.Ligne modifierCase(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                            @RequestBody CaseModifiee modifiee) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourModifier(moi, id);
        return grilles.modifierCase(moi, app, modifiee.ficheId(), modifiee.champId(), modifiee.valeur());
    }

    /**
     * Ajoute une ligne, avec les valeurs tapees dans la ligne vide du bas.
     *
     * @param compte  la personne connectee
     * @param id      le numero de l'app
     * @param valeurs cle de colonne (« c12 ») → valeur tapee
     * @return 201 avec la nouvelle ligne ; 400 avec un message par case fautive
     */
    @PostMapping("/lignes")
    @ResponseBody
    public ResponseEntity<Object> ajouterLigne(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                               @RequestBody Map<String, String> valeurs) {
        Membre moi = droits.membre(compte);
        StudioApp app = acces.pourModifier(moi, id);
        try {
            Long ficheId = studio.enregistrer(moi, app, null, new HashMap<>(valeurs));
            return ResponseEntity.status(HttpStatus.CREATED).body(grilles.ligne(moi, app, ficheId));
        } catch (StudioService.SaisieInvalide refus) {
            Map<String, String> erreurs = new LinkedHashMap<>();
            for (StudioService.ChampSaisi champ : refus.getChamps()) {
                if (champ.erreur() != null) {
                    erreurs.put("c" + champ.champ().getId(), champ.erreur());
                }
            }
            return ResponseEntity.badRequest().body(Map.of("message", refus.getMessage(), "champs", erreurs));
        }
    }

    /**
     * Supprime une ligne.
     *
     * @param compte  la personne connectee
     * @param id      le numero de l'app
     * @param ficheId le numero de la fiche
     * @return 204 (rien a renvoyer)
     */
    @PostMapping("/lignes/{ficheId}/suppression")
    public ResponseEntity<Void> supprimerLigne(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                               @PathVariable Long ficheId) {
        Membre moi = droits.membre(compte);
        studio.supprimerFiche(moi, acces.pourModifier(moi, id), ficheId);
        return ResponseEntity.noContent().build();
    }
}
