package fr.erpmaison.securite;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.UtilisateurDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.erreur.AccesRefuse;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Le seul endroit qui decide : « cette personne peut-elle faire ceci dans
 * cette organisation ? ».
 *
 * <p>Chaque page d'une organisation commence par appeler {@link #membre} ou
 * {@link #administrateur}. Elles renvoient la ligne {@link Membre} de la
 * personne : la page lit ensuite l'organisation sur cette ligne, jamais dans
 * l'adresse. C'est ce qui empeche de voir les donnees d'une autre
 * organisation en changeant un numero dans l'adresse.</p>
 */
@Service
public class Droits {

    private final UtilisateurDepot utilisateurs;
    private final MembreDepot membres;
    private final OrganisationCourante courante;

    public Droits(UtilisateurDepot utilisateurs, MembreDepot membres, OrganisationCourante courante) {
        this.utilisateurs = utilisateurs;
        this.membres = membres;
        this.courante = courante;
    }

    /** Le compte connecte, relu en base (son etat a jour). */
    public Utilisateur utilisateur(CompteConnecte compte) {
        if (compte == null) {
            throw new AccesRefuse("Connectez-vous pour continuer.");
        }
        return utilisateurs.findById(compte.getId())
                .orElseThrow(() -> new AccesRefuse("Ce compte n'existe plus."));
    }

    /** Les organisations actives du compte, par ordre alphabetique. */
    public List<Membre> organisationsDe(CompteConnecte compte) {
        return membres.organisationsDe(utilisateur(compte));
    }

    /**
     * La ligne {@link Membre} de la personne dans son organisation courante,
     * ou {@code null} si elle n'est membre d'aucune organisation.
     *
     * <p>Si l'organisation choisie n'est plus valable (retiree, desactivee),
     * on prend la premiere de la liste.</p>
     */
    public Membre membreCourantOuRien(CompteConnecte compte) {
        List<Membre> liste = organisationsDe(compte);
        if (liste.isEmpty()) {
            return null;
        }
        for (Membre m : liste) {
            if (m.getOrganisation().getId().equals(courante.getId())) {
                return m;
            }
        }
        Membre premier = liste.get(0);
        courante.setId(premier.getOrganisation().getId());
        return premier;
    }

    /** Comme {@link #membreCourantOuRien}, mais refuse l'acces sans organisation. */
    public Membre membre(CompteConnecte compte) {
        Membre moi = membreCourantOuRien(compte);
        if (moi == null) {
            throw new AccesRefuse("Vous ne faites partie d'aucune organisation pour l'instant.");
        }
        return moi;
    }

    /** Refuse l'acces a qui n'est pas proprietaire ou administrateur. */
    public Membre administrateur(CompteConnecte compte) {
        Membre moi = membre(compte);
        if (!moi.peutAdministrer()) {
            throw new AccesRefuse("Cette page est réservée aux administrateurs de "
                    + moi.getOrganisation().getNom() + ".");
        }
        return moi;
    }

    /** Passe sur une autre organisation, a condition d'en etre membre. */
    public void choisir(CompteConnecte compte, Long organisationId) {
        for (Membre m : organisationsDe(compte)) {
            if (m.getOrganisation().getId().equals(organisationId)) {
                courante.setId(organisationId);
                return;
            }
        }
        throw new AccesRefuse("Vous n'êtes pas membre de cette organisation.");
    }
}
