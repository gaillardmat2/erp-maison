package fr.erpmaison.service;

import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.StudioApp;
import fr.erpmaison.domaine.StudioChamp;
import fr.erpmaison.domaine.StudioFiche;
import fr.erpmaison.domaine.TypeChamp;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import fr.erpmaison.depot.StudioChampDepot;
import fr.erpmaison.depot.StudioFicheDepot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * La grille d'une app du Studio : toutes ses fiches dans un tableau qu'on
 * modifie comme un tableur (une case a la fois, enregistree aussitot).
 *
 * <p>Ce service prepare les donnees de la grille (colonnes et lignes) pour le
 * script {@code studio-grille.js}, et enregistre une case modifiee. Les regles
 * de chaque sorte de champ sont celles du Studio ({@link StudioService#verifier}) :
 * une date fausse est refusee dans la grille comme dans le formulaire.</p>
 */
@Service
public class GrilleService {

    private final StudioService studio;
    private final AccesStudioService acces;
    private final StudioChampDepot champs;
    private final StudioFicheDepot fiches;

    /**
     * Une colonne de la grille (un champ de l'app).
     *
     * @param id          le numero du champ
     * @param cle         sa cle dans les lignes (« c12 »)
     * @param nom         son nom (« E-mail »)
     * @param type        sa sorte (TEXTE, DATE, CHOIX...)
     * @param obligatoire true s'il faut le remplir
     * @param cache       true pour un champ « lien » vers une app cachee a la personne (non modifiable)
     * @param options     pour CHOIX et LIEN, les valeurs proposees ; vide sinon
     */
    public record Colonne(Long id, String cle, String nom, String type, boolean obligatoire, boolean cache,
                          List<StudioService.Option> options) {
    }

    /**
     * Une case de la grille.
     *
     * @param valeur la valeur enregistree (« 2026-12-16 », « 12.5 », « true »), ou vide
     * @param texte  ce qui est affiche (« 16/12/2026 », « 12,5 », « Oui »)
     */
    public record Case(String valeur, String texte) {
    }

    /**
     * Une ligne de la grille (une fiche).
     *
     * @param id    le numero de la fiche
     * @param cases cle de colonne (« c12 ») → case
     */
    public record Ligne(Long id, Map<String, Case> cases) {
    }

    /**
     * Toute la grille d'une app.
     *
     * @param appId        le numero de l'app
     * @param nom          son nom
     * @param peutModifier false si la personne peut seulement consulter
     * @param colonnes     ses champs, dans l'ordre
     * @param lignes       ses fiches, de la plus ancienne a la plus recente
     */
    public record Grille(Long appId, String nom, boolean peutModifier, List<Colonne> colonnes, List<Ligne> lignes) {
    }

    /**
     * Constructeur appele par Spring.
     *
     * @param studio les regles du Studio (verification des valeurs, affichage)
     * @param acces  pour savoir quelles apps la personne peut voir (champs « lien »)
     * @param champs les champs des apps
     * @param fiches les fiches des apps
     */
    public GrilleService(StudioService studio, AccesStudioService acces, StudioChampDepot champs,
                         StudioFicheDepot fiches) {
        this.studio = studio;
        this.acces = acces;
        this.champs = champs;
        this.fiches = fiches;
    }

    /**
     * Prepare toute la grille d'une app.
     *
     * @param moi          le membre connecte
     * @param app          l'app (droit de la voir deja verifie)
     * @param peutModifier true si la personne peut modifier les fiches
     * @return les colonnes et les lignes
     */
    @Transactional(readOnly = true)
    public Grille grille(Membre moi, StudioApp app, boolean peutModifier) {
        Set<Long> visibles = acces.numerosVisibles(moi);
        List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(app);
        List<Colonne> colonnes = new ArrayList<>();
        for (StudioChamp champ : sesChamps) {
            boolean cache = StudioService.lienCache(champ, visibles);
            colonnes.add(new Colonne(champ.getId(), "c" + champ.getId(), champ.getNom(), champ.getType().name(),
                    champ.isObligatoire(), cache, cache ? List.of() : studio.options(app.getOrganisation(), champ)));
        }
        Map<Long, Map<String, String>> titresLies = studio.titresDesFichesLiees(app.getOrganisation(), sesChamps);
        List<Ligne> lignes = new ArrayList<>();
        for (StudioFiche fiche : fiches.findByAppOrderByIdAsc(app)) {
            lignes.add(ligne(fiche, sesChamps, titresLies, visibles));
        }
        return new Grille(app.getId(), app.getNom(), peutModifier, colonnes, lignes);
    }

    /**
     * Enregistre une case : verifie la valeur selon la sorte du champ, puis la
     * range dans la fiche. Les autres cases de la fiche ne changent pas.
     *
     * @param moi     le membre connecte (droit de modifier deja verifie)
     * @param app     l'app
     * @param ficheId le numero de la fiche
     * @param champId le numero du champ
     * @param valeur  ce qui a ete tape (vide : effacer la case)
     * @return la ligne a jour, pour que la grille l'affiche
     * @throws Introuvable  si la fiche ou le champ n'est pas de cette app
     * @throws ErreurMetier si la valeur ne convient pas (le message dit pourquoi)
     */
    @Transactional
    public Ligne modifierCase(Membre moi, StudioApp app, Long ficheId, Long champId, String valeur) {
        StudioFiche fiche = studio.fiche(app, ficheId);
        StudioChamp champ = studio.champ(app, champId);
        Set<Long> visibles = acces.numerosVisibles(moi);
        if (StudioService.lienCache(champ, visibles)) {
            throw new ErreurMetier("Ce champ renvoie à une app qui ne vous est pas ouverte.");
        }
        String propre = studio.verifier(app.getOrganisation(), champ, valeur);
        Map<String, String> valeurs = new LinkedHashMap<>(studio.lire(fiche));
        if (propre == null) {
            valeurs.remove(StudioService.cle(champ));
        } else {
            valeurs.put(StudioService.cle(champ), propre);
        }
        String enJson = studio.ecrire(valeurs);
        // A savoir : si deux personnes changent deux cases de la meme fiche au meme
        // instant, la derniere arrivee l'emporte (pas de verrou sur la fiche).
        if (enJson.length() > StudioService.TAILLE_MAXIMALE_FICHE) {
            throw new ErreurMetier("Cette fiche est trop longue : raccourcissez les textes.");
        }
        fiche.modifier(enJson, moi.getUtilisateur().getEmail());
        return ligne(moi, app, fiche.getId());
    }

    /**
     * Relit une ligne (apres une creation ou une modification).
     *
     * @param moi     le membre connecte
     * @param app     l'app
     * @param ficheId le numero de la fiche
     * @return la ligne a jour
     * @throws Introuvable si la fiche n'est pas de cette app
     */
    @Transactional(readOnly = true)
    public Ligne ligne(Membre moi, StudioApp app, Long ficheId) {
        List<StudioChamp> sesChamps = champs.findByAppOrderByOrdreAscIdAsc(app);
        return ligne(studio.fiche(app, ficheId), sesChamps,
                studio.titresDesFichesLiees(app.getOrganisation(), sesChamps), acces.numerosVisibles(moi));
    }

    /**
     * Fabrique une ligne de la grille a partir d'une fiche.
     *
     * @param fiche      la fiche
     * @param sesChamps  les champs de l'app
     * @param titresLies pour chaque champ « lien », les titres des fiches liees
     * @param visibles   les apps que la personne peut voir
     * @return la ligne
     */
    private Ligne ligne(StudioFiche fiche, List<StudioChamp> sesChamps, Map<Long, Map<String, String>> titresLies,
                        Set<Long> visibles) {
        Map<String, String> valeurs = studio.lire(fiche);
        Map<String, Case> cases = new LinkedHashMap<>();
        for (StudioChamp champ : sesChamps) {
            String valeur = valeurs.get(StudioService.cle(champ));
            if (StudioService.lienCache(champ, visibles)) {
                cases.put("c" + champ.getId(), new Case("", valeur == null ? "" : "(app cachée)"));
                continue;
            }
            String texte = studio.cellule(champ, valeur, titresLies.get(champ.getId())).texte();
            cases.put("c" + champ.getId(), new Case(valeur == null ? "" : valeur,
                    champ.getType() == TypeChamp.OUI_NON && valeur == null ? "Non" : texte));
        }
        return new Ligne(fiche.getId(), cases);
    }
}
