package fr.erpmaison.securite;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

import java.io.Serializable;

/**
 * L'organisation sur laquelle la personne travaille en ce moment.
 *
 * <p>{@code @SessionScope} : chaque personne connectee a sa propre valeur,
 * gardee le temps de sa session. Quelqu'un qui appartient a deux clubs passe
 * de l'un a l'autre avec le selecteur en haut de page.</p>
 *
 * <p>Ce n'est qu'une preference : {@link Droits} verifie a chaque requete que
 * la personne est bien membre de cette organisation.</p>
 */
@Component
@SessionScope
public class OrganisationCourante implements Serializable {

    private Long id;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
