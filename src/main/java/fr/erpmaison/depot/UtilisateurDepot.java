package fr.erpmaison.depot;

import fr.erpmaison.domaine.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Lecture et ecriture des comptes.
 *
 * <p>Spring Data fabrique la requete a partir du nom de chaque methode.</p>
 */
public interface UtilisateurDepot extends JpaRepository<Utilisateur, Long> {

    /**
     * Cherche un compte par son adresse e-mail.
     * Les adresses sont enregistrees en minuscules : on cherche de meme.
     *
     * @param email l'adresse e-mail, deja mise en minuscules par l'appelant
     * @return le compte s'il existe, sinon un {@code Optional} vide
     */
    Optional<Utilisateur> findByEmail(String email);

    /**
     * Dit s'il existe deja au moins un super-administrateur. Au premier
     * demarrage, la reponse est non, et l'application en cree un.
     *
     * @return true s'il y a au moins un super-administrateur, false sinon
     */
    boolean existsBySuperAdminTrue();
}
