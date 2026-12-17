package fr.erpmaison.web.api;

import fr.erpmaison.depot.OrganisationDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.SiteCode;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.service.SiteCodeService;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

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
    private final SiteCodeService sitesCodes;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme les deux outils
     * ci-dessous. Ne fait que les garder pour {@link #membres(String)}.
     *
     * @param organisations pour retrouver l'organisation par son slug
     * @param membres       pour lire ses membres
     * @param sitesCodes    pour reconnaitre un site code et ses droits
     */
    public AnnuaireApiController(OrganisationDepot organisations, MembreService membres,
                                 SiteCodeService sitesCodes) {
        this.organisations = organisations;
        this.membres = membres;
        this.sitesCodes = sitesCodes;
    }

    /**
     * Les membres d'une organisation.
     *
     * <p>Presences lit l'annuaire de toutes les organisations (elle sert
     * plusieurs clubs). Un site code (etape 7), lui, ne lit que celui de SON
     * organisation, et seulement si l'administrateur l'a permis : sinon, 404,
     * comme si l'organisation n'existait pas.</p>
     *
     * @param slug     l'identifiant lisible de l'organisation (« aiki-jutsu-ciney »)
     * @param appelant l'app connectee (son identifiant)
     * @return 200 et la liste des personnes, triees par nom ; ou 404 si aucune
     *         organisation active ne porte ce slug, ou si l'app n'y a pas droit
     *         (reponse vide, sans page d'erreur : c'est une app qui lit, pas une personne)
     */
    @GetMapping("/organisations/{slug}/membres")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Personne>> membres(@PathVariable String slug, Principal appelant) {
        Optional<SiteCode> site = sitesCodes.parIdentifiant(appelant.getName());
        return organisations.findBySlug(slug)
                .filter(Organisation::isActive)
                .filter(organisation -> site.isEmpty()
                        || (site.get().isAnnuaire() && site.get().getOrganisation().getId().equals(organisation.getId())))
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
