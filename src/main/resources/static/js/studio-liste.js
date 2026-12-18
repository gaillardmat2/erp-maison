/*
  Les filtres et les totaux de la vue « Liste » d'une app du Studio (gabarit
  studio/app.html). La liste elle-meme est dessinee par le serveur (avec sa
  recherche) ; ce script la complete :
    1. il lit toutes les fiches de l'app (GET donnees, comme les autres vues),
       car la liste n'affiche que les premiers champs ;
    2. il prepare les filtres (studio-filtres.js) ;
    3. a chaque changement, il cache les lignes qui ne passent pas les filtres
       (chaque ligne porte le numero de sa fiche : data-fiche) et met a jour
       le compteur et les totaux.
  Sans JavaScript, la liste et sa recherche marchent comme avant.
*/

import { racine, charger, dire } from './studio-commun.js';
import { preparerFiltres, passe, nombreDeFiltres, afficherTotaux } from './studio-filtres.js';

const compteur = document.getElementById('liste-compteur');
const videFiltres = document.getElementById('liste-vide-filtres');
/** Les lignes du tableau, une par fiche affichee par le serveur. */
const lignesHtml = [...document.querySelectorAll('tr[data-fiche]')];
/** Le texte du compteur ecrit par le serveur (« 3 fiche(s) sur 12 »), remis sans filtre. */
const compteurServeur = compteur?.textContent ?? '';

/** Les fiches lues (numero → fiche avec toutes ses cases). */
let fiches = new Map();

/**
 * Cache les lignes qui ne passent pas les filtres, puis met a jour le compteur et les totaux.
 * Les totaux portent sur les lignes affichees (recherche du serveur, puis filtres).
 */
function appliquer() {
  const affichees = [];
  let visibles = 0; // les lignes montrees, y compris celles d'une fiche inconnue
  for (const tr of lignesHtml) {
    const fiche = fiches.get(tr.dataset.fiche);
    // Une fiche inconnue (ajoutee entre-temps par quelqu'un d'autre) reste visible.
    const garder = !fiche || passe(fiche);
    tr.hidden = !garder;
    if (garder) visibles++;
    if (garder && fiche) affichees.push(fiche);
  }
  if (compteur) {
    compteur.textContent = nombreDeFiltres()
      ? `${affichees.length} fiche(s) sur ${fiches.size} avec les filtres`
      : compteurServeur;
  }
  if (videFiltres) videFiltres.hidden = !(lignesHtml.length && !visibles);
  afficherTotaux(affichees);
}

(async () => {
  const donnees = await charger();
  if (!donnees) return; // charger() a deja affiche le message d'erreur
  fiches = new Map(donnees.lignes.map(ligne => [String(ligne.id), ligne]));
  preparerFiltres(donnees.colonnes, racine.dataset.app, appliquer);
  appliquer();
  dire('');
})();
