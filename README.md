# ERP maison

Plateforme d'apps et de sites pour plusieurs organisations (clubs, associations, petites
entreprises), dans l'esprit d'Odoo. L'app [Présences](https://github.com/gaillardmat2/presence-app)
s'y branche.

**État : étape 8 en cours.** Organisations, comptes, membres et rôles, lanceur d'apps, journal (étape 1) ;
invitations par e-mail et mot de passe oublié (étape 2) ; connexion unique : « Se connecter avec
l'ERP » dans Présences, en OpenID Connect (étape 3) ; annuaire partagé avec Présences (étape 4) ;
le Studio, pour créer des apps sans coder, avec des droits par app : qui voit, qui modifie (étape 5) ;
le site web public du club, fait avec un éditeur à blocs, relié au Studio (étape 6) ;
les sites codés, branchés sur la connexion unique et l'API (étape 7) ; des apps vraiment utiles :
vues tableur, calendrier et cartes, et l'Atelier IA pour créer une app en discutant avec Claude
(étape 8, en cours ; l'Atelier demande la variable `ANTHROPIC_API_KEY`) ; un éditeur de site visuel,
en glisser-déposer, avec sections en colonnes ou en placement libre, styles, animations et thèmes (étape 9, en cours).

Chaque fonction du code est commentée (ce qu'elle fait, ses paramètres, ce qu'elle renvoie), pour qu'un
développeur débutant puisse s'y retrouver.

## Documentation

- [Dossier technique](docs/dossier-technique.html) : comment l'ERP est construit, avec les schémas
  des liens entre modules. À lire avant de toucher au code.
- [Guide d'utilisation](docs/guide.html) : pour les personnes qui utilisent l'ERP.

Les deux sont aussi servis par l'ERP sur `/docs/dossier-technique.html` et `/docs/guide.html`.

## Lancer sur son poste

Java 21 et Maven (ou IntelliJ) :

```
mvn spring-boot:run
```

Puis `http://localhost:8080`, compte `admin@erp.local` / `admin12345`. La base H2 est dans `data/` ;
la supprimer pour repartir de zéro. Sur le poste, aucun e-mail ne part : le lien d'invitation s'affiche à
l'administrateur.

## Technique

Spring Boot 3.3.5, Java 21, Thymeleaf, Spring Security, Spring Authorization Server, JPA, Flyway. PostgreSQL (Supabase) en
production (schéma `erp`, base partagée avec Présences), H2 sur le poste et pendant les tests. E-mails
par l'API de Brevo. Déploiement Docker sur Render (`render.yaml`).
Tests à chaque poussée par GitHub Actions.
