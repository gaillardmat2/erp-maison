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

    /**
     * Constructeur appele par Spring, qui fournit lui-meme le depot.
     *
     * @param journal le depot des lignes du journal
     */
    public JournalService(JournalDepot journal) {
        this.journal = journal;
    }

    /**
     * Ajoute une ligne au journal. Le detail est coupe a 500 caracteres, la
     * taille de la colonne en base.
     *
     * @param organisation l'organisation concernee, ou null pour un evenement
     *                     de la plateforme (creation d'une organisation)
     * @param auteur       qui a fait l'action (en general son adresse e-mail)
     * @param action       ce qui a ete fait, en quelques mots (« App ajoutee »)
     * @param detail       des precisions ; peut etre null
     */
    public void noter(Organisation organisation, String auteur, String action, String detail) {
        String detailCourt = detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail;
        journal.save(new EvenementJournal(organisation, auteur, action, detailCourt));
    }

    /**
     * Les 200 dernieres lignes du journal d'une organisation.
     *
     * @param organisation l'organisation dont on lit le journal
     * @return les lignes, de la plus recente a la plus ancienne
     */
    public List<EvenementJournal> derniers(Organisation organisation) {
        return journal.findTop200ByOrganisationOrderByQuandDesc(organisation);
    }
}
