package fr.erpmaison.depot;

import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.Site;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Les sites des organisations. Spring ecrit lui-meme chaque requete a partir
 * du nom de la methode.
 */
public interface SiteDepot extends JpaRepository<Site, Long> {

    /**
     * Le site d'une organisation.
     *
     * @param organisation l'organisation
     * @return son site, s'il a deja ete cree
     */
    Optional<Site> findByOrganisation(Organisation organisation);
}
