package fr.erpmaison.depot;

import fr.erpmaison.domaine.Organisation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Lecture et ecriture des organisations (reserve a la plateforme). */
public interface OrganisationDepot extends JpaRepository<Organisation, Long> {

    boolean existsBySlug(String slug);

    List<Organisation> findAllByOrderByNomAsc();
}
