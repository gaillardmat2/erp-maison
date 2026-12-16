package fr.erpmaison.web;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.MembreService;
import fr.erpmaison.web.formulaire.NouveauMembre;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Les membres de l'organisation courante. Reserve aux administrateurs.
 * Chaque methode commence par droits.administrateur(compte) : c'est la
 * verification des droits, et c'est elle qui fournit l'organisation.
 */
@Controller
@RequestMapping("/membres")
public class MembreController {

    private final Droits droits;
    private final MembreService membres;

    public MembreController(Droits droits, MembreService membres) {
        this.droits = droits;
        this.membres = membres;
    }

    @GetMapping
    public String liste(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.administrateur(compte);
        remplir(model, moi, new NouveauMembre());
        return "membres";
    }

    @PostMapping
    public String ajouter(@AuthenticationPrincipal CompteConnecte compte,
                          @Valid @ModelAttribute("formulaire") NouveauMembre formulaire,
                          BindingResult erreurs, Model model, RedirectAttributes flash) {
        Membre moi = droits.administrateur(compte);
        if (erreurs.hasErrors()) {
            remplir(model, moi, formulaire);
            return "membres";
        }
        MembreService.Ajout ajout = membres.ajouter(moi, formulaire.getEmail(), formulaire.getNom(),
                formulaire.getRole());
        flash.addFlashAttribute("info", ajout.membre().getUtilisateur().getNom() + " a été ajouté.");
        Flash.invitation(flash, ajout.invitation());
        return "redirect:/membres";
    }

    @PostMapping("/{id}/invitation")
    public String renvoyerInvitation(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                     RedirectAttributes flash) {
        Flash.invitation(flash, membres.renvoyerInvitation(droits.administrateur(compte), id));
        return "redirect:/membres";
    }

    @PostMapping("/{id}/role")
    public String changerRole(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                              @RequestParam RoleOrganisation role, RedirectAttributes flash) {
        membres.changerRole(droits.administrateur(compte), id, role);
        flash.addFlashAttribute("info", "Rôle modifié.");
        return "redirect:/membres";
    }

    @PostMapping("/{id}/retrait")
    public String retirer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                          RedirectAttributes flash) {
        membres.retirer(droits.administrateur(compte), id);
        flash.addFlashAttribute("info", "Membre retiré.");
        return "redirect:/membres";
    }

    private void remplir(Model model, Membre moi, NouveauMembre formulaire) {
        model.addAttribute("membres", membres.membresDe(moi.getOrganisation()));
        model.addAttribute("roles", RoleOrganisation.values());
        model.addAttribute("formulaire", formulaire);
    }
}
