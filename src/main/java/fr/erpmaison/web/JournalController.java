package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.JournalService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Le journal de l'organisation courante. Reserve aux administrateurs. */
@Controller
public class JournalController {

    private final Droits droits;
    private final JournalService journal;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits  pour verifier que la personne est administratrice
     * @param journal pour lire les evenements
     */
    public JournalController(Droits droits, JournalService journal) {
        this.droits = droits;
        this.journal = journal;
    }

    /**
     * Affiche les 200 derniers evenements de l'organisation courante.
     *
     * @param compte la personne connectee
     * @param model  le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (journal.html)
     * @throws AccesRefuse si la personne n'administre pas l'organisation courante
     */
    @GetMapping("/journal")
    public String journal(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.administrateur(compte);
        model.addAttribute("evenements", journal.derniers(moi.getOrganisation()));
        return "journal";
    }
}
