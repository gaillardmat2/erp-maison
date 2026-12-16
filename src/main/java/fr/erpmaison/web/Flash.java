package fr.erpmaison.web;

import fr.erpmaison.service.InvitationService;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Les messages affiches apres une redirection, ecrits une seule fois pour
 * toutes les pages qui invitent quelqu'un (Membres, Organisations).
 * Ils s'affichent dans le fragment « messages » de fragments/page.html.
 */
public final class Flash {

    /** Constructeur prive : cette classe ne sert que par sa methode statique. */
    private Flash() {
    }

    /**
     * Prepare le message « Invitation envoyee a ... », ou le lien a
     * transmettre si l'e-mail n'est pas parti. Ces valeurs survivent a une
     * seule redirection (« attributs flash »). Ne fait rien si personne n'a
     * ete invite.
     *
     * @param flash      les attributs flash de la requete en cours
     * @param invitation le resultat de l'invitation ; null si personne n'a ete invite
     */
    public static void invitation(RedirectAttributes flash, InvitationService.Invitation invitation) {
        if (invitation == null) {
            return;
        }
        flash.addFlashAttribute("invitationEmail", invitation.email());
        flash.addFlashAttribute("invitationEnvoyee", invitation.envoyee());
        flash.addFlashAttribute("invitationLien", invitation.lienATransmettre());
    }
}
