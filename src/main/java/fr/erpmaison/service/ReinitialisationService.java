package fr.erpmaison.service;

import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.JetonCompte;
import fr.erpmaison.domaine.TypeJeton;
import fr.erpmaison.domaine.Utilisateur;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * « Mot de passe oublie ? » : un lien valable 1 heure, envoye par e-mail.
 *
 * <p>Trois precautions :</p>
 * <ul>
 *   <li>la page repond toujours la meme chose, que l'adresse ait un compte ou
 *       non : on ne revele pas qui est inscrit ;</li>
 *   <li>une seule demande toutes les deux minutes par compte, pour qu'on ne
 *       puisse pas inonder quelqu'un d'e-mails ;</li>
 *   <li>sans envoi d'e-mails configure, le lien n'est ecrit que dans les
 *       journaux du serveur — jamais a l'ecran, puisque n'importe qui peut
 *       remplir ce formulaire.</li>
 * </ul>
 */
@Service
public class ReinitialisationService {

    private static final Logger LOG = LoggerFactory.getLogger(ReinitialisationService.class);

    private final UtilisateurDepot utilisateurs;
    private final JetonService jetons;
    private final CourrielService courriel;
    private final LiensPublics liens;
    private final CompteService comptes;
    private final JournalService journal;

    public ReinitialisationService(UtilisateurDepot utilisateurs, JetonService jetons, CourrielService courriel,
                                   LiensPublics liens, CompteService comptes, JournalService journal) {
        this.utilisateurs = utilisateurs;
        this.jetons = jetons;
        this.courriel = courriel;
        this.liens = liens;
        this.comptes = comptes;
        this.journal = journal;
    }

    /** Envoie un lien si l'adresse a un compte actif. Ne dit jamais si c'est le cas. */
    @Transactional
    public void demander(String email) {
        String adresse = email == null ? "" : email.trim().toLowerCase();
        Utilisateur utilisateur = utilisateurs.findByEmail(adresse).orElse(null);
        if (utilisateur == null || !utilisateur.isActif()) {
            LOG.info("Mot de passe oublié : aucun compte actif pour {}", adresse);
            return;
        }
        if (jetons.envoyeIlYaPeu(utilisateur, TypeJeton.REINITIALISATION)) {
            LOG.info("Mot de passe oublié : demande trop rapprochée pour {}", adresse);
            return;
        }
        String lien = liens.vers("/reinitialisation/" + jetons.emettre(utilisateur, TypeJeton.REINITIALISATION));
        String texte = "Bonjour " + utilisateur.getNom() + ",\n\n"
                + "Pour choisir un nouveau mot de passe, ouvrez ce lien (valable 1 heure) :\n\n"
                + lien + "\n\n"
                + "Si vous n'avez rien demandé, ignorez ce message : votre mot de passe actuel reste valable.";
        if (!courriel.envoyer(utilisateur.getEmail(), "Votre nouveau mot de passe", texte)) {
            LOG.warn("Mot de passe oublié : e-mail non envoyé à {}. Lien : {}", adresse, lien);
        }
    }

    /** La page de choix du mot de passe : verifie que le lien marche encore. */
    @Transactional(readOnly = true)
    public Utilisateur titulaire(String jeton) {
        return jetons.valide(jeton, TypeJeton.REINITIALISATION).getUtilisateur();
    }

    @Transactional
    public void reinitialiser(String jeton, String motDePasse, String confirmation) {
        JetonCompte lien = jetons.valide(jeton, TypeJeton.REINITIALISATION);
        Utilisateur utilisateur = lien.getUtilisateur();
        comptes.definirMotDePasse(utilisateur, motDePasse, confirmation);
        jetons.marquerUtilise(lien);
        journal.noter(null, utilisateur.getEmail(), "Mot de passe réinitialisé", null);
    }
}
