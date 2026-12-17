package fr.erpmaison.depot;

import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SitePage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Les pages des sites. Spring ecrit lui-meme chaque requete a partir du nom
 * de la methode.
 */
public interface SitePageDepot extends JpaRepository<SitePage, Long> {

    /**
     * Les pages d'un site, dans l'ordre du menu (la premiere est l'accueil).
     *
     * @param site le site
     * @return ses pages
     */
    List<SitePage> findBySiteOrderByOrdreAscIdAsc(Site site);

    /**
     * Une page d'un site, par son numero (jamais par son seul numero : voir
     * « L'isolation entre organisations » dans le dossier technique).
     *
     * @param id   le numero de la page
     * @param site le site
     * @return la page, si elle est de ce site
     */
    Optional<SitePage> findByIdAndSite(Long id, Site site);

    /**
     * Une page d'un site, par la fin de son adresse.
     *
     * @param site   le site
     * @param chemin la fin de l'adresse (« horaires »)
     * @return la page, si elle existe
     */
    Optional<SitePage> findBySiteAndChemin(Site site, String chemin);
}
