/*
  ERP maison - le seul script de l'application. Cinq petites aides (plus
  l'ouverture de la fenetre d'erreur, en bas), aucune indispensable : sans
  JavaScript, chaque page fonctionne quand meme.

  Chaque aide est attachee aux elements HTML qui portent un attribut
  « data-... » : pour l'utiliser dans un gabarit, il suffit d'ajouter
  l'attribut, sans ecrire de JavaScript.

  1. data-envoi-auto : une liste deroulante qui envoie son formulaire des
     qu'on change de choix (selecteur d'organisation, role d'un membre).
  2. data-confirmer : un formulaire qui demande confirmation avant de
     s'envoyer (« Retirer Lina de l'organisation ? »).
  3. data-retour : un bouton qui ramene a la page precedente (page d'erreur).
  4. data-copier : un champ dont le texte se selectionne d'un clic (lien
     d'invitation a transmettre).
  5. data-montrer-si : une zone qui ne s'affiche que pour un choix precis
     d'une liste (Studio : « Choix possibles » seulement pour une liste de choix).

  Et, tout en haut (0) : dans le cadre d'apercu de l'Atelier IA, la page ne
  montre que l'app. Les vues du Studio et l'Atelier IA ont leurs propres
  modules (studio-*.js, atelier.js).

*/
// Tout le script est enferme dans une fonction qui s'execute aussitot :
// ses variables ne debordent pas sur le reste de la page. « use strict »
// fait signaler par le navigateur certaines erreurs qu'il tolererait sinon.
(function () {
    'use strict';

    // 0. Dans le cadre d'apercu de l'Atelier IA (la page est affichee dans une
    //    autre page, une « iframe ») : la classe mode-apercu masque l'en-tete,
    //    le lien de retour et l'administration (voir erp.css), pour ne montrer que l'app.

    if (window.self !== window.top) {
        document.documentElement.classList.add('mode-apercu');
    }

    // 1. data-envoi-auto : pour chaque liste deroulante marquee, quand le
    //    choix change, on envoie le formulaire qui la contient (s'il y en a un).

    document.querySelectorAll('select[data-envoi-auto]').forEach(function (liste) {
        liste.addEventListener('change', function () {
            if (liste.form) {
                liste.form.submit();
            }
        });
    });

    // 2. data-confirmer : avant l'envoi du formulaire, on affiche la question
    //    ecrite dans l'attribut. Si la personne clique « Annuler »,
    //    preventDefault() bloque l'envoi.
    document.querySelectorAll('form[data-confirmer]').forEach(function (formulaire) {
        formulaire.addEventListener('submit', function (evenement) {
            if (!window.confirm(formulaire.getAttribute('data-confirmer'))) {
                evenement.preventDefault();
            }
        });
    });

    // 3. data-retour : au clic, on revient a la page precedente de
    //    l'historique du navigateur ; s'il n'y en a pas (onglet ouvert
    //    directement sur cette page), on va a l'accueil.
    document.querySelectorAll('[data-retour]').forEach(function (bouton) {
        bouton.addEventListener('click', function () {
            if (window.history.length > 1) {
                window.history.back();
            } else {
                window.location.href = '/';
            }
        });
    });

    // 4. data-copier : quand le champ recoit le focus (clic ou touche Tab),
    //    tout son texte est selectionne, pret a etre copie.
    document.querySelectorAll('[data-copier]').forEach(function (champ) {
        champ.addEventListener('focus', function () {
            champ.select();
        });
    });

    // 5. data-montrer-si="type=CHOIX" : la zone ne s'affiche que si la liste
    //    nommee « type » vaut CHOIX (Studio : « Choix possibles » pour une liste
    //    de choix, « App liee » pour un lien). Sans script, tout reste visible.
    document.querySelectorAll('[data-montrer-si]').forEach(function (zone) {
        var regle = zone.getAttribute('data-montrer-si').split('=');
        var formulaire = zone.closest('form');
        var liste = formulaire && formulaire.querySelector('[name="' + regle[0] + '"]');
        if (!liste) {
            return;
        }
        var actualiser = function () {
            zone.hidden = liste.value !== regle[1];
        };
        liste.addEventListener('change', actualiser);
        // Apres un retour arriere, le navigateur peut remettre l'ancien choix
        // de la liste apres ce script : « pageshow » relance la mise a jour.
        window.addEventListener('pageshow', actualiser);
        actualiser();
    });

    // La fenetre d'erreur s'ouvre en « modal » : le reste de la page attend
    // qu'on la ferme. showModal() ajoute le voile ; sans lui, elle reste
    // ouverte grace a l'attribut open. On la ferme d'abord (close) car
    // showModal() refuse d'ouvrir une fenetre deja ouverte.
    var fenetre = document.querySelector('dialog.fenetre-erreur[open]');
    if (fenetre && typeof fenetre.showModal === 'function') {
        fenetre.close();
        fenetre.showModal();
    }
})();
