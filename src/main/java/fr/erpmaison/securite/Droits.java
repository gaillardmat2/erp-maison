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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme les depots et
     * l'organisation courante de la session.
     *
     * @param utilisateurs le depot des comptes
     * @param membres      le depot des membres
     * @param courante     l'organisation choisie dans la session de la personne
     */
    public Droits(UtilisateurDepot utilisateurs, MembreDepot membres, OrganisationCourante courante) {
        this.utilisateurs = utilisateurs;
        this.membres = membres;
        this.courante = courante;
    }

    /**
     * Relit en base le compte connecte, pour avoir son etat a jour (le
     * {@link CompteConnecte} n'est qu'une photo prise a la connexion).
     *
     * @param compte la personne connectee, fournie par Spring ; peut etre null
     * @return le compte tel qu'il est en base maintenant
     * @throws AccesRefuse si personne n'est connecte, ou si le compte a ete
     *         supprime depuis la connexion
     */
    public Utilisateur utilisateur(CompteConnecte compte) {
        if (compte == null) {
            throw new AccesRefuse("Connectez-vous pour continuer.");
        }
        return utilisateurs.findById(compte.getId())
                .orElseThrow(() -> new AccesRefuse("Ce compte n'existe plus."));
    }

    /**
     * Les organisations actives dont la personne connectee fait partie.
     *
     * @param compte la personne connectee
     * @return une ligne {@link Membre} par organisation, par ordre alphabetique ;
     *         vide si elle n'en a aucune
     * @throws AccesRefuse si personne n'est connecte ou si le compte n'existe plus
     */
    public List<Membre> organisationsDe(CompteConnecte compte) {
        return membres.organisationsDe(utilisateur(compte));
    }

    /**
     * Cherche la ligne {@link Membre} de la personne dans son organisation
     * courante, sans refuser l'acces si elle n'en a pas.
     *
     * <p>Si l'organisation choisie n'est plus valable (retiree, desactivee)
     * ou n'a jamais ete choisie, on prend la premiere de la liste et on la
     * retient comme organisation courante.</p>
     *
     * @param compte la personne connectee
     * @return sa ligne {@link Membre} dans l'organisation courante, ou
     *         {@code null} si elle n'est membre d'aucune organisation
     * @throws AccesRefuse si personne n'est connecte ou si le compte n'existe plus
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

    /**
     * Comme {@link #membreCourantOuRien}, mais refuse l'acces a qui n'a
     * aucune organisation. A appeler en tete de chaque page d'organisation.
     *
     * @param compte la personne connectee
     * @return sa ligne {@link Membre} dans l'organisation courante (jamais null)
     * @throws AccesRefuse si elle ne fait partie d'aucune organisation
     */
    public Membre membre(CompteConnecte compte) {
        Membre moi = membreCourantOuRien(compte);
        if (moi == null) {
            throw new AccesRefuse("Vous ne faites partie d'aucune organisation pour l'instant.");
        }
        return moi;
    }

    /**
     * Comme {@link #membre}, mais refuse en plus l'acces a qui n'est ni
     * proprietaire ni administrateur. A appeler en tete des pages de gestion.
     *
     * @param compte la personne connectee
     * @return sa ligne {@link Membre} dans l'organisation courante
     * @throws AccesRefuse si elle n'a aucune organisation, ou n'est pas
     *         administratrice de l'organisation courante
     */
    public Membre administrateur(CompteConnecte compte) {
        Membre moi = membre(compte);
        if (!moi.peutAdministrer()) {
            throw new AccesRefuse("Cette page est réservée aux administrateurs de "
                    + moi.getOrganisation().getNom() + ".");
        }
        return moi;
    }

    /**
     * Change l'organisation courante (le selecteur en haut de page), a
     * condition que la personne en soit membre.
     *
     * @param compte         la personne connectee
     * @param organisationId l'identifiant de l'organisation choisie
     * @throws AccesRefuse si elle n'est pas membre de cette organisation (ou
     *         si celle-ci est desactivee)
     */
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
