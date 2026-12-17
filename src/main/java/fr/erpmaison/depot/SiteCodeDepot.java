package fr.erpmaison.depot;

import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.SiteCode;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Les sites codes inscrits. Spring ecrit lui-meme chaque requete a partir du
 * nom de la methode.
 */
public interface SiteCodeDepot extends JpaRepository<SiteCode, Long> {

    /**
     * Un site code par son identifiant. L'organisation est chargee dans la
     * meme requete : on en a besoin hors de toute transaction (connexion unique).
     *
     * @param clientId l'identifiant du site (« site-k3x9... »)
     * @return le site, s'il existe
     */
    @EntityGraph(attributePaths = "organisation")
    Optional<SiteCode> findByClientId(String clientId);

    /**
     * Les sites codes d'une organisation.
     *
     * @param organisation l'organisation
     * @return ses sites codes, par nom
     */
    List<SiteCode> findByOrganisationOrderByNomAsc(Organisation organisation);

    /**
     * Un site code d'une organisation (jamais par son seul numero).
     *
     * @param id           le numero du site
     * @param organisation l'organisation
     * @return le site, s'il est de cette organisation
     */
    Optional<SiteCode> findByIdAndOrganisation(Long id, Organisation organisation);
}
