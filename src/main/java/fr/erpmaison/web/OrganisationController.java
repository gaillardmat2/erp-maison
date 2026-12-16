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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme le service.
     *
     * @param organisations le service des organisations
     */
    public OrganisationController(OrganisationService organisations) {
        this.organisations = organisations;
    }

    /**
     * Affiche toutes les organisations, avec leur nombre de membres.
     * La {@code LinkedHashMap} garde l'ordre alphabetique de la liste.
     *
     * @param model le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (organisations/liste.html)
     */
    @GetMapping
    public String liste(Model model) {
        Map<Organisation, Long> avecMembres = new LinkedHashMap<>();
        for (Organisation organisation : organisations.toutes()) {
            avecMembres.put(organisation, organisations.nombreDeMembres(organisation));
        }
        model.addAttribute("organisations", avecMembres);
        return "organisations/liste";
    }

    /**
     * Affiche le formulaire « Nouvelle organisation », vide.
     *
     * @param model le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (organisations/nouvelle.html)
     */
    @GetMapping("/nouvelle")
    public String formulaire(Model model) {
        model.addAttribute("formulaire", new NouvelleOrganisation());
        return "organisations/nouvelle";
    }

    /**
     * Recoit le formulaire « Nouvelle organisation ». Si un champ est mal
     * rempli, la page est reaffichee avec les messages ; sinon l'organisation
     * est creee et on revient a la liste, avec le message d'invitation.
     *
     * @param compte     le super-administrateur connecte
     * @param formulaire les champs remplis
     * @param erreurs    les erreurs trouvees par la validation du formulaire
     * @param flash      pour les messages affiches apres la redirection
     * @return la page du formulaire (erreurs) ou une redirection vers la liste
     */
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
        Flash.invitation(flash, creation.invitation());
        return "redirect:/organisations";
    }

    /**
     * Recoit le bouton « Desactiver » / « Reactiver » d'une organisation.
     *
     * @param compte le super-administrateur connecte
     * @param id     l'identifiant de l'organisation, lu dans l'adresse
     * @param flash  pour le message affiche apres la redirection
     * @return une redirection vers la liste
     * @throws Introuvable si aucune organisation n'a cet identifiant
     */
    @PostMapping("/{id}/activation")
    public String basculer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                           RedirectAttributes flash) {
        Organisation organisation = organisations.basculer(id, compte.getEmail());
        flash.addFlashAttribute("info", organisation.getNom()
                + (organisation.isActive() ? " est réactivée." : " est désactivée."));
        return "redirect:/organisations";
    }
}
