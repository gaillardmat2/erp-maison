package fr.erpmaison.service;

import fr.erpmaison.depot.JournalDepot;
import fr.erpmaison.domaine.EvenementJournal;
import fr.erpmaison.domaine.Organisation;
import org.springframework.stereotype.Service;

import java.util.List;

/** Ecrit et lit le journal : qui a fait quoi, et quand. */
@Service
public class JournalService {

    private final JournalDepot journal;

    public JournalService(JournalDepot journal) {
        this.journal = journal;
    }

    /**
     * Ajoute une ligne. organisation vaut null pour un evenement de la
     * plateforme (creation d'une organisation).
     */
    public void noter(Organisation organisation, String auteur, String action, String detail) {
        String detailCourt = detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail;
        journal.save(new EvenementJournal(organisation, auteur, action, detailCourt));
    }

    public List<EvenementJournal> derniers(Organisation organisation) {
        return journal.findTop200ByOrganisationOrderByQuandDesc(organisation);
    }
}
