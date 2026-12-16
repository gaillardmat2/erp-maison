package fr.erpmaison.service;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.erreur.AccesRefuse;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Les membres d'une organisation : les ajouter, changer leur role, les retirer.
 *
 * <p>Toutes les methodes recoivent le {@link Membre} de la personne qui agit
 * (fourni par Droits.administrateur). L'organisation vient de lui : on ne
 * peut donc agir que dans sa propre organisation.</p>
 *
 * <p>Deux regles protegent l'organisation :</p>
 * <ul>
 *   <li>seul un proprietaire peut nommer, modifier ou retirer un proprietaire ;</li>
 *   <li>une organisation garde toujours au moins un proprietaire.</li>
 * </ul>
 */
@Service
public class MembreService {

    private final MembreDepot membres;
    private final CompteService comptes;
    private final InvitationService invitations;
    private final JournalService journal;
    private final ApplicationEventPublisher evenements;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme ses outils.
     *
     * @param membres     le depot des membres
     * @param comptes     pour retrouver ou creer le compte d'une personne ajoutee
     * @param invitations pour inviter une personne qui n'a pas encore de compte
     * @param journal     pour noter chaque changement
     * @param evenements  pour annoncer « un membre a ete ajoute » (les apps branchees
     *                    sont prevenues par {@link PrevenirApps})
     */
    public MembreService(MembreDepot membres, CompteService comptes, InvitationService invitations,
                         JournalService journal, ApplicationEventPublisher evenements) {
        this.membres = membres;
        this.comptes = comptes;
        this.invitations = invitations;
        this.journal = journal;
        this.evenements = evenements;
    }

    /**
     * Les membres d'une organisation.
     *
     * @param organisation l'organisation
     * @return ses membres, tries par nom de personne
     */
    public List<Membre> membresDe(Organisation organisation) {
        return membres.membresDe(organisation);
    }

    /**
     * Le resultat d'un ajout.
     *
     * @param membre     le membre cree
     * @param invitation l'invitation envoyee ; remplie seulement si la personne
     *                   n'avait pas encore de compte, null sinon
     */
    public record Ajout(Membre membre, InvitationService.Invitation invitation) {
    }

    /**
     * Ajoute une personne a l'organisation de l'auteur. Si elle n'a pas
     * encore de compte, il est cree et elle recoit une invitation.
     *
     * @param auteur le membre (administrateur) qui fait l'ajout
     * @param email  l'adresse e-mail de la personne ajoutee
     * @param nom    son nom (utilise seulement si son compte est cree)
     * @param role   le role qu'elle aura dans l'organisation
     * @return le membre cree, et l'invitation si elle a ete envoyee
     * @throws AccesRefuse  si l'auteur veut nommer un proprietaire sans l'etre lui-meme
     * @throws ErreurMetier si la personne fait deja partie de l'organisation
     */
    @Transactional
    public Ajout ajouter(Membre auteur, String email, String nom, RoleOrganisation role) {
        Organisation organisation = auteur.getOrganisation();
        exigerDroitSurRole(auteur, role);
        CompteService.CompteTrouve compte = comptes.trouverOuCreer(email, nom);
        if (membres.findByOrganisationAndUtilisateur(organisation, compte.utilisateur()).isPresent()) {
            throw new ErreurMetier(compte.utilisateur().getEmail() + " fait déjà partie de "
                    + organisation.getNom() + ".");
        }
        Membre membre = membres.save(new Membre(organisation, compte.utilisateur(), role));
        String auteurEmail = auteur.getUtilisateur().getEmail();
        journal.noter(organisation, auteurEmail, "Membre ajouté",
                compte.utilisateur().getEmail() + ", rôle " + role.getLibelle());
        // On invite un compte tout neuf, mais aussi un compte deja invite
        // ailleurs qui n'a jamais suivi son lien : sans cela, il resterait
        // bloque, faute de connaitre son mot de passe.
        boolean aInviter = compte.nouveau() || compte.utilisateur().isMotDePasseProvisoire();
        InvitationService.Invitation invitation = aInviter
                ? invitations.inviter(compte.utilisateur(), organisation, auteurEmail)
                : null;
        // Annuaire (etape 4) : Presences sera prevenue, une fois l'ajout enregistre.
        evenements.publishEvent(new PrevenirApps.AnnuaireModifie(organisation.getSlug()));
        return new Ajout(membre, invitation);
    }

    /**
     * Renvoie l'invitation d'un membre qui n'a pas encore choisi son mot de
     * passe (e-mail perdu, lien expire). L'ancien lien cesse de marcher.
     *
     * @param auteur   le membre (administrateur) qui renvoie l'invitation
     * @param membreId l'identifiant du membre a reinviter
     * @return le resultat : e-mail parti ou non, et sinon le lien a transmettre
     * @throws Introuvable  si le membre n'existe pas dans l'organisation de l'auteur
     * @throws ErreurMetier si le membre a deja choisi son mot de passe
     */
    @Transactional
    public InvitationService.Invitation renvoyerInvitation(Membre auteur, Long membreId) {
        Membre cible = trouver(auteur, membreId);
        if (!cible.getUtilisateur().isMotDePasseProvisoire()) {
            throw new ErreurMetier(cible.getUtilisateur().getNom()
                    + " a déjà activé son compte. En cas d'oubli, il ou elle peut utiliser "
                    + "« Mot de passe oublié ? » sur la page de connexion.");
        }
        return invitations.inviter(cible.getUtilisateur(), cible.getOrganisation(),
                auteur.getUtilisateur().getEmail());
    }

