package fr.erpmaison.service;

import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.erreur.ErreurMetier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

/**
 * Les comptes : creation, et les regles d'un mot de passe.
 *
 * <p>Un compte cree par un administrateur n'a pas de mot de passe connu : il
 * en recoit un tire au hasard, que personne ne voit. La personne choisit le
 * sien grace au lien de l'invitation (InvitationService). Tant qu'elle ne l'a
 * pas fait, {@code motDePasseProvisoire} vaut true : l'invitation est « en
 * attente ».</p>
 */
@Service
public class CompteService {

    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom HASARD = new SecureRandom();

    /** Longueur minimale d'un mot de passe choisi par la personne. */
    public static final int LONGUEUR_MINIMALE = 10;

    private final UtilisateurDepot utilisateurs;
    private final PasswordEncoder chiffreur;

    public CompteService(UtilisateurDepot utilisateurs, PasswordEncoder chiffreur) {
        this.utilisateurs = utilisateurs;
        this.chiffreur = chiffreur;
    }

    /** Le compte trouve ou cree ; nouveau vaut true s'il vient d'etre cree (il faut l'inviter). */
    public record CompteTrouve(Utilisateur utilisateur, boolean nouveau) {
    }

    /** Retrouve le compte de cette adresse, ou le cree, en attente d'invitation. */
    @Transactional
    public CompteTrouve trouverOuCreer(String email, String nom) {
        String adresse = email.trim().toLowerCase();
        return utilisateurs.findByEmail(adresse)
                .map(existant -> new CompteTrouve(existant, false))
                .orElseGet(() -> {
                    Utilisateur nouveau = new Utilisateur(adresse, nom, chiffreur.encode(auHasard(32)));
                    nouveau.setMotDePasseProvisoire(true);
                    return new CompteTrouve(utilisateurs.save(nouveau), true);
                });
    }

    /** « Mon compte » : remplace le mot de passe, apres avoir verifie l'actuel. */
    @Transactional
    public void changerMotDePasse(Utilisateur utilisateur, String actuel, String nouveau, String confirmation) {
        if (actuel == null || !chiffreur.matches(actuel, utilisateur.getMotDePasse())) {
            throw new ErreurMetier("Le mot de passe actuel n'est pas le bon.");
        }
        if (nouveau != null && nouveau.equals(actuel)) {
            throw new ErreurMetier("Choisissez un mot de passe différent de l'actuel.");
        }
        definirMotDePasse(utilisateur, nouveau, confirmation);
    }

    /**
     * Enregistre un mot de passe choisi par la personne (Mon compte, invitation,
     * mot de passe oublie). Les regles sont ecrites ici, une seule fois.
     */
    @Transactional
    public void definirMotDePasse(Utilisateur utilisateur, String nouveau, String confirmation) {
        if (nouveau == null || nouveau.length() < LONGUEUR_MINIMALE) {
            throw new ErreurMetier("Le mot de passe doit faire au moins " + LONGUEUR_MINIMALE + " caractères.");
        }
        if (!nouveau.equals(confirmation)) {
            throw new ErreurMetier("Les deux saisies du mot de passe sont différentes.");
        }
        utilisateur.setMotDePasse(chiffreur.encode(nouveau));
        utilisateur.setMotDePasseProvisoire(false);
        utilisateurs.save(utilisateur);
    }

    /** Une chaine tiree au hasard, sans caracteres qu'on confond (0/O, 1/l/I). */
    public static String auHasard(int longueur) {
        StringBuilder mot = new StringBuilder();
        for (int i = 0; i < longueur; i++) {
            mot.append(ALPHABET.charAt(HASARD.nextInt(ALPHABET.length())));
        }
        return mot.toString();
    }
}
