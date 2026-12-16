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
    private final JournalService journal;

    public OrganisationService(OrganisationDepot organisations, MembreDepot membres,
                               CompteService comptes, JournalService journal) {
        this.organisations = organisations;
        this.membres = membres;
        this.comptes = comptes;
        this.journal = journal;
    }

    /** Une organisation creee, et le mot de passe provisoire de son proprietaire s'il est nouveau. */
    public record Creation(Organisation organisation, String emailProprietaire, String motDePasseProvisoire) {
    }

    /**
     * Cree une organisation et son premier proprietaire. Si l'adresse a deja
     * un compte, ce compte devient proprietaire ; sinon il est cree.
     */
    @Transactional
    public Creation creer(String nom, String emailProprietaire, String nomProprietaire, String auteur) {
        Organisation organisation = organisations.save(new Organisation(nom.trim(), slugLibre(nom)));
        CompteService.CompteTrouve proprietaire = comptes.trouverOuCreer(emailProprietaire, nomProprietaire);
        membres.save(new Membre(organisation, proprietaire.utilisateur(), RoleOrganisation.PROPRIETAIRE));

        journal.noter(null, auteur, "Organisation créée", organisation.getNom());
        journal.noter(organisation, auteur, "Organisation créée",
                "Propriétaire : " + proprietaire.utilisateur().getEmail());
        return new Creation(organisation, proprietaire.utilisateur().getEmail(),
                proprietaire.motDePasseProvisoire());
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
