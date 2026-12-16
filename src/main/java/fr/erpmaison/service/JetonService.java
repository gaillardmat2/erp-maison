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

    /** Generateur de hasard « cryptographique » : impossible a deviner. */
    private static final SecureRandom HASARD = new SecureRandom();

    private final JetonCompteDepot jetons;

    /**
     * Constructeur appele par Spring, qui fournit lui-meme le depot.
     *
     * @param jetons le depot des liens enregistres
     */
    public JetonService(JetonCompteDepot jetons) {
        this.jetons = jetons;
    }

    /**
     * Cree un nouveau lien pour cette personne. Les liens precedents du meme
     * type, pas encore utilises, sont supprimes. Seule l'empreinte du jeton
     * est enregistree en base.
     *
     * @param utilisateur le compte a qui le lien est destine
     * @param type        invitation ou reinitialisation (fixe la duree de validite)
     * @return le jeton en clair (43 caracteres), a placer dans le lien de l'e-mail ;
     *         il n'est garde nulle part ailleurs
     */
    @Transactional
    public String emettre(Utilisateur utilisateur, TypeJeton type) {
        jetons.deleteByUtilisateurAndTypeAndUtiliseLeIsNull(utilisateur, type);
        byte[] octets = new byte[32];
        HASARD.nextBytes(octets);
        String jeton = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        jetons.save(new JetonCompte(utilisateur, type, empreinte(jeton)));
        return jeton;
    }

    /**
     * Retrouve le lien qui correspond a ce jeton et verifie qu'il marche encore.
     *
     * @param jeton le jeton lu dans l'adresse ; peut etre null
     * @param type  le type de lien attendu (un jeton d'invitation ne sert pas
     *              a reinitialiser un mot de passe, et inversement)
     * @return le lien enregistre en base
     * @throws LienInvalide si le lien n'existe pas, est d'un autre type, a
     *         expire ou a deja servi
     */
    @Transactional(readOnly = true)
    public JetonCompte valide(String jeton, TypeJeton type) {
        JetonCompte trouve = jetons.findByEmpreinteAndType(empreinte(jeton), type)
                .orElseThrow(() -> new LienInvalide(messageInvalide(type)));
        if (!trouve.estUtilisable(Instant.now())) {
            throw new LienInvalide(messageInvalide(type));
        }
        return trouve;
    }

    /**
     * Note qu'un lien vient de partir par e-mail. Plus tard, la personne qui
     * le suivra aura prouve qu'elle recoit les e-mails de son adresse.
     *
     * @param jeton le jeton du lien, tel que renvoye par {@link #emettre}
     * @param type  la sorte de lien (invitation ou reinitialisation)
     */
    @Transactional
    public void noterEnvoiParEmail(String jeton, TypeJeton type) {
        jetons.findByEmpreinteAndType(empreinte(jeton), type)
                .ifPresent(lien -> {
                    lien.setParEmail(true);
                    jetons.save(lien);
                });
    }

    /**
     * Utilise un lien : le marque comme servi et, s'il etait parti par
     * e-mail, note que l'adresse de son titulaire est verifiee.
     *
     * @param lien le lien valide qui vient d'etre suivi
     */
    @Transactional
    public void consommer(JetonCompte lien) {
        if (lien.isParEmail()) {
            lien.getUtilisateur().setEmailVerifie(true);
        }
        marquerUtilise(lien);
    }

    /**
     * Note que le lien a servi : il ne marchera plus. Ne touche pas a
     * l'adresse : quand une personne suit un lien, appeler plutot
     * {@link #consommer}, qui verifie aussi l'adresse si le lien est parti
     * par e-mail.
     *
     * @param jeton le lien qui vient d'etre utilise
     */
    @Transactional
    public void marquerUtilise(JetonCompte jeton) {
        jeton.setUtiliseLe(Instant.now());
        jetons.save(jeton);
    }

    /**
     * Dit si le dernier lien de ce type a ete envoye il y a moins de deux
     * minutes. Sert a ne pas envoyer une rafale d'e-mails a la meme personne.
     *
     * @param utilisateur le compte concerne
     * @param type        le type de lien
     * @return true si un lien de ce type a ete cree il y a moins de 120 secondes
     */
    @Transactional(readOnly = true)
    public boolean envoyeIlYaPeu(Utilisateur utilisateur, TypeJeton type) {
        return jetons.findFirstByUtilisateurAndTypeOrderByCreeLeDesc(utilisateur, type)
                .map(dernier -> dernier.getCreeLe().isAfter(Instant.now().minusSeconds(120)))
                .orElse(false);
    }

    /**
     * Calcule l'empreinte SHA-256 d'un jeton : une suite de 64 caracteres
     * hexadecimaux, toujours la meme pour le meme jeton, mais dont on ne
     * peut pas retrouver le jeton. Pas « private » pour que les tests
     * puissent l'appeler.
     *
     * @param jeton le jeton en clair ; null est traite comme une chaine vide
     * @return l'empreinte, en hexadecimal (64 caracteres)
     */
    static String empreinte(String jeton) {
        try {
            byte[] hache = MessageDigest.getInstance("SHA-256")
                    .digest((jeton == null ? "" : jeton).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hache);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 est toujours disponible en Java", impossible);
        }
    }

    /**
     * Le message affiche quand un lien ne marche plus ; il dit quoi faire,
     * selon le type de lien.
     *
     * @param type le type du lien refuse
     * @return le message a afficher
     */
    private static String messageInvalide(TypeJeton type) {
        return type == TypeJeton.INVITATION
                ? "Ce lien d'invitation a expiré ou a déjà servi. Demandez à l'administrateur de votre "
                  + "organisation de vous renvoyer une invitation."
                : "Ce lien a expiré ou a déjà servi. Refaites une demande avec « Mot de passe oublié ? ».";
    }
}
