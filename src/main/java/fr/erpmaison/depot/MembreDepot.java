package fr.erpmaison.depot;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.domaine.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Lecture et ecriture des membres.
 *
 * <p>Regle d'isolation : toute recherche d'un membre par son identifiant passe
 * aussi l'organisation ({@link #findByIdAndOrganisation}). Un identifiant
 * trafique dans l'adresse ne mene donc jamais a un membre d'une autre
 * organisation.</p>
 *
 * <p>Les methodes sans {@code @Query} n'ont pas de code : Spring Data lit leur
 * nom et fabrique la requete. Celles avec {@code @Query} donnent la requete
 * elle-meme, ecrite en JPQL (un SQL qui parle de classes Java).</p>
 */
public interface MembreDepot extends JpaRepository<Membre, Long> {

    /**
     * Les organisations actives d'un compte, par ordre alphabetique.
     * Le « join fetch » charge l'organisation en meme temps que le membre,
     * pour ne pas refaire une requete par ligne au moment de l'affichage.
     *
     * @param utilisateur le compte dont on veut les organisations
     * @return une ligne {@link Membre} par organisation active dont le compte
     *         fait partie, triees par nom d'organisation ; vide s'il n'en a aucune
     */
    @Query("select m from Membre m join fetch m.organisation o"
            + " where m.utilisateur = :utilisateur and o.active = true order by o.nom")
    List<Membre> organisationsDe(@Param("utilisateur") Utilisateur utilisateur);

    /**
     * Les membres d'une organisation, par ordre alphabetique.
     * Le compte de chaque membre est charge dans la meme requete.
     *
     * @param organisation l'organisation dont on veut la liste des membres
     * @return les membres, tries par nom de personne
     */
    @Query("select m from Membre m join fetch m.utilisateur u"
            + " where m.organisation = :organisation order by u.nom")
    List<Membre> membresDe(@Param("organisation") Organisation organisation);

    /**
     * Cherche la ligne qui relie un compte a une organisation. C'est elle qui
     * dit si la personne fait partie de l'organisation, et avec quel role.
     *
     * @param organisation l'organisation
     * @param utilisateur  le compte
     * @return le membre si le compte fait partie de l'organisation, sinon un
     *         {@code Optional} vide
     */
    Optional<Membre> findByOrganisationAndUtilisateur(Organisation organisation, Utilisateur utilisateur);

    /**
     * Cherche un membre par son identifiant, mais seulement dans l'organisation
     * donnee (regle d'isolation decrite plus haut).
     *
     * @param id           l'identifiant du membre (le nombre dans l'adresse)
     * @param organisation l'organisation a laquelle il doit appartenir
     * @return le membre s'il existe dans cette organisation, sinon un
     *         {@code Optional} vide
     */
    Optional<Membre> findByIdAndOrganisation(Long id, Organisation organisation);

    /**
     * Compte les membres qui ont un role donne dans une organisation. Sert par
     * exemple a verifier qu'il reste au moins un proprietaire.
     *
     * @param organisation l'organisation
     * @param role         le role a compter
     * @return le nombre de membres qui ont ce role (0 si aucun)
     */
    long countByOrganisationAndRole(Organisation organisation, RoleOrganisation role);

    /**
     * Compte tous les membres d'une organisation, quel que soit leur role.
     *
     * @param organisation l'organisation
     * @return le nombre de membres
     */
    long countByOrganisation(Organisation organisation);
}
