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

    public OrganisationService(OrganisationDepot organisations, MembreDepot membres, CompteService comptes,
                               InvitationService invitations, JournalService journal) {
        this.organisations = organisations;
        this.membres = membres;
        this.comptes = comptes;
        this.invitations = invitations;
        this.journal = journal;
    }

    /**
     * Une organisation creee. invitation n'est remplie que si le proprietaire
     * n'avait pas encore de compte : il a alors ete invite.
     */
    public record Creation(Organisation organisation, String emailProprietaire,
                           InvitationService.Invitation invitation) {
    }

    /**
     * Cree une organisation et son premier proprietaire. Si l'adresse a deja
     * un compte, ce compte devient proprietaire ; sinon il est cree et invite
     * par e-mail.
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

    public List<Organisation> toutes() {
        return organisations.findAllByOrderByNomAsc();
    }

    public long nombreDeMembres(Organisation organisation) {
        return membres.countByOrganisation(organisation);
    }

    /** Active ou desactive. Desactivee, elle disparait pour ses membres, sans rien effacer. */
    @Transactional
    public Organisation basculer(Long id, String auteur) {
        Organisation organisation = organisations.findById(id)
                .orElseThrow(() -> new Introuvable("Cette organisation n'existe pas."));
        organisation.setActive(!organisation.isActive());
        journal.noter(organisation, auteur,
                organisation.isActive() ? "Organisation réactivée" : "Organisation désactivée", null);
        return organisation;
    }

    /** « club-de-judo », ou « club-de-judo-2 » si le premier est deja pris. */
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
