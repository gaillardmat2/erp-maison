package fr.erpmaison.depot;

import fr.erpmaison.domaine.EvenementJournal;
import fr.erpmaison.domaine.Organisation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Lecture et ecriture du journal. */
public interface JournalDepot extends JpaRepository<EvenementJournal, Long> {

    /** Les 200 derniers evenements d'une organisation, du plus recent au plus ancien. */
    List<EvenementJournal> findTop200ByOrganisationOrderByQuandDesc(Organisation organisation);
}
