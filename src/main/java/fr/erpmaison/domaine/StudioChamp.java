package fr.erpmaison.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Arrays;
import java.util.List;

/**
 * Un champ d'une app du Studio : son nom, sa sorte (texte, date...), s'il est
 * obligatoire, et sa place dans la fiche.
 */
@Entity
@Table(name = "studio_champ")
public class StudioChamp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "app_id", nullable = false)
    private StudioApp app;

    @Column(nullable = false, length = 60)
    private String nom;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private TypeChamp type;

    @Column(nullable = false)
    private boolean obligatoire;

    /** L'ordre d'affichage : le plus petit en premier. Le premier champ est le titre de la fiche. */
    @Column(nullable = false)
    private int ordre;

    /** Pour CHOIX : les valeurs permises, une par ligne. Null sinon. */
    @Column(length = 2000)
    private String choix;

    /** Pour LIEN : le numero de l'app dont on choisit une fiche. Null sinon, ou si elle a ete supprimee. */
    @Column(name = "app_liee_id")
    private Long appLiee;

    /** Pour JPA. */
    protected StudioChamp() {
    }

    /**
     * Cree un champ.
     *
     * @param app         l'app a qui il appartient
     * @param nom         son nom (« Date d'achat »)
     * @param type        sa sorte
     * @param obligatoire true si une fiche ne peut pas etre enregistree sans lui
     * @param ordre       sa place (le plus petit en premier)
     * @param choix       pour CHOIX, les valeurs permises (une par ligne) ; null sinon
     * @param appLiee     pour LIEN, le numero de l'app liee ; null sinon
     */
    public StudioChamp(StudioApp app, String nom, TypeChamp type, boolean obligatoire, int ordre,
                       String choix, Long appLiee) {
        this.app = app;
        this.nom = nom;
        this.type = type;
        this.obligatoire = obligatoire;
        this.ordre = ordre;
        this.choix = choix;
        this.appLiee = appLiee;
    }

    /**
     * Les valeurs permises d'un champ CHOIX, une par ligne, sans lignes vides.
     *
     * @return la liste des choix (vide pour un autre type de champ)
     */
    public List<String> listeDesChoix() {
        if (choix == null) {
            return List.of();
        }
        return Arrays.stream(choix.split("\\R")).map(String::trim).filter(c -> !c.isEmpty()).toList();
    }

    // ----------------------------------------------------------- accesseurs

    /** @return l'identifiant technique (sert aussi de cle dans les valeurs des fiches) */
    public Long getId() {
        return id;
    }

    /** @return l'app a qui le champ appartient */
    public StudioApp getApp() {
        return app;
    }

    /** @return le nom du champ */
    public String getNom() {
        return nom;
    }

    /** @return la sorte de champ */
    public TypeChamp getType() {
        return type;
    }

    /** @return true si le champ doit etre rempli */
    public boolean isObligatoire() {
        return obligatoire;
    }

    /** @return la place du champ (le plus petit en premier) */
    public int getOrdre() {
        return ordre;
    }

    /**
     * Change la place du champ.
     *
     * @param ordre la nouvelle place
     */
    public void setOrdre(int ordre) {
        this.ordre = ordre;
    }

    /** @return pour CHOIX, les valeurs permises une par ligne ; null sinon */
    public String getChoix() {
        return choix;
    }

    /**
     * Oublie l'app liee (elle vient d'etre supprimee). Le champ reste, mais
     * n'accepte plus de valeur tant qu'il n'est pas recree ; il cesse aussi
     * d'etre obligatoire.
     */
    public void delier() {
        this.appLiee = null;
        // Un champ qui ne peut plus rien recevoir ne doit pas bloquer les fiches.
        this.obligatoire = false;
    }

    /** @return pour LIEN, le numero de l'app liee ; null sinon (ou si l'app liee a ete supprimee) */
    public Long getAppLiee() {
        return appLiee;
    }
}
