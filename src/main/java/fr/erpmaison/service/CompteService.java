package fr.erpmaison.service;

import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.erreur.ErreurMetier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

/**
 * Les comptes : creation, mot de passe provisoire, changement de mot de passe.
 */
@Service
public class CompteService {

    /** Sans 0/O ni 1/l/I : un mot de passe dicte ou recopie sans confusion. */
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

    /**
     * Le resultat d'une recherche ou creation de compte. motDePasseProvisoire
     * n'est rempli que si le compte vient d'etre cree : c'est la seule fois
     * ou on le connait en clair, il faut le communiquer a la personne.
     */
    public record CompteTrouve(Utilisateur utilisateur, String motDePasseProvisoire) {
    }

    /** Retrouve le compte de cette adresse, ou le cree avec un mot de passe provisoire. */
    @Transactional
    public CompteTrouve trouverOuCreer(String email, String nom) {
        String adresse = email.trim().toLowerCase();
        return utilisateurs.findByEmail(adresse)
                .map(existant -> new CompteTrouve(existant, null))
                .orElseGet(() -> {
                    String provisoire = motDePasseAuHasard();
                    Utilisateur nouveau = new Utilisateur(adresse, nom, chiffreur.encode(provisoire));
                    nouveau.setMotDePasseProvisoire(true);
                    return new CompteTrouve(utilisateurs.save(nouveau), provisoire);
                });
    }

    /** Remplace le mot de passe, apres avoir verifie l'actuel. */
    @Transactional
    public void changerMotDePasse(Utilisateur utilisateur, String actuel, String nouveau, String confirmation) {
        if (!chiffreur.matches(actuel, utilisateur.getMotDePasse())) {
            throw new ErreurMetier("Le mot de passe actuel n'est pas le bon.");
        }
        if (nouveau == null || nouveau.length() < LONGUEUR_MINIMALE) {
            throw new ErreurMetier("Le nouveau mot de passe doit faire au moins "
                    + LONGUEUR_MINIMALE + " caractères.");
        }
        if (!nouveau.equals(confirmation)) {
            throw new ErreurMetier("Les deux saisies du nouveau mot de passe sont différentes.");
        }
        if (nouveau.equals(actuel)) {
            throw new ErreurMetier("Choisissez un mot de passe différent de l'actuel.");
        }
        utilisateur.setMotDePasse(chiffreur.encode(nouveau));
        utilisateur.setMotDePasseProvisoire(false);
        utilisateurs.save(utilisateur);
    }

    /** Un mot de passe de 12 caracteres, tire au hasard. */
    public static String motDePasseAuHasard() {
        StringBuilder mot = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            mot.append(ALPHABET.charAt(HASARD.nextInt(ALPHABET.length())));
        }
        return mot.toString();
    }
}
