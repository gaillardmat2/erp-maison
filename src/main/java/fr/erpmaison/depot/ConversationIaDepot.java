package fr.erpmaison.depot;

import fr.erpmaison.domaine.ConversationIa;
import fr.erpmaison.domaine.Membre;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Les conversations de l'Atelier IA (table atelier_ia).
 */
public interface ConversationIaDepot extends JpaRepository<ConversationIa, Long> {

    /**
     * Les 30 conversations les plus recentes d'une personne.
     *
     * @param membre la personne (dans une organisation)
     * @return ses conversations, les plus recentes d'abord
     */
    List<ConversationIa> findTop30ByMembreOrderByModifieLeDesc(Membre membre);

    /**
     * Une conversation, seulement si elle appartient a cette personne.
     *
     * @param id     le numero de la conversation
     * @param membre la personne
     * @return la conversation, ou rien si elle n'existe pas ou est a quelqu'un d'autre
     */
    Optional<ConversationIa> findByIdAndMembre(Long id, Membre membre);
}
