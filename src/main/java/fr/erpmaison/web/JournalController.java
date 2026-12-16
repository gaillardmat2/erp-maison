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

    public JournalController(Droits droits, JournalService journal) {
        this.droits = droits;
        this.journal = journal;
    }

    @GetMapping("/journal")
    public String journal(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.administrateur(compte);
        model.addAttribute("evenements", journal.derniers(moi.getOrganisation()));
        return "journal";
    }
}
