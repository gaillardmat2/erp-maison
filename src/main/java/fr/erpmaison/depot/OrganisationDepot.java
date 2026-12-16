package fr.erpmaison.depot;

import fr.erpmaison.domaine.Organisation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Lecture et ecriture des organisations (reserve a la plateforme).
 *
 * <p>Spring Data fabrique la requete a partir du nom de chaque methode.</p>
 */
public interface OrganisationDepot extends JpaRepository<Organisation, Long> {

    /**
     * Dit si une organisation utilise deja ce slug. Sert a eviter que deux
     * organisations aient la meme adresse.
     *
     * @param slug l'identifiant lisible a tester (« aiki-jutsu-ciney »)
     * @return true si une organisation porte deja ce slug, false sinon
     */
    boolean existsBySlug(String slug);

    /**
     * Liste toutes les organisations, actives ou non, triees par nom de A a Z.
     *
     * @return toutes les organisations de la plateforme
     */
    List<Organisation> findAllByOrderByNomAsc();

    /**
     * Cherche une organisation par son identifiant lisible. Sert a l'annuaire
     * (etape 4) : Presences designe une organisation par son slug.
     *
     * @param slug l'identifiant lisible (« aiki-jutsu-ciney »)
     * @return l'organisation, ou un {@code Optional} vide si aucune ne porte ce slug
     */
    Optional<Organisation> findBySlug(String slug);
}
