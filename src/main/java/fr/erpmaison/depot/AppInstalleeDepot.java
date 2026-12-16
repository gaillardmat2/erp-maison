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
 *
 * <p>Pour un debutant : on n'ecrit pas le code de ces methodes. Spring Data
 * lit leur nom (« find by organisation order by nom asc ») et fabrique
 * lui-meme la requete SQL correspondante.</p>
 */
public interface AppInstalleeDepot extends JpaRepository<AppInstallee, Long> {

    /**
     * Liste les apps d'une organisation, triees par nom de A a Z (l'ordre des
     * tuiles du lanceur).
     *
     * @param organisation l'organisation dont on veut les apps
     * @return les apps de cette organisation ; une liste vide s'il n'y en a aucune
     */
    List<AppInstallee> findByOrganisationOrderByNomAsc(Organisation organisation);

    /**
     * Cherche une app par son identifiant, mais seulement dans l'organisation
     * donnee. Une app d'une autre organisation n'est donc jamais trouvee, meme
     * si quelqu'un tape son identifiant dans l'adresse.
     *
     * @param id           l'identifiant de l'app (le nombre dans l'adresse)
     * @param organisation l'organisation a laquelle l'app doit appartenir
     * @return l'app si elle existe dans cette organisation, sinon un
     *         {@code Optional} vide
     */
    Optional<AppInstallee> findByIdAndOrganisation(Long id, Organisation organisation);
}
