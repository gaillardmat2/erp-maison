package fr.erpmaison.service;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.depot.OrganisationDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Les organisations, vues depuis la plateforme : les creer, les activer ou
 * les desactiver. Reserve au super-administrateur (voir ConfigSecurite).
 */
@Service
public class OrganisationService {

    private final OrganisationDepot organisations;
    private final MembreDepot membres;
    private final CompteService comptes;
    private final InvitationService invitations;
    private final JournalService journal;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param organisations le depot des organisations
     * @param membres       le depot des membres
     * @param comptes       pour retrouver ou creer le compte du proprietaire
     * @param invitations   pour inviter un proprietaire qui n'a pas encore de compte
     * @param journal       pour noter chaque changement
     */
    public OrganisationService(OrganisationDepot organisations, MembreDepot membres, CompteService comptes,
                               InvitationService invitations, JournalService journal) {
        this.organisations = organisations;
        this.membres = membres;
        this.comptes = comptes;
        this.invitations = invitations;
        this.journal = journal;
    }

    /**
     * Le resultat d'une creation d'organisation.
     *
     * @param organisation      l'organisation creee
     * @param emailProprietaire l'adresse de son premier proprietaire
     * @param invitation        l'invitation envoyee ; remplie seulement si le
     *                          proprietaire n'avait pas encore de compte, null sinon
     */
    public record Creation(Organisation organisation, String emailProprietaire,
                           InvitationService.Invitation invitation) {
    }

    /**
     * Cree une organisation et son premier proprietaire. Si l'adresse a deja
     * un compte, ce compte devient proprietaire ; sinon il est cree et invite
     * par e-mail. L'evenement est note deux fois au journal : dans celui de
     * la plateforme et dans celui de la nouvelle organisation.
     *
     * @param nom               le nom de l'organisation
     * @param emailProprietaire l'adresse e-mail du premier proprietaire
     * @param nomProprietaire   son nom (utilise seulement si son compte est cree)
     * @param auteur            qui cree l'organisation (son adresse e-mail), pour le journal
     * @return l'organisation creee, l'adresse du proprietaire et l'invitation eventuelle
     */
    @Transactional
    public Creation creer(String nom, String emailProprietaire, String nomProprietaire, String auteur) {
        Organisation organisation = organisations.save(new Organisation(nom.trim(), slugLibre(nom)));
        CompteService.CompteTrouve proprietaire = comptes.trouverOuCreer(emailProprietaire, nomProprietaire);
        membres.save(new Membre(organisation, proprietaire.utilisateur(), RoleOrganisation.PROPRIETAIRE));

        journal.noter(null, auteur, "Organisation créée", organisation.getNom());
        journal.noter(organisation, auteur, "Organisation créée",
                "Propriétaire : " + proprietaire.utilisateur().getEmail());
        InvitationService.Invitation invitation = proprietaire.nouveau()
                ? invitations.inviter(proprietaire.utilisateur(), organisation, auteur)
                : null;
        return new Creation(organisation, proprietaire.utilisateur().getEmail(), invitation);
    }

    /**
     * Toutes les organisations de la plateforme, actives ou non.
     *
     * @return les organisations, par ordre alphabetique de nom
     */
    public List<Organisation> toutes() {
        return organisations.findAllByOrderByNomAsc();
    }

    /**
     * Compte les membres d'une organisation (pour la liste du super-administrateur).
     *
     * @param organisation l'organisation
     * @return son nombre de membres
     */
    public long nombreDeMembres(Organisation organisation) {
        return membres.countByOrganisation(organisation);
    }

    /**
     * Active une organisation desactivee, ou desactive une organisation
     * active, et le note dans le journal. Desactivee, elle disparait pour ses
     * membres, sans rien effacer.
     *
     * @param id     l'identifiant de l'organisation
     * @param auteur qui fait le changement (son adresse e-mail), pour le journal
     * @return l'organisation, avec son nouvel etat
     * @throws Introuvable si aucune organisation n'a cet identifiant
     */
    @Transactional
    public Organisation basculer(Long id, String auteur) {
        Organisation organisation = organisations.findById(id)
                .orElseThrow(() -> new Introuvable("Cette organisation n'existe pas."));
        organisation.setActive(!organisation.isActive());
        journal.noter(organisation, auteur,
                organisation.isActive() ? "Organisation réactivée" : "Organisation désactivée", null);
        return organisation;
    }

    /**
     * Trouve un slug libre pour ce nom : « club-de-judo », ou « club-de-judo-2 »
     * (puis -3, -4...) si le premier est deja pris.
     *
     * @param nom le nom de l'organisation
     * @return un slug qu'aucune organisation n'utilise encore
     */
    private String slugLibre(String nom) {
        String base = Slugs.depuis(nom);
        String slug = base;
        int numero = 2;
        while (organisations.existsBySlug(slug)) {
            slug = base + "-" + numero;
            numero++;
        }
        return slug;
    }
}
