package fr.erpmaison.depot;

import fr.erpmaison.domaine.JetonCompte;
import fr.erpmaison.domaine.TypeJeton;
import fr.erpmaison.domaine.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Lecture et ecriture des liens envoyes par e-mail.
 *
 * <p>Comme pour les autres depots, Spring Data fabrique la requete a partir
 * du nom de chaque methode : il n'y a pas de code a ecrire.</p>
 */
public interface JetonCompteDepot extends JpaRepository<JetonCompte, Long> {

    /**
     * Retrouve un lien a partir de l'empreinte du jeton recu dans l'adresse.
     * On cherche par empreinte (et non par jeton) car seul le resultat du
     * hachage est enregistre en base.
     *
     * @param empreinte l'empreinte SHA-256 du jeton, en hexadecimal
     * @param type      le genre de lien attendu (invitation ou reinitialisation) ;
     *                  un lien d'invitation ne doit pas servir a reinitialiser
     * @return le lien s'il existe pour ce type, sinon un {@code Optional} vide
     */
    Optional<JetonCompte> findByEmpreinteAndType(String empreinte, TypeJeton type);

    /**
     * Le dernier lien de ce type envoye a cette personne.
     *
     * @param utilisateur la personne a qui le lien a ete envoye
     * @param type        le genre de lien (invitation ou reinitialisation)
     * @return le lien le plus recent, ou un {@code Optional} vide si aucun lien
     *         de ce type n'a jamais ete envoye
     */
    Optional<JetonCompte> findFirstByUtilisateurAndTypeOrderByCreeLeDesc(Utilisateur utilisateur, TypeJeton type);

    /**
     * Efface les liens encore inutilises : seul le dernier envoye doit marcher.
     * Les liens deja utilises sont gardes, comme trace.
     *
     * @param utilisateur la personne dont on efface les liens
     * @param type        le genre de liens a effacer
     */
    void deleteByUtilisateurAndTypeAndUtiliseLeIsNull(Utilisateur utilisateur, TypeJeton type);
}
