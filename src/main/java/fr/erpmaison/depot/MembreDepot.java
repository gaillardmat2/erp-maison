package fr.erpmaison.depot;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Lecture et ecriture des membres.
 *
 * <p>Regle d'isolation : toute recherche d'un membre par son identifiant passe
 * aussi l'organisation ({@link #findByIdAndOrganisation}). Un identifiant
 * trafique dans l'adresse ne mene donc jamais a un membre d'une autre
 * organisation.</p>
 */
public interface MembreDepot extends JpaRepository<Membre, Long> {

    /** Les organisations actives d'un compte, par ordre alphabetique. */
    @Query("select m from Membre m join fetch m.organisation o"
            + " where m.utilisateur = :utilisateur and o.active = true order by o.nom")
    List<Membre> organisationsDe(@Param("utilisateur") Utilisateur utilisateur);

    /** Les membres d'une organisation, par ordre alphabetique. */
    @Query("select m from Membre m join fetch m.utilisateur u"
            + " where m.organisation = :organisation order by u.nom")
    List<Membre> membresDe(@Param("organisation") Organisation organisation);

    Optional<Membre> findByOrganisationAndUtilisateur(Organisation organisation, Utilisateur utilisateur);

    Optional<Membre> findByIdAndOrganisation(Long id, Organisation organisation);

    long countByOrganisationAndRole(Organisation organisation, RoleOrganisation role);

    long countByOrganisation(Organisation organisation);
}
