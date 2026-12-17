package fr.erpmaison.web;

import fr.erpmaison.domaine.ConversationIa;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AtelierIaService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Les pages de l'Atelier IA (/atelier) : creer une app du Studio en discutant
 * avec Claude, avec l'aperçu de l'app a cote. Reserve aux proprietaires et
 * administrateurs, comme la creation d'apps dans le Studio.
 *
 * <ul>
 *   <li>GET  /atelier                         : les conversations, et le champ « Décrivez votre app » ;</li>
 *   <li>POST /atelier                         : commence une conversation ;</li>
 *   <li>GET  /atelier/{id}                    : la conversation et l'aperçu ;</li>
 *   <li>POST /atelier/{id}/messages (JSON)    : envoie un message a Claude, renvoie les bulles ;</li>
 *   <li>GET  /atelier/{id}/etat (JSON)        : les bulles actuelles (relues apres une panne) ;</li>
 *   <li>POST /atelier/{id}/publication        : publie l'app ;</li>
 *   <li>POST /atelier/{id}/abandon            : efface la conversation (et l'app si brouillon).</li>
 * </ul>
 */
@Controller
@RequestMapping("/atelier")
public class AtelierIaController {

    /**
     * Le message envoye par la page (JSON).
     *
     * @param texte ce que la personne a ecrit
     */
    public record Message(String texte) {
    }

    private final Droits droits;
    private final AtelierIaService atelier;

    /**
     * Prepare le controleur.
     *
     * @param droits  pour retrouver l'administrateur connecte
     * @param atelier l'Atelier IA
     */
    public AtelierIaController(Droits droits, AtelierIaService atelier) {
        this.droits = droits;
        this.atelier = atelier;
    }

    /**
     * La page d'accueil de l'Atelier : les conversations de la personne et le
     * champ pour en commencer une. Sans cle d'API, explique comment l'activer.
     *
     * @param compte la personne connectee
     * @param model  le modele de la page
     * @return le gabarit atelier/liste.html
     */
    @GetMapping
    public String accueil(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre admin = droits.administrateur(compte);
        model.addAttribute("conversations", atelier.conversations(admin));
        model.addAttribute("configure", atelier.estConfigure());
        return "atelier/liste";
    }

    /**
     * Commence une conversation, puis ouvre sa page : c'est elle qui envoie le
     * premier message a Claude (la personne le voit « reflechir »).
     *
     * @param compte  la personne connectee
     * @param demande ce que la personne veut construire
     * @param flash   pour passer le premier message a la page suivante
     * @return la redirection vers la conversation
     */
    @PostMapping
    public String commencer(@AuthenticationPrincipal CompteConnecte compte, @RequestParam String demande,
                            RedirectAttributes flash) {
        ConversationIa conversation = atelier.commencer(droits.administrateur(compte), demande);
        flash.addFlashAttribute("aEnvoyer", demande.trim());
        return "redirect:/atelier/" + conversation.getId();
    }

    /**
     * La page d'une conversation : les bulles a gauche, l'aperçu de l'app a droite.
     *
     * @param compte la personne connectee
     * @param id     le numero de la conversation
     * @param model  le modele de la page
     * @return le gabarit atelier/conversation.html
     */
    @GetMapping("/{id}")
    public String conversation(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id, Model model) {
        ConversationIa conversation = atelier.conversation(droits.administrateur(compte), id);
        model.addAttribute("conversation", conversation);
        model.addAttribute("etat", atelier.etat(conversation));
        model.addAttribute("configure", atelier.estConfigure());
        return "atelier/conversation";
    }

    /**
     * Envoie un message a Claude et attend qu'il ait fini (souvent 10 a 40
     * secondes : il construit l'app pendant ce temps).
     *
     * @param compte  la personne connectee
     * @param id      le numero de la conversation
     * @param message le message (JSON : { "texte": "..." })
     * @return l'etat de la conversation (bulles, numero de l'app), en JSON ;
     *         une erreur revient en JSON { erreur, message } (GestionErreurs)
     */
    @PostMapping("/{id}/messages")
    @ResponseBody
    public AtelierIaService.Etat envoyer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                        @RequestBody(required = false) Message message) {
        // Un corps vide (« null ») donne un message vide, refuse par le service avec une phrase claire.
        return atelier.envoyer(droits.administrateur(compte), id, message == null ? null : message.texte());
    }

    /**
     * Ou en est la conversation (bulles, numero de l'app), en JSON : la page le
     * relit apres une panne, pour montrer ce que Claude a deja fait.
     *
     * @param compte la personne connectee
     * @param id     le numero de la conversation
     * @return l'etat de la conversation
     */
    @GetMapping("/{id}/etat")
    @ResponseBody
    public AtelierIaService.Etat etat(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id) {
        return atelier.etat(atelier.conversation(droits.administrateur(compte), id));
    }

    /**
     * Publie l'app construite et ouvre-la dans le Studio.
     *
     * @param compte         la personne connectee
     * @param id             le numero de la conversation
     * @param garderExemples present (case cochee) pour garder les fiches d'exemple
     * @param flash          pour le message de confirmation
     * @return la redirection vers l'app publiee
     */
    @PostMapping("/{id}/publication")
    public String publier(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                          @RequestParam(required = false) String garderExemples, RedirectAttributes flash) {
        StudioApp app = atelier.publier(droits.administrateur(compte), id, garderExemples != null);
        flash.addFlashAttribute("info", "App « " + app.getNom() + " » publiée : elle est maintenant dans le Studio.");
        return "redirect:/studio/apps/" + app.getId();
    }

    /**
     * Abandonne la conversation (et son app, si elle n'est pas publiee).
     *
     * @param compte la personne connectee
     * @param id     le numero de la conversation
     * @param flash  pour le message de confirmation
     * @return la redirection vers l'accueil de l'Atelier
     */
    @PostMapping("/{id}/abandon")
    public String abandonner(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                             RedirectAttributes flash) {
        atelier.abandonner(droits.administrateur(compte), id);
        flash.addFlashAttribute("info", "Conversation effacée.");
        return "redirect:/atelier";
    }
}
