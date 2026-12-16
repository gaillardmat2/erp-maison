package fr.erpmaison.depot;

import fr.erpmaison.domaine.EvenementJournal;
import fr.erpmaison.domaine.Organisation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Lecture et ecriture du journal.
 *
 * <p>Spring Data fabrique la requete a partir du nom de la methode.</p>
 */
public interface JournalDepot extends JpaRepository<EvenementJournal, Long> {

    /**
     * Les 200 derniers evenements d'une organisation, du plus recent au plus
     * ancien. La limite evite de charger tout l'historique d'un coup.
     *
     * @param organisation l'organisation dont on lit le journal
     * @return au plus 200 evenements, le plus recent en premier ; une liste
     *         vide si rien n'a encore ete note
     */
    List<EvenementJournal> findTop200ByOrganisationOrderByQuandDesc(Organisation organisation);
}
