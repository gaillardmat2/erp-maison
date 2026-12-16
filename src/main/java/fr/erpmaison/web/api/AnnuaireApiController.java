package fr.erpmaison.web.api;

import fr.erpmaison.depot.OrganisationDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.service.MembreService;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * L'annuaire d'une organisation, lu par les apps branchees (etape 4).
 *
 * <p>Reserve aux apps authentifiees (voir ConfigApiApps). Presences s'en sert
 * pour creer, dans le club relie a l'organisation, les moniteurs qui
 * n'existent pas encore. La reponse est du JSON, par exemple :</p>
 * <pre>
 * [{"email":"lina@club.be","nom":"Lina Dupont","role":"MEMBRE","actif":true}]
 * </pre>
 */
@RestController
@RequestMapping("/api/annuaire")
public class AnnuaireApiController {

    /**
     * Une personne de l'annuaire, telle que les apps la recoivent.
     *
     * @param email l'adresse e-mail (cle commune avec Presences)
     * @param nom   le nom complet
     * @param role  PROPRIETAIRE, ADMIN ou MEMBRE dans l'organisation
     * @param actif false si le compte est desactive dans l'ERP
     */
    public record Personne(String email, String nom, String role, boolean actif) {
    }

    private final OrganisationDepot organisations;
    private final MembreService membres;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme les deux outils
     * ci-dessous. Ne fait que les garder pour {@link #membres(String)}.
     *
     * @param organisations pour retrouver l'organisation par son slug
     * @param membres       pour lire ses membres
     */
    public AnnuaireApiController(OrganisationDepot organisations, MembreService membres) {
        this.organisations = organisations;
        this.membres = membres;
    }

    /**
     * Les membres d'une organisation.
     *
     * @param slug l'identifiant lisible de l'organisation (« aiki-jutsu-ciney »)
     * @return 200 et la liste des personnes, triees par nom ; ou 404 si aucune
     *         organisation active ne porte ce slug (reponse vide, sans page
     *         d'erreur : c'est une app qui lit, pas une personne)
     */
    @GetMapping("/organisations/{slug}/membres")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Personne>> membres(@PathVariable String slug) {
        return organisations.findBySlug(slug)
                .filter(Organisation::isActive)
                .map(organisation -> ResponseEntity.ok(membres.membresDe(organisation).stream()
                        .map(AnnuaireApiController::personne)
                        .toList()))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Transforme un membre de l'ERP en personne de l'annuaire.
     *
     * @param membre le membre
     * @return ce que les apps recoivent de lui
     */
    private static Personne personne(Membre membre) {
        return new Personne(membre.getUtilisateur().getEmail(), membre.getUtilisateur().getNom(),
                membre.getRole().name(), membre.getUtilisateur().isActif());
    }
}
