package fr.erpmaison.web;

import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.service.OrganisationService;
import fr.erpmaison.web.formulaire.NouvelleOrganisation;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * La plateforme : la liste des organisations, en creer, les activer.
 * Reserve au super-administrateur : ConfigSecurite bloque /organisations
 * pour tous les autres.
 */
@Controller
@RequestMapping("/organisations")
public class OrganisationController {

    private final OrganisationService organisations;

    public OrganisationController(OrganisationService organisations) {
        this.organisations = organisations;
    }

    @GetMapping
    public String liste(Model model) {
        Map<Organisation, Long> avecMembres = new LinkedHashMap<>();
        for (Organisation organisation : organisations.toutes()) {
            avecMembres.put(organisation, organisations.nombreDeMembres(organisation));
        }
        model.addAttribute("organisations", avecMembres);
        return "organisations/liste";
    }

    @GetMapping("/nouvelle")
    public String formulaire(Model model) {
        model.addAttribute("formulaire", new NouvelleOrganisation());
        return "organisations/nouvelle";
    }

    @PostMapping("/nouvelle")
    public String creer(@AuthenticationPrincipal CompteConnecte compte,
                        @Valid @ModelAttribute("formulaire") NouvelleOrganisation formulaire,
                        BindingResult erreurs, RedirectAttributes flash) {
        if (erreurs.hasErrors()) {
            return "organisations/nouvelle";
        }
        OrganisationService.Creation creation = organisations.creer(formulaire.getNom(),
                formulaire.getEmailProprietaire(), formulaire.getNomProprietaire(), compte.getEmail());
        flash.addFlashAttribute("info", "Organisation « " + creation.organisation().getNom() + " » créée.");
        if (creation.motDePasseProvisoire() != null) {
            flash.addFlashAttribute("provisoireEmail", creation.emailProprietaire());
            flash.addFlashAttribute("provisoireMotDePasse", creation.motDePasseProvisoire());
        }
        return "redirect:/organisations";
    }

    @PostMapping("/{id}/activation")
    public String basculer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                           RedirectAttributes flash) {
        Organisation organisation = organisations.basculer(id, compte.getEmail());
        flash.addFlashAttribute("info", organisation.getNom()
                + (organisation.isActive() ? " est réactivée." : " est désactivée."));
        return "redirect:/organisations";
    }
}
