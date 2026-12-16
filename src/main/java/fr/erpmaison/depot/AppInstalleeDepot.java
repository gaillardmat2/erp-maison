package fr.erpmaison.depot;

import fr.erpmaison.domaine.AppInstallee;
import fr.erpmaison.domaine.Organisation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Lecture et ecriture des apps du lanceur.
 * Meme regle d'isolation que {@link MembreDepot} : un identifiant ne se lit
 * jamais sans son organisation.
 */
public interface AppInstalleeDepot extends JpaRepository<AppInstallee, Long> {

    List<AppInstallee> findByOrganisationOrderByNomAsc(Organisation organisation);

    Optional<AppInstallee> findByIdAndOrganisation(Long id, Organisation organisation);
}
