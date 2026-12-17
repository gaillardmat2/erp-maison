package fr.erpmaison.depot;

import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.StudioApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Lecture et ecriture des apps du Studio. Toujours par organisation : une app
 * d'un autre club n'est jamais trouvee, meme avec son numero.
 */
public interface StudioAppDepot extends JpaRepository<StudioApp, Long> {

    /**
     * Les apps publiees d'une organisation (sans les brouillons de l'Atelier IA).
     *
     * @param organisation l'organisation
     * @return ses apps publiees, par nom
     */
    List<StudioApp> findByOrganisationAndBrouillonFalseOrderByNomAsc(Organisation organisation);

    /**
     * Une app, seulement si elle appartient a cette organisation.
     *
     * @param id           le numero de l'app
     * @param organisation l'organisation de la personne connectee
     * @return l'app, ou un {@code Optional} vide (inconnue, ou d'une autre organisation)
     */
    Optional<StudioApp> findByIdAndOrganisation(Long id, Organisation organisation);
}
