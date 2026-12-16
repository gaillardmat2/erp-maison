package fr.erpmaison.service;

import fr.erpmaison.depot.JetonCompteDepot;
import fr.erpmaison.domaine.JetonCompte;
import fr.erpmaison.domaine.TypeJeton;
import fr.erpmaison.domaine.Utilisateur;
import fr.erpmaison.erreur.LienInvalide;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Les jetons des liens envoyes par e-mail.
 *
 * <p>Un jeton est une chaine de 43 caracteres tiree au hasard. Il n'est
 * enregistre que sous forme d'empreinte (SHA-256) : le jeton lui-meme n'existe
 * que dans l'e-mail. Pour verifier un lien, on calcule l'empreinte du jeton
 * recu et on la cherche en base.</p>
 *
 * <p>Un nouveau lien remplace les precedents du meme type : seul le dernier
 * e-mail recu fonctionne.</p>
 */
@Service
public class JetonService {

    private static final SecureRandom HASARD = new SecureRandom();

    private final JetonCompteDepot jetons;

    public JetonService(JetonCompteDepot jetons) {
        this.jetons = jetons;
    }

    /** Cree un lien pour cette personne et renvoie le jeton, a placer dans l'e-mail. */
    @Transactional
    public String emettre(Utilisateur utilisateur, TypeJeton type) {
        jetons.deleteByUtilisateurAndTypeAndUtiliseLeIsNull(utilisateur, type);
        byte[] octets = new byte[32];
        HASARD.nextBytes(octets);
        String jeton = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        jetons.save(new JetonCompte(utilisateur, type, empreinte(jeton)));
        return jeton;
    }

    /** Le lien correspondant a ce jeton, s'il marche encore ; sinon une erreur LienInvalide. */
    @Transactional(readOnly = true)
    public JetonCompte valide(String jeton, TypeJeton type) {
        JetonCompte trouve = jetons.findByEmpreinteAndType(empreinte(jeton), type)
                .orElseThrow(() -> new LienInvalide(messageInvalide(type)));
        if (!trouve.estUtilisable(Instant.now())) {
            throw new LienInvalide(messageInvalide(type));
        }
        return trouve;
    }

    /** Le lien a servi : il ne marchera plus. */
    @Transactional
    public void marquerUtilise(JetonCompte jeton) {
        jeton.setUtiliseLe(Instant.now());
        jetons.save(jeton);
    }

    /** Le dernier lien de ce type a-t-il ete envoye il y a moins de deux minutes ? */
    @Transactional(readOnly = true)
    public boolean envoyeIlYaPeu(Utilisateur utilisateur, TypeJeton type) {
        return jetons.findFirstByUtilisateurAndTypeOrderByCreeLeDesc(utilisateur, type)
                .map(dernier -> dernier.getCreeLe().isAfter(Instant.now().minusSeconds(120)))
                .orElse(false);
    }

    static String empreinte(String jeton) {
        try {
            byte[] hache = MessageDigest.getInstance("SHA-256")
                    .digest((jeton == null ? "" : jeton).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hache);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 est toujours disponible en Java", impossible);
        }
    }

    private static String messageInvalide(TypeJeton type) {
        return type == TypeJeton.INVITATION
                ? "Ce lien d'invitation a expiré ou a déjà servi. Demandez à l'administrateur de votre "
                  + "organisation de vous renvoyer une invitation."
                : "Ce lien a expiré ou a déjà servi. Refaites une demande avec « Mot de passe oublié ? ».";
    }
}
