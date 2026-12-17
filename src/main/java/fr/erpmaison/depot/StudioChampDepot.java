package fr.erpmaison.depot;

import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Lecture et ecriture des champs des apps du Studio.
 */
public interface StudioChampDepot extends JpaRepository<StudioChamp, Long> {

    /**
     * Les champs d'une app, dans l'ordre d'affichage.
     *
     * @param app l'app
     * @return ses champs, le premier etant le titre des fiches
     */
    List<StudioChamp> findByAppOrderByOrdreAscIdAsc(StudioApp app);

    /**
     * Un champ, seulement s'il appartient a cette app.
     *
     * @param id  le numero du champ
     * @param app l'app (deja verifiee pour l'organisation)
     * @return le champ, ou un {@code Optional} vide
     */
    Optional<StudioChamp> findByIdAndApp(Long id, StudioApp app);

    /**
     * Les champs, dans toutes les apps, qui pointent vers une app. Sert a
     * nettoyer ces liens quand l'app est supprimee.
     *
     * @param appLiee le numero de l'app pointee
     * @return les champs LIEN qui la designent
     */
    List<StudioChamp> findByAppLiee(Long appLiee);
}
