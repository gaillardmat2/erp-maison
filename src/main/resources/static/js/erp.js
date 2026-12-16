/*
  ERP maison - le seul script de l'application. Trois petites aides, aucune
  indispensable : sans JavaScript, chaque page fonctionne quand meme.

  1. data-envoi-auto : une liste deroulante qui envoie son formulaire des
     qu'on change de choix (selecteur d'organisation, role d'un membre).
  2. data-confirmer : un formulaire qui demande confirmation avant de
     s'envoyer (« Retirer Lina de l'organisation ? »).
  3. data-retour : un bouton qui ramene a la page precedente (page d'erreur).
  4. data-copier : un champ dont le texte se selectionne d'un clic (lien
     d'invitation a transmettre).
*/
(function () {
    'use strict';

    document.querySelectorAll('select[data-envoi-auto]').forEach(function (liste) {
        liste.addEventListener('change', function () {
            if (liste.form) {
                liste.form.submit();
            }
        });
    });

    document.querySelectorAll('form[data-confirmer]').forEach(function (formulaire) {
        formulaire.addEventListener('submit', function (evenement) {
            if (!window.confirm(formulaire.getAttribute('data-confirmer'))) {
                evenement.preventDefault();
            }
        });
    });

    document.querySelectorAll('[data-retour]').forEach(function (bouton) {
        bouton.addEventListener('click', function () {
            if (window.history.length > 1) {
                window.history.back();
            } else {
                window.location.href = '/';
            }
        });
    });

    document.querySelectorAll('[data-copier]').forEach(function (champ) {
        champ.addEventListener('focus', function () {
            champ.select();
        });
    });

    // La fenetre d'erreur s'ouvre en « modal » : le reste de la page attend
    // qu'on la ferme. showModal() ajoute le voile ; sans lui, elle reste
    // ouverte grace a l'attribut open.
    var fenetre = document.querySelector('dialog.fenetre-erreur[open]');
    if (fenetre && typeof fenetre.showModal === 'function') {
        fenetre.close();
        fenetre.showModal();
    }
})();
