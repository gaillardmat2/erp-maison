package fr.erpmaison.service;

import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.JetonCompte;
import fr.erpmaison.domaine.TypeJeton;
import fr.erpmaison.domaine.Utilisateur;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param utilisateurs le depot des comptes
     * @param jetons       pour fabriquer et verifier les liens
     * @param courriel     pour envoyer l'e-mail
     * @param liens        pour construire l'adresse complete du lien
     * @param comptes      pour enregistrer le nouveau mot de passe
     * @param journal      pour noter les reinitialisations
     */
    public ReinitialisationService(UtilisateurDepot utilisateurs, JetonService jetons, CourrielService courriel,
                                   LiensPublics liens, CompteService comptes, JournalService journal) {
        this.utilisateurs = utilisateurs;
        this.jetons = jetons;
        this.courriel = courriel;
        this.liens = liens;
        this.comptes = comptes;
        this.journal = journal;
    }

    /**
     * Envoie un lien de reinitialisation si l'adresse a un compte actif. Ne
     * dit jamais si c'est le cas (rien n'est renvoye, aucune erreur n'est
     * levee) : chaque cas est seulement ecrit dans les journaux du serveur.
     *
     * @param email l'adresse tapee dans le formulaire ; peut etre null
     */
    @Transactional
    public void demander(String email) {
        String adresse = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        Utilisateur utilisateur = utilisateurs.findByEmail(adresse).orElse(null);
        if (utilisateur == null || !utilisateur.isActif()) {
            LOG.info("Mot de passe oublié : aucun compte actif pour {}", adresse);
            return;
        }
        if (jetons.envoyeIlYaPeu(utilisateur, TypeJeton.REINITIALISATION)) {
            LOG.info("Mot de passe oublié : demande trop rapprochée pour {}", adresse);
            return;
        }
        String jeton = jetons.emettre(utilisateur, TypeJeton.REINITIALISATION);
        String lien = liens.vers("/reinitialisation/" + jeton);
        String texte = "Bonjour " + utilisateur.getNom() + ",\n\n"
                + "Pour choisir un nouveau mot de passe, ouvrez ce lien (valable 1 heure) :\n\n"
                + lien + "\n\n"
                + "Si vous n'avez rien demandé, ignorez ce message : votre mot de passe actuel reste valable.";
        if (courriel.envoyer(utilisateur.getEmail(), "Votre nouveau mot de passe", texte)) {
            // Suivre ce lien prouvera l'adresse (connexion unique).
            jetons.noterEnvoiParEmail(jeton, TypeJeton.REINITIALISATION);
        } else {
            LOG.warn("Mot de passe oublié : e-mail non envoyé à {}. Lien : {}", adresse, lien);
        }
    }

    /**
     * Pour la page de choix du mot de passe : verifie que le lien marche
     * encore et dit a qui il appartient.
     *
     * @param jeton le jeton lu dans l'adresse du lien
     * @return le compte dont on va changer le mot de passe
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     */
    @Transactional(readOnly = true)
    public Utilisateur titulaire(String jeton) {
        return jetons.valide(jeton, TypeJeton.REINITIALISATION).getUtilisateur();
    }

    /**
     * Enregistre le nouveau mot de passe, rend le lien inutilisable et le
     * note dans le journal de la plateforme.
     *
     * @param jeton        le jeton lu dans l'adresse du lien
     * @param motDePasse   le nouveau mot de passe
     * @param confirmation le meme mot de passe, tape une seconde fois
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     * @throws ErreurMetier si le mot de passe est trop court ou si les deux
     *         saisies different
     */
    @Transactional
    public void reinitialiser(String jeton, String motDePasse, String confirmation) {
        JetonCompte lien = jetons.valide(jeton, TypeJeton.REINITIALISATION);
        Utilisateur utilisateur = lien.getUtilisateur();
        comptes.definirMotDePasse(utilisateur, motDePasse, confirmation);
        jetons.consommer(lien);
        journal.noter(null, utilisateur.getEmail(), "Mot de passe réinitialisé", null);
    }
}
