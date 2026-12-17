package fr.erpmaison.depot;

import fr.erpmaison.domaine.Site;
import fr.erpmaison.domaine.SiteImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Les images des sites. Spring ecrit lui-meme chaque requete a partir du nom
 * de la methode.
 */
public interface SiteImageDepot extends JpaRepository<SiteImage, Long> {

    /**
     * Le resume d'une image, sans son contenu : pour lister la galerie sans
     * charger des megaoctets d'images. Spring ne lit que ces colonnes.
     */
    interface Resume {
        /** @return le numero de l'image */
        Long getId();

        /** @return le nom du fichier envoye */
        String getNom();

        /** @return sa taille, en octets */
        int getTaille();
    }

    /**
     * La galerie d'un site, les plus recentes d'abord, sans le contenu des images.
     *
     * @param site le site
     * @return le resume de chaque image
     */
    List<Resume> findBySiteOrderByIdDesc(Site site);

    /**
     * Une image d'un site (avec son contenu).
     *
     * @param id   le numero de l'image
     * @param site le site
     * @return l'image, si elle est de ce site
     */
    Optional<SiteImage> findByIdAndSite(Long id, Site site);

    /**
     * Le nombre d'images d'un site (il est limite).
     *
     * @param site le site
     * @return combien d'images il a
     */
    long countBySite(Site site);
}
