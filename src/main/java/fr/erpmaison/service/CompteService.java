package fr.erpmaison.service;

import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.erreur.ErreurMetier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Locale;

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

    /** Les caracteres des chaines tirees au hasard (sans 0, O, 1, l, I, i, o). */
    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom HASARD = new SecureRandom();

    /** Longueur minimale d'un mot de passe choisi par la personne. */
    public static final int LONGUEUR_MINIMALE = 10;

    private final UtilisateurDepot utilisateurs;
    private final PasswordEncoder chiffreur;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param utilisateurs le depot des comptes
     * @param chiffreur    l'outil qui chiffre les mots de passe (BCrypt)
     */
    public CompteService(UtilisateurDepot utilisateurs, PasswordEncoder chiffreur) {
        this.utilisateurs = utilisateurs;
        this.chiffreur = chiffreur;
    }

    /**
     * Le resultat de {@link #trouverOuCreer}.
     *
     * @param utilisateur le compte trouve ou cree
     * @param nouveau     true s'il vient d'etre cree (il faut alors l'inviter),
     *                    false s'il existait deja
     */
    public record CompteTrouve(Utilisateur utilisateur, boolean nouveau) {
    }

    /**
     * Retrouve le compte de cette adresse, ou le cree s'il n'existe pas. Un
     * compte cree ici recoit un mot de passe tire au hasard, que personne ne
     * connait, et est marque « mot de passe provisoire » : il attend que la
     * personne choisisse le sien grace a l'invitation.
     *
     * @param email l'adresse e-mail (nettoyee : espaces, majuscules)
     * @param nom   le nom de la personne, utilise seulement si le compte est cree
     * @return le compte, et s'il vient d'etre cree
     */
    @Transactional
    public CompteTrouve trouverOuCreer(String email, String nom) {
        String adresse = email.trim().toLowerCase(Locale.ROOT);
        return utilisateurs.findByEmail(adresse)
                .map(existant -> new CompteTrouve(existant, false))
                .orElseGet(() -> {
                    Utilisateur nouveau = new Utilisateur(adresse, nom, chiffreur.encode(auHasard(32)));
                    nouveau.setMotDePasseProvisoire(true);
                    return new CompteTrouve(utilisateurs.save(nouveau), true);
                });
    }

    /**
     * Page « Mon compte » : remplace le mot de passe, apres avoir verifie que
     * la personne connait l'actuel.
     *
     * @param utilisateur  le compte connecte, relu en base
     * @param actuel       le mot de passe actuel, tape par la personne
     * @param nouveau      le nouveau mot de passe
     * @param confirmation le nouveau mot de passe, tape une seconde fois
     * @throws ErreurMetier si le mot de passe actuel est faux, si le nouveau
     *         est identique a l'actuel, trop court, ou si les deux saisies different
     */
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
     * mot de passe oublie). Les regles sont ecrites ici, une seule fois. Le
     * mot de passe n'est plus provisoire ensuite.
     *
     * @param utilisateur  le compte a modifier
     * @param nouveau      le mot de passe choisi
     * @param confirmation le meme mot de passe, tape une seconde fois
     * @throws ErreurMetier si le mot de passe fait moins de
     *         {@link #LONGUEUR_MINIMALE} caracteres ou si les deux saisies different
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

    /**
     * Tire une chaine au hasard, sans caracteres qu'on confond (0/O, 1/l/I).
     *
     * @param longueur le nombre de caracteres voulus
     * @return la chaine tiree au hasard
     */
    public static String auHasard(int longueur) {
        StringBuilder mot = new StringBuilder();
        for (int i = 0; i < longueur; i++) {
            mot.append(ALPHABET.charAt(HASARD.nextInt(ALPHABET.length())));
        }
        return mot.toString();
    }
}
