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
    private final JournalService journal;

    public MembreService(MembreDepot membres, CompteService comptes, JournalService journal) {
        this.membres = membres;
        this.comptes = comptes;
        this.journal = journal;
    }

    public List<Membre> membresDe(Organisation organisation) {
        return membres.membresDe(organisation);
    }

    /** Le resultat d'un ajout : le mot de passe provisoire n'est rempli que pour un compte neuf. */
    public record Ajout(Membre membre, String motDePasseProvisoire) {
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
        journal.noter(organisation, auteur.getUtilisateur().getEmail(), "Membre ajouté",
                compte.utilisateur().getEmail() + ", rôle " + role.getLibelle());
        return new Ajout(membre, compte.motDePasseProvisoire());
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
