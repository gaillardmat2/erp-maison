package fr.erpmaison.web;

import fr.erpmaison.service.InvitationService;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Les messages affiches apres une redirection, ecrits une seule fois pour
 * toutes les pages qui invitent quelqu'un (Membres, Organisations).
 * Ils s'affichent dans le fragment « messages » de fragments/page.html.
 */
public final class Flash {

    private Flash() {
    }

    /** « Invitation envoyée à ... », ou le lien a transmettre si l'e-mail n'est pas parti. */
    public static void invitation(RedirectAttributes flash, InvitationService.Invitation invitation) {
        if (invitation == null) {
            return;
        }
        flash.addFlashAttribute("invitationEmail", invitation.email());
        flash.addFlashAttribute("invitationEnvoyee", invitation.envoyee());
        flash.addFlashAttribute("invitationLien", invitation.lienATransmettre());
    }
}
