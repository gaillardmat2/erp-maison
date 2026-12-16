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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme les services.
     *
     * @param invitations       pour les liens d'invitation
     * @param reinitialisations pour les liens « mot de passe oublie »
     */
    public LienParEmailController(InvitationService invitations, ReinitialisationService reinitialisations) {
        this.invitations = invitations;
        this.reinitialisations = reinitialisations;
    }

    // ---------------------------------------------------------- invitation

    /**
     * Ouvre le lien d'invitation : affiche la page « Choisir mon mot de passe ».
     *
     * @param jeton le jeton lu dans l'adresse
     * @param model le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (choisir-mot-de-passe.html)
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     */
    @GetMapping("/invitation/{jeton}")
    public String invitation(@PathVariable String jeton, Model model) {
        Utilisateur invite = invitations.invite(jeton);
        return pageDeChoix(model, invite, "/invitation/" + jeton, true);
    }

    /**
     * Recoit le mot de passe choisi depuis une invitation, puis envoie sur la
     * page de connexion (le « ?active » y affiche « Compte active »).
     *
     * @param jeton      le jeton lu dans l'adresse
     * @param formulaire le mot de passe et sa confirmation
     * @return une redirection vers la page de connexion
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     * @throws ErreurMetier si le mot de passe ne respecte pas les regles
     */
    @PostMapping("/invitation/{jeton}")
    public String accepter(@PathVariable String jeton, @ModelAttribute NouveauMotDePasse formulaire) {
        invitations.accepter(jeton, formulaire.getMotDePasse(), formulaire.getConfirmation());
        return "redirect:/connexion?active";
    }

    // ------------------------------------------------- mot de passe oublie

    /**
     * Affiche le formulaire « Mot de passe oublie ? ».
     *
     * @return le nom du gabarit a afficher (mot-de-passe-oublie.html)
     */
    @GetMapping("/mot-de-passe-oublie")
    public String motDePasseOublie() {
        return "mot-de-passe-oublie";
    }

    /**
     * Recoit l'adresse tapee dans « Mot de passe oublie ? » et envoie un lien
     * si elle a un compte actif.
     *
     * @param email l'adresse tapee ; chaine vide si le champ manque
     * @return une redirection vers la meme page, avec « ?envoye » pour
     *         afficher le message de confirmation
     */
    @PostMapping("/mot-de-passe-oublie")
    public String demander(@RequestParam(defaultValue = "") String email) {
        reinitialisations.demander(email);
        // Toujours la meme reponse : on ne revele pas si l'adresse a un compte.
        return "redirect:/mot-de-passe-oublie?envoye";
    }

    /**
     * Ouvre le lien de reinitialisation : affiche la page de choix d'un
     * nouveau mot de passe.
     *
     * @param jeton le jeton lu dans l'adresse
     * @param model le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (choisir-mot-de-passe.html)
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     */
    @GetMapping("/reinitialisation/{jeton}")
    public String reinitialisation(@PathVariable String jeton, Model model) {
        Utilisateur titulaire = reinitialisations.titulaire(jeton);
        return pageDeChoix(model, titulaire, "/reinitialisation/" + jeton, false);
    }

    /**
     * Recoit le nouveau mot de passe, puis envoie sur la page de connexion
     * (le « ?reinitialise » y affiche un message de confirmation).
     *
     * @param jeton      le jeton lu dans l'adresse
     * @param formulaire le mot de passe et sa confirmation
     * @return une redirection vers la page de connexion
     * @throws LienInvalide si le lien n'existe pas, a expire ou a deja servi
     * @throws ErreurMetier si le mot de passe ne respecte pas les regles
     */
    @PostMapping("/reinitialisation/{jeton}")
    public String reinitialiser(@PathVariable String jeton, @ModelAttribute NouveauMotDePasse formulaire) {
        reinitialisations.reinitialiser(jeton, formulaire.getMotDePasse(), formulaire.getConfirmation());
        return "redirect:/connexion?reinitialise";
    }

    /**
     * Prepare la page choisir-mot-de-passe.html, commune a l'invitation et a
     * la reinitialisation.
     *
     * @param model       le modele de la page, que l'on remplit
     * @param utilisateur la personne dont on choisit le mot de passe
     * @param action      l'adresse a laquelle le formulaire sera envoye
     * @param invitation  true pour une invitation, false pour une
     *                    reinitialisation (change les textes de la page)
     * @return le nom du gabarit a afficher (choisir-mot-de-passe.html)
     */
    private String pageDeChoix(Model model, Utilisateur utilisateur, String action, boolean invitation) {
        model.addAttribute("utilisateur", utilisateur);
        model.addAttribute("action", action);
        model.addAttribute("invitation", invitation);
        model.addAttribute("formulaire", new NouveauMotDePasse());
        model.addAttribute("longueurMinimale", CompteService.LONGUEUR_MINIMALE);
        return "choisir-mot-de-passe";
    }
}
