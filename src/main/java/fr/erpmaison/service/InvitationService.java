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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param jetons   pour fabriquer et verifier les liens
     * @param courriel pour envoyer l'e-mail
     * @param liens    pour construire l'adresse complete du lien
     * @param comptes  pour enregistrer le mot de passe choisi
     * @param journal  pour noter les invitations et activations
     */
    public InvitationService(JetonService jetons, CourrielService courriel, LiensPublics liens,
                             CompteService comptes, JournalService journal) {
        this.jetons = jetons;
        this.courriel = courriel;
        this.liens = liens;
        this.comptes = comptes;
        this.journal = journal;
    }

    /**
     * Le resultat d'une invitation (un « record » : une petite classe qui ne
     * fait que porter des valeurs, avec ses accesseurs generes par Java).
     *
     * @param email            l'adresse de la personne invitee
     * @param envoyee          true si l'e-mail est parti
     * @param lienATransmettre le lien a transmettre a la main ; rempli seulement
     *                         si l'e-mail n'est pas parti, null sinon
     */
    public record Invitation(String email, boolean envoyee, String lienATransmettre) {
    }

    /**
     * Envoie (ou renvoie) l'invitation par e-mail et le note dans le journal.
     * Un nouvel envoi rend le lien precedent inutilisable.
     *
     * @param invite       le compte de la personne invitee
     * @param organisation l'organisation qu'elle est invitee a rejoindre
     * @param auteur       qui envoie l'invitation (son adresse e-mail), pour le journal
     * @return le resultat : e-mail parti ou non, et sinon le lien a transmettre
     */
    @Transactional
    public Invitation inviter(Utilisateur invite, Organisation organisation, String auteur) {
        String jeton = jetons.emettre(invite, TypeJeton.INVITATION);
        String lien = liens.vers("/invitation/" + jeton);
        String texte = "Bonjour " + invite.getNom() + ",\n\n"
                + "Vous êtes invité(e) à rejoindre « " + organisation.getNom() + " » sur l'ERP maison.\n"
                + "Choisissez votre mot de passe en ouvrant ce lien (valable 7 jours) :\n\n"
                + lien + "\n\n"
                + "Votre identifiant de connexion sera cette adresse e-mail : " + invite.getEmail() + "\n\n"
                + "Si vous ne vous attendiez pas à cette invitation, ignorez simplement ce message.";
        boolean envoyee = courriel.envoyer(invite.getEmail(),
                "Invitation à rejoindre " + organisation.getNom(), texte);
        if (envoyee) {
            // Seul un lien parti par e-mail prouvera l'adresse (connexion unique).
            jetons.noterEnvoiParEmail(jeton, TypeJeton.INVITATION);
        }
        journal.noter(organisation, auteur, "Invitation envoyée",
                invite.getEmail() + (envoyee ? "" : " (lien à transmettre à la main)"));
        return new Invitation(invite.getEmail(), envoyee, envoyee ? null : lien);
    }

    /**
     * Retrouve la personne invitee derriere ce lien (pour afficher son nom et
     * son adresse sur la page « Choisir mon mot de passe »).
     *
     * @param jeton le jeton lu dans l'adresse du lien
     * @return le compte de la personne invitee
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     */
    @Transactional(readOnly = true)
    public Utilisateur invite(String jeton) {
        return jetons.valide(jeton, TypeJeton.INVITATION).getUtilisateur();
    }

    /**
     * La personne a choisi son mot de passe : il est enregistre, le lien ne
     * sert plus, et l'activation est notee dans le journal.
     *
     * @param jeton        le jeton lu dans l'adresse du lien
     * @param motDePasse   le mot de passe choisi
     * @param confirmation le meme mot de passe, tape une seconde fois
     * @return le compte, desormais avec son propre mot de passe
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     * @throws ErreurMetier si le mot de passe est trop court ou si les deux
     *         saisies different
     */
    @Transactional
    public Utilisateur accepter(String jeton, String motDePasse, String confirmation) {
        JetonCompte lien = jetons.valide(jeton, TypeJeton.INVITATION);
        Utilisateur utilisateur = lien.getUtilisateur();
        comptes.definirMotDePasse(utilisateur, motDePasse, confirmation);
        jetons.consommer(lien);
        journal.noter(null, utilisateur.getEmail(), "Compte activé", null);
        return utilisateur;
    }
}
