package fr.erpmaison.web;

import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.service.CompteService;
import fr.erpmaison.service.InvitationService;
import fr.erpmaison.service.ReinitialisationService;
import fr.erpmaison.web.formulaire.NouveauMotDePasse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Les pages ouvertes sans etre connecte, depuis un e-mail ou la page de
 * connexion :
 * <ul>
 *   <li>/invitation/{jeton} : choisir son mot de passe et activer son compte ;</li>
 *   <li>/mot-de-passe-oublie : demander un lien par e-mail ;</li>
 *   <li>/reinitialisation/{jeton} : choisir un nouveau mot de passe.</li>
 * </ul>
 * Les deux pages de choix partagent le meme gabarit, choisir-mot-de-passe.html.
 */
@Controller
public class LienParEmailController {

    private final InvitationService invitations;
    private final ReinitialisationService reinitialisations;

    public LienParEmailController(InvitationService invitations, ReinitialisationService reinitialisations) {
        this.invitations = invitations;
        this.reinitialisations = reinitialisations;
    }

    // ---------------------------------------------------------- invitation

    @GetMapping("/invitation/{jeton}")
    public String invitation(@PathVariable String jeton, Model model) {
        Utilisateur invite = invitations.invite(jeton);
        return pageDeChoix(model, invite, "/invitation/" + jeton, true);
    }

    @PostMapping("/invitation/{jeton}")
    public String accepter(@PathVariable String jeton, @ModelAttribute NouveauMotDePasse formulaire) {
        invitations.accepter(jeton, formulaire.getMotDePasse(), formulaire.getConfirmation());
        return "redirect:/connexion?active";
    }

    // ------------------------------------------------- mot de passe oublie

    @GetMapping("/mot-de-passe-oublie")
    public String motDePasseOublie() {
        return "mot-de-passe-oublie";
    }

    @PostMapping("/mot-de-passe-oublie")
    public String demander(@RequestParam(defaultValue = "") String email) {
        reinitialisations.demander(email);
        // Toujours la meme reponse : on ne revele pas si l'adresse a un compte.
        return "redirect:/mot-de-passe-oublie?envoye";
    }

    @GetMapping("/reinitialisation/{jeton}")
    public String reinitialisation(@PathVariable String jeton, Model model) {
        Utilisateur titulaire = reinitialisations.titulaire(jeton);
        return pageDeChoix(model, titulaire, "/reinitialisation/" + jeton, false);
    }

    @PostMapping("/reinitialisation/{jeton}")
    public String reinitialiser(@PathVariable String jeton, @ModelAttribute NouveauMotDePasse formulaire) {
        reinitialisations.reinitialiser(jeton, formulaire.getMotDePasse(), formulaire.getConfirmation());
        return "redirect:/connexion?reinitialise";
    }

    private String pageDeChoix(Model model, Utilisateur utilisateur, String action, boolean invitation) {
        model.addAttribute("utilisateur", utilisateur);
        model.addAttribute("action", action);
        model.addAttribute("invitation", invitation);
        model.addAttribute("formulaire", new NouveauMotDePasse());
        model.addAttribute("longueurMinimale", CompteService.LONGUEUR_MINIMALE);
        return "choisir-mot-de-passe";
    }
}
