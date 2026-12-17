package fr.erpmaison.depot;

import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioFiche;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Lecture et ecriture des fiches des apps du Studio.
 */
public interface StudioFicheDepot extends JpaRepository<StudioFiche, Long> {

    /**
     * Toutes les fiches d'une app.
     *
     * @param app l'app
     * @return ses fiches (la plus recente en dernier)
     */
    List<StudioFiche> findByAppOrderByIdAsc(StudioApp app);

    /**
     * Une fiche, seulement si elle appartient a cette app.
     *
     * @param id  le numero de la fiche
     * @param app l'app (deja verifiee pour l'organisation)
     * @return la fiche, ou un {@code Optional} vide
     */
    Optional<StudioFiche> findByIdAndApp(Long id, StudioApp app);

    /**
     * Le nombre de fiches d'une app.
     *
     * @param app l'app
     * @return combien de fiches elle a
     */
    long countByApp(StudioApp app);

    /**
     * Supprime toutes les fiches d'une app (avant de supprimer l'app).
     *
     * @param app l'app
     */
    void deleteByApp(StudioApp app);
}
