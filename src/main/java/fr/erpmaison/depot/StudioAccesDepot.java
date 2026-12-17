package fr.erpmaison.depot;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.StudioAcces;
import fr.erpmaison.domaine.StudioApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Les acces particuliers aux apps du Studio. Spring ecrit lui-meme chaque
 * requete a partir du nom de la methode.
 */
public interface StudioAccesDepot extends JpaRepository<StudioAcces, Long> {

    /**
     * L'acces particulier d'une personne a une app.
     *
     * @param app    l'app
     * @param membre la personne
     * @return son acces particulier, s'il existe
     */
    Optional<StudioAcces> findByAppAndMembre(StudioApp app, Membre membre);

    /**
     * Tous les acces particuliers d'une personne (une ligne par app).
     *
     * @param membre la personne
     * @return ses acces particuliers
     */
    List<StudioAcces> findByMembre(Membre membre);

    /**
     * Tous les acces particuliers d'une app (pour la page « Qui a acces »).
     *
     * @param app l'app
     * @return ses acces particuliers
     */
    List<StudioAcces> findByApp(StudioApp app);

    /**
     * Efface les acces particuliers d'une app (avant de la supprimer).
     *
     * @param app l'app
     */
    void deleteByApp(StudioApp app);
}
