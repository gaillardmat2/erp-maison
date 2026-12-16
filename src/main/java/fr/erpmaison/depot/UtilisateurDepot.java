package fr.erpmaison.depot;

import fr.erpmaison.domaine.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Lecture et ecriture des comptes. */
public interface UtilisateurDepot extends JpaRepository<Utilisateur, Long> {

    /** Les adresses sont enregistrees en minuscules : on cherche de meme. */
    Optional<Utilisateur> findByEmail(String email);

    boolean existsBySuperAdminTrue();
}