    /**
     * Change le role d'un membre, et le note dans le journal. Ne fait rien si
     * le role ne change pas.
     *
     * @param auteur      le membre (administrateur) qui fait le changement
     * @param membreId    l'identifiant du membre dont on change le role
     * @param nouveauRole le role a lui donner
     * @throws Introuvable  si le membre n'existe pas dans l'organisation de l'auteur
     * @throws AccesRefuse  si l'ancien ou le nouveau role est proprietaire et
     *         que l'auteur n'est pas proprietaire
     * @throws ErreurMetier si l'on retire son role au dernier proprietaire
     */
    @Transactional
    public void changerRole(Membre auteur, Long membreId, RoleOrganisation nouveauRole) {
        Membre cible = trouver(auteur, membreId);
        if (cible.getRole() == nouveauRole) {
            return;
        }
        exigerDroitSurRole(auteur, cible.getRole());
        exigerDroitSurRole(auteur, nouveauRole);
        if (cible.getRole() == RoleOrganisation.PROPRIETAIRE) {
            exigerUnAutreProprietaire(cible);
        }
        RoleOrganisation ancien = cible.getRole();
        cible.setRole(nouveauRole);
        journal.noter(cible.getOrganisation(), auteur.getUtilisateur().getEmail(), "Rôle modifié",
                cible.getUtilisateur().getEmail() + " : " + ancien.getLibelle() + " → " + nouveauRole.getLibelle());
    }

    /**
     * Retire un membre de l'organisation (son compte, lui, n'est pas supprime),
     * et le note dans le journal.
     *
     * @param auteur   le membre (administrateur) qui fait le retrait
     * @param membreId l'identifiant du membre a retirer
     * @throws Introuvable  si le membre n'existe pas dans l'organisation de l'auteur
     * @throws AccesRefuse  si l'on veut retirer un proprietaire sans l'etre
     * @throws ErreurMetier si c'est le dernier proprietaire
     */
    @Transactional
    public void retirer(Membre auteur, Long membreId) {
        Membre cible = trouver(auteur, membreId);
        exigerDroitSurRole(auteur, cible.getRole());
        if (cible.getRole() == RoleOrganisation.PROPRIETAIRE) {
            exigerUnAutreProprietaire(cible);
        }
        membres.delete(cible);
        journal.noter(cible.getOrganisation(), auteur.getUtilisateur().getEmail(), "Membre retiré",
                cible.getUtilisateur().getEmail());
    }

    /**
     * Cherche un membre dans l'organisation de l'auteur — jamais dans une autre.
     *
     * @param auteur   le membre qui agit (son organisation limite la recherche)
     * @param membreId l'identifiant du membre cherche
     * @return le membre trouve
     * @throws Introuvable s'il n'existe pas dans cette organisation
     */
    private Membre trouver(Membre auteur, Long membreId) {
        return membres.findByIdAndOrganisation(membreId, auteur.getOrganisation())
                .orElseThrow(() -> new Introuvable("Ce membre n'existe pas dans "
                        + auteur.getOrganisation().getNom() + "."));
    }

    /**
     * Regle 1 : seul un proprietaire peut toucher au role de proprietaire.
     *
     * @param auteur le membre qui agit
     * @param role   le role concerne (celui qu'on donne ou qu'on retire)
     * @throws AccesRefuse si le role est proprietaire et que l'auteur ne l'est pas
     */
    private void exigerDroitSurRole(Membre auteur, RoleOrganisation role) {
        if (role == RoleOrganisation.PROPRIETAIRE && auteur.getRole() != RoleOrganisation.PROPRIETAIRE) {
            throw new AccesRefuse("Seul un propriétaire peut nommer, modifier ou retirer un propriétaire.");
        }
    }

    /**
     * Regle 2 : une organisation garde toujours au moins un proprietaire.
     * A appeler avant de retirer ou de changer un proprietaire.
     *
     * @param proprietaire le proprietaire qu'on s'apprete a retirer ou changer
     * @throws ErreurMetier s'il est le seul proprietaire de l'organisation
     */
    private void exigerUnAutreProprietaire(Membre proprietaire) {
        long nombre = membres.countByOrganisationAndRole(proprietaire.getOrganisation(), RoleOrganisation.PROPRIETAIRE);
        if (nombre <= 1) {
            throw new ErreurMetier("Une organisation garde toujours au moins un propriétaire. "
                    + "Nommez-en un autre avant de changer celui-ci.");
        }
    }
}
