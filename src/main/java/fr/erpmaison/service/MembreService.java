package fr.erpmaison.service;

import fr.erpmaison.depot.MembreDepot;
import fr.erpmaison.domaine.Membre;
import fr.erpmaison.domaine.Organisation;
import fr.erpmaison.domaine.RoleOrganisation;
import fr.erpmaison.erreur.AccesRefuse;
import fr.erpmaison.erreur.ErreurMetier;
import fr.erpmaison.erreur.Introuvable;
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

    public MembreService(MembreDepot membres, CompteService comptes, InvitationService invitations,
                         JournalService journal) {
        this.membres = membres;
        this.comptes = comptes;
        this.invitations = invitations;
        this.journal = journal;
    }

    public List<Membre> membresDe(Organisation organisation) {
        return membres.membresDe(organisation);
    }

    /**
     * Le resultat d'un ajout. invitation n'est remplie que si la personne
     * n'avait pas encore de compte : elle a alors ete invitee.
     */
    public record Ajout(Membre membre, InvitationService.Invitation invitation) {
    }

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
        InvitationService.Invitation invitation = compte.nouveau()
                ? invitations.inviter(compte.utilisateur(), organisation, auteurEmail)
                : null;
        return new Ajout(membre, invitation);
    }

    /**
     * Renvoie l'invitation d'un membre qui n'a pas encore choisi son mot de
     * passe (e-mail perdu, lien expire). L'ancien lien cesse de marcher.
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

    /** Un membre de l'organisation de l'auteur — jamais d'une autre. */
    private Membre trouver(Membre auteur, Long membreId) {
        return membres.findByIdAndOrganisation(membreId, auteur.getOrganisation())
                .orElseThrow(() -> new Introuvable("Ce membre n'existe pas dans "
                        + auteur.getOrganisation().getNom() + "."));
    }

    private void exigerDroitSurRole(Membre auteur, RoleOrganisation role) {
        if (role == RoleOrganisation.PROPRIETAIRE && auteur.getRole() != RoleOrganisation.PROPRIETAIRE) {
            throw new AccesRefuse("Seul un propriétaire peut nommer, modifier ou retirer un propriétaire.");
        }
    }

    private void exigerUnAutreProprietaire(Membre proprietaire) {
        long nombre = membres.countByOrganisationAndRole(proprietaire.getOrganisation(), RoleOrganisation.PROPRIETAIRE);
        if (nombre <= 1) {
            throw new ErreurMetier("Une organisation garde toujours au moins un propriétaire. "
                    + "Nommez-en un autre avant de changer celui-ci.");
        }
    }
}
