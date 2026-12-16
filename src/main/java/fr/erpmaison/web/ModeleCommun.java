package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

/**
 * Ce que toutes les pages recoivent, sans que chaque page ait a le demander :
 * la personne connectee, son organisation courante et la liste de ses
 * organisations (pour le selecteur en haut de page).
 *
 * <ul>
 *   <li>{@code compte} : la personne connectee, ou null sur la page de connexion ;</li>
 *   <li>{@code moi} : sa ligne Membre dans l'organisation courante, ou null ;</li>
 *   <li>{@code mesOrganisations} : toutes ses organisations actives ;</li>
 *   <li>{@code cheminCourant} : l'adresse de la page, pour savoir ou l'on est.</li>
 * </ul>
 */
@ControllerAdvice
public class ModeleCommun {

    private static final Logger LOG = LoggerFactory.getLogger(ModeleCommun.class);

    private final Droits droits;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits pour retrouver le membre courant et ses organisations
     */
    public ModeleCommun(Droits droits) {
        this.droits = droits;
    }

    /**
     * Appelee par Spring avant chaque page d'un controleur : ajoute au modele
     * les valeurs listees plus haut. Une erreur ici n'empeche jamais la page
     * de s'afficher.
     *
     * @param compte  la personne connectee, fournie par Spring ; null si
     *                personne n'est connecte
     * @param requete la requete en cours (pour connaitre son adresse)
     * @param model   le modele de la page, que l'on remplit
     */
    @ModelAttribute
    public void remplir(@AuthenticationPrincipal CompteConnecte compte, HttpServletRequest requete, Model model) {
        model.addAttribute("cheminCourant", requete.getRequestURI());
        model.addAttribute("compte", compte);
        if (compte == null) {
            return;
        }
        try {
            Membre moi = droits.membreCourantOuRien(compte);
            List<Membre> mesOrganisations = droits.organisationsDe(compte);
            model.addAttribute("moi", moi);
            model.addAttribute("mesOrganisations", mesOrganisations);
        } catch (RuntimeException erreur) {
            // La page s'affichera sans selecteur d'organisation plutot que de
            // ne pas s'afficher du tout.
            LOG.warn("Modèle commun incomplet : {}", erreur.getMessage());
        }
    }
}
