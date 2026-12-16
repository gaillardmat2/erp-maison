package fr.erpmaison.web;

import fr.erpmaison.domaine.Couleurs;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.securite.CompteConnecte;
import fr.erpmaison.securite.Droits;
import fr.erpmaison.service.AppService;
import fr.erpmaison.web.formulaire.NouvelleApp;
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

/** Les apps du lanceur de l'organisation courante. Reserve aux administrateurs. */
@Controller
@RequestMapping("/apps")
public class AppController {

    private final Droits droits;
    private final AppService apps;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param droits pour verifier que la personne est administratrice
     * @param apps   pour lire, ajouter et retirer les apps
     */
    public AppController(Droits droits, AppService apps) {
        this.droits = droits;
        this.apps = apps;
    }

    /**
     * Affiche la liste des apps et le formulaire d'ajout (couleur bleue
     * proposee par defaut).
     *
     * @param compte la personne connectee
     * @param model  le modele de la page, que l'on remplit
     * @return le nom du gabarit a afficher (apps.html)
     * @throws AccesRefuse si la personne n'administre pas l'organisation courante
     */
    @GetMapping
    public String liste(@AuthenticationPrincipal CompteConnecte compte, Model model) {
        Membre moi = droits.administrateur(compte);
        NouvelleApp formulaire = new NouvelleApp();
        formulaire.setCouleur(Couleurs.BLEU);
        remplir(model, moi, formulaire);
        return "apps";
    }

    /**
     * Recoit le formulaire d'ajout. Si un champ est mal rempli ({@code @Valid}
     * a trouve une erreur), la page est reaffichee avec les messages sous les
     * champs ; sinon l'app est ajoutee et on revient sur la liste.
     *
     * @param compte     la personne connectee
     * @param formulaire les champs remplis par la personne
     * @param erreurs    les erreurs trouvees par la validation du formulaire
     * @param model      le modele, pour reafficher la page en cas d'erreur
     * @param flash      pour le message affiche apres la redirection
     * @return la page apps.html (erreurs) ou une redirection vers /apps
     * @throws AccesRefuse  si la personne n'administre pas l'organisation courante
     * @throws ErreurMetier si l'adresse ne commence pas par http:// ou https://
     */
    @PostMapping
    public String ajouter(@AuthenticationPrincipal CompteConnecte compte,
                          @Valid @ModelAttribute("formulaire") NouvelleApp formulaire,
                          BindingResult erreurs, Model model, RedirectAttributes flash) {
        Membre moi = droits.administrateur(compte);
        if (erreurs.hasErrors()) {
            remplir(model, moi, formulaire);
            return "apps";
        }
        apps.ajouter(moi, formulaire.getNom(), formulaire.getDescription(), formulaire.getAdresse(),
                formulaire.getCouleur());
        flash.addFlashAttribute("info", "« " + formulaire.getNom().trim() + " » est dans le lanceur.");
        return "redirect:/apps";
    }

    /**
     * Recoit le bouton « Retirer » d'une app.
     *
     * @param compte la personne connectee
     * @param id     l'identifiant de l'app, lu dans l'adresse
     * @param flash  pour le message affiche apres la redirection
     * @return une redirection vers /apps
     * @throws AccesRefuse si la personne n'administre pas l'organisation courante
     * @throws Introuvable si l'app n'existe pas dans cette organisation
     */
    @PostMapping("/{id}/retrait")
    public String retirer(@AuthenticationPrincipal CompteConnecte compte, @PathVariable Long id,
                          RedirectAttributes flash) {
        apps.retirer(droits.administrateur(compte), id);
        flash.addFlashAttribute("info", "App retirée du lanceur.");
        return "redirect:/apps";
    }

    /**
     * Met dans le modele ce dont la page apps.html a besoin : les apps, les
     * couleurs proposees et le formulaire.
     *
     * @param model      le modele de la page
     * @param moi        le membre connecte (son organisation donne les apps)
     * @param formulaire le formulaire a afficher (vide, ou tel que rempli)
     */
    private void remplir(Model model, Membre moi, NouvelleApp formulaire) {
        model.addAttribute("apps", apps.appsDe(moi.getOrganisation()));
        model.addAttribute("couleurs", Couleurs.TOUTES);
        model.addAttribute("formulaire", formulaire);
    }
}
