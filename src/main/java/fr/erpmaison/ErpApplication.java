package fr.erpmaison;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Le point de depart de l'ERP.
 *
 * <p>Ou trouver quoi :</p>
 * <ul>
 *   <li>{@code domaine} : ce qui est enregistre en base (une classe = une table) ;</li>
 *   <li>{@code depot} : comment on lit et ecrit ces donnees ;</li>
 *   <li>{@code service} : les regles (qui peut faire quoi, ce qui est interdit) ;</li>
 *   <li>{@code web} : les pages, une classe par ecran ou groupe d'ecrans ;</li>
 *   <li>{@code securite} : la connexion et les droits ;</li>
 *   <li>{@code erreur} : ce qui se passe quand quelque chose ne va pas.</li>
 * </ul>
 * Le schema de ces liens est dans docs/dossier-technique.html.
 */
@SpringBootApplication
public class ErpApplication {

    public static void main(String[] args) {
        SpringApplication.run(ErpApplication.class, args);
    }
}
