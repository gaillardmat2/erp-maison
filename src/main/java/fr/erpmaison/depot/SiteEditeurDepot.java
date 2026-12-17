package fr.erpmaison.depot;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SiteEditeur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Les membres choisis qui modifient un site. Spring ecrit lui-meme chaque
 * requete a partir du nom de la methode.
 */
public interface SiteEditeurDepot extends JpaRepository<SiteEditeur, Long> {

    /**
     * Les editeurs choisis d'un site.
     *
     * @param site le site
     * @return ses editeurs choisis
     */
    List<SiteEditeur> findBySite(Site site);

    /**
     * La ligne qui fait d'un membre un editeur du site.
     *
     * @param site   le site
     * @param membre le membre
     * @return la ligne, si ce membre est editeur choisi
     */
    Optional<SiteEditeur> findBySiteAndMembre(Site site, Membre membre);
}
