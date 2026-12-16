package fr.erpmaison.service;

import fr.erpmaison.domaine.JetonCompte;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.TypeJeton;
import fr.erpmaison.domaine.Utilisateur;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Les invitations : une personne ajoutee a une organisation recoit un e-mail
 * avec un lien, valable 7 jours, pour choisir son mot de passe.
 *
 * <p>Si l'envoi d'e-mails n'est pas configure, le lien est rendu a
 * l'administrateur, qui le transmet lui-meme (WhatsApp, SMS...).</p>
 */
@Service
public class InvitationService {

    private final JetonService jetons;
    private final CourrielService courriel;
    private final LiensPublics liens;
    private final CompteService comptes;
    private final JournalService journal;

    public InvitationService(JetonService jetons, CourrielService courriel, LiensPublics liens,
                             CompteService comptes, JournalService journal) {
        this.jetons = jetons;
        this.courriel = courriel;
        this.liens = liens;
        this.comptes = comptes;
        this.journal = journal;
    }

    /**
     * Le resultat d'une invitation. lienATransmettre n'est rempli que si
     * l'e-mail n'est pas parti : l'administrateur doit alors l'envoyer lui-meme.
     */
    public record Invitation(String email, boolean envoyee, String lienATransmettre) {
    }

    /** Envoie (ou renvoie) l'invitation. Un nouvel envoi rend le lien precedent inutilisable. */
    @Transactional
    public Invitation inviter(Utilisateur invite, Organisation organisation, String auteur) {
        String lien = liens.vers("/invitation/" + jetons.emettre(invite, TypeJeton.INVITATION));
        String texte = "Bonjour " + invite.getNom() + ",\n\n"
                + "Vous êtes invité(e) à rejoindre « " + organisation.getNom() + " » sur l'ERP maison.\n"
                + "Choisissez votre mot de passe en ouvrant ce lien (valable 7 jours) :\n\n"
                + lien + "\n\n"
                + "Votre identifiant de connexion sera cette adresse e-mail : " + invite.getEmail() + "\n\n"
                + "Si vous ne vous attendiez pas à cette invitation, ignorez simplement ce message.";
        boolean envoyee = courriel.envoyer(invite.getEmail(),
                "Invitation à rejoindre " + organisation.getNom(), texte);
        journal.noter(organisation, auteur, "Invitation envoyée",
                invite.getEmail() + (envoyee ? "" : " (lien à transmettre à la main)"));
        return new Invitation(invite.getEmail(), envoyee, envoyee ? null : lien);
    }

    /** La personne invitee derriere ce lien (pour l'afficher sur la page). */
    @Transactional(readOnly = true)
    public Utilisateur invite(String jeton) {
        return jetons.valide(jeton, TypeJeton.INVITATION).getUtilisateur();
    }

    /** La personne a choisi son mot de passe : son compte est active, le lien ne sert plus. */
    @Transactional
    public Utilisateur accepter(String jeton, String motDePasse, String confirmation) {
        JetonCompte lien = jetons.valide(jeton, TypeJeton.INVITATION);
        Utilisateur utilisateur = lien.getUtilisateur();
        comptes.definirMotDePasse(utilisateur, motDePasse, confirmation);
        jetons.marquerUtilise(lien);
        journal.noter(null, utilisateur.getEmail(), "Compte activé", null);
        return utilisateur;
    }
}
