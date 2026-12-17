package fr.erpmaison.depot;

import fr.erpmaison.domaine.SiteCode;
import fr.erpmaison.domaine.SiteCodeApp;
import fr.erpmaison.domaine.StudioApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Les droits des sites codes sur les apps du Studio. Spring ecrit lui-meme
 * chaque requete a partir du nom de la methode.
 */
public interface SiteCodeAppDepot extends JpaRepository<SiteCodeApp, Long> {

    /**
     * Les droits d'un site code, app par app.
     *
     * @param siteCode le site code
     * @return une ligne par app ou il a des droits
     */
    List<SiteCodeApp> findBySiteCode(SiteCode siteCode);

    /**
     * Les droits d'un site code sur une app.
     *
     * @param siteCode le site code
     * @param app      l'app
     * @return la ligne, s'il en a
     */
    Optional<SiteCodeApp> findBySiteCodeAndApp(SiteCode siteCode, StudioApp app);
}
