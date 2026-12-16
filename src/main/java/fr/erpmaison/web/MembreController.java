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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits  pour verifier que la personne est administratrice
     * @param membres le service des membres
     */
    public MembreController(Droits droits, MembreService membres) {
        this.droits = droits;
        this.membres = membres;
    }

    /**
     * Affiche la liste des membres et le formulaire d'ajout, vide.
     *
     * @param compte la personne connectee
     * @param model  le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (membres.html)
     * @throws AccesRefuse si la personne n'administre pas l'organisation courante
     */
    @GetMapping
    public String liste(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.administrateur(compte);
        remplir(model, moi, new NouveauMembre());
        return "membres";
    }

    /**
     * Recoit le formulaire d'ajout d'un membre. Si un champ est mal rempli,
     * la page est reaffichee avec les messages ; sinon le membre est ajoute
     * (et invite s'il n'avait pas de compte) et on revient sur la liste.
     *
     * @param compte     la personne connectee
     * @param formulaire les champs remplis
     * @param erreurs    les erreurs trouvees par la validation du formulaire
     * @param model      le modele, pour reafficher la page en cas d'erreur
     * @param flash      pour les messages affiches apres la redirection
     * @return la page membres.html (erreurs) ou une redirection vers /membres
     * @throws AccesRefuse  si la personne n'administre pas l'organisation, ou
     *         veut nommer un proprietaire sans l'etre
     * @throws ErreurMetier si la personne ajoutee fait deja partie de l'organisation
     */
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

    /**
     * Recoit le bouton « Renvoyer l'invitation » d'un membre.
     *
     * @param compte la personne connectee
     * @param id     l'identifiant du membre, lu dans l'adresse
     * @param flash  pour le message affiche apres la redirection
     * @return une redirection vers /membres
     * @throws AccesRefuse  si la personne n'administre pas l'organisation courante
     * @throws Introuvable  si le membre n'existe pas dans cette organisation
     * @throws ErreurMetier si le membre a deja active son compte
     */
    @PostMapping("/{id}/invitation")
    public String renvoyerInvitation(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                                     RedirectAttributes flash) {
        Flash.invitation(flash, membres.renvoyerInvitation(droits.administrateur(compte), id));
        return "redirect:/membres";
    }

    /**
     * Recoit la liste deroulante « role » d'un membre.
     *
     * @param compte la personne connectee
     * @param id     l'identifiant du membre, lu dans l'adresse
     * @param role   le nouveau role choisi (Spring transforme le texte
     *               « ADMIN » en valeur de l'enum)
     * @param flash  pour le message affiche apres la redirection
     * @return une redirection vers /membres
     * @throws AccesRefuse  si la personne n'en a pas le droit
     * @throws Introuvable  si le membre n'existe pas dans cette organisation
     * @throws ErreurMetier si l'on retire son role au dernier proprietaire
     */
    @PostMapping("/{id}/role")
    public String changerRole(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                              @RequestParam RoleOrganisation role, RedirectAttributes flash) {
        membres.changerRole(droits.administrateur(compte), id, role);
        flash.addFlashAttribute("info", "Rôle modifié.");
        return "redirect:/membres";
    }

    /**
     * Recoit le bouton « Retirer » d'un membre.
     *
     * @param compte la personne connectee
     * @param id     l'identifiant du membre, lu dans l'adresse
     * @param flash  pour le message affiche apres la redirection
     * @return une redirection vers /membres
     * @throws AccesRefuse  si la personne n'en a pas le droit
     * @throws Introuvable  si le membre n'existe pas dans cette organisation
     * @throws ErreurMetier si c'est le dernier proprietaire
     */
    @PostMapping("/{id}/retrait")
    public String retirer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                          RedirectAttributes flash) {
        membres.retirer(droits.administrateur(compte), id);
        flash.addFlashAttribute("info", "Membre retiré.");
        return "redirect:/membres";
    }

    /**
     * Met dans le modele ce dont la page membres.html a besoin : les membres,
     * les roles que la personne connectee peut donner, et le formulaire.
     *
     * @param model      le modele de la page
     * @param moi        le membre connecte (son organisation donne la liste)
     * @param formulaire le formulaire a afficher (vide, ou tel que rempli)
     */
    private void remplir(Model model, Membre moi, NouveauMembre formulaire) {
        model.addAttribute("membres", membres.membresDe(moi.getOrganisation()));
        // Seul un proprietaire peut nommer un proprietaire : on ne propose
        // donc ce role qu'a lui (le service le refuserait de toute facon).
        model.addAttribute("roles", java.util.Arrays.stream(RoleOrganisation.values())
                .filter(r -> r != RoleOrganisation.PROPRIETAIRE || moi.getRole() == RoleOrganisation.PROPRIETAIRE)
                .toList());
        model.addAttribute("formulaire", formulaire);
    }
}
