/*
  Le calendrier d'une app du Studio (gabarit studio/vue.html, vue « calendrier »).
  Chaque fiche est placee au jour de son PREMIER champ date ; son titre est le
  premier autre champ rempli. Un clic sur une fiche l'ouvre ; un clic sur « + »
  dans un jour cree une fiche a cette date (pour qui peut modifier).

  Sur un grand ecran (Fold ouvert, ordinateur) : la grille du mois.
  Sur un telephone : la liste des jours du mois qui ont des fiches.
*/

import { racine, base, filtre, compteur, dire, charger, contient, element } from './studio-commun.js';
import { preparerFiltres, passe, afficherTotaux } from './studio-filtres.js';

const JOURS = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'];
const MOIS = new Intl.DateTimeFormat('fr-BE', { month: 'long', year: 'numeric' });
const JOUR_LONG = new Intl.DateTimeFormat('fr-BE', { weekday: 'long', day: 'numeric', month: 'long' });

/** L'etat du calendrier : fiches, colonnes utiles, mois affiche, recherche. */
const etat = { colonnes: [], lignes: [], peutModifier: false, colonneDate: null, mois: debutDuMois(new Date()), recherche: '' };

/**
 * Le premier jour du mois d'une date.
 * @param {Date} date une date
 * @returns {Date} le 1er de son mois
 */
function debutDuMois(date) {
  return new Date(date.getFullYear(), date.getMonth(), 1);
}

/**
 * Une date au format enregistre (« 2026-12-24 »), sans decalage d'heure.
 * @param {Date} date une date
 * @returns {string} aaaa-mm-jj
 */
function iso(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

/**
 * Le titre d'une fiche : le premier champ rempli qui n'est pas la date.
 * @param {{cases: object}} ligne la fiche
 * @returns {string} son titre
 */
function titre(ligne) {
  for (const colonne of etat.colonnes) {
    if (colonne.cle === etat.colonneDate.cle) continue;
    const texte = ligne.cases[colonne.cle]?.texte;
    if (texte) return texte;
  }
  return 'Fiche';
}

/** @returns {Map<string, Array>} les fiches du mois affiche, rangees par jour (« 2026-12-24 ») */
function fichesParJour() {
  const prefixe = iso(etat.mois).slice(0, 7);
  const cherche = etat.recherche.toLowerCase();
  const parJour = new Map();
  for (const ligne of etat.lignes) {
    const jour = ligne.cases[etat.colonneDate.cle]?.valeur;
    if (!jour || !jour.startsWith(prefixe) || !contient(ligne, cherche) || !passe(ligne)) continue;
    if (!parJour.has(jour)) parJour.set(jour, []);
    parJour.get(jour).push(ligne);
  }
  return parJour;
}

/**
 * Un lien vers une fiche, colore.
 * @param {{id: number}} ligne la fiche
 * @returns {HTMLAnchorElement} le lien
 */
function pastille(ligne) {
  const lien = element('a', 'calendrier-fiche', titre(ligne));
  lien.href = `${base}/fiches/${ligne.id}`;
  return lien;
}

/**
 * Le bouton « + » qui cree une fiche a une date.
 * @param {string} jour la date (aaaa-mm-jj)
 * @returns {HTMLAnchorElement} le bouton
 */
function ajout(jour) {
  const lien = element('a', 'calendrier-ajout', '+');
  lien.href = `${base}/fiches/nouvelle?${etat.colonneDate.cle}=${jour}`;
  lien.title = 'Ajouter une fiche ce jour-là';
  lien.setAttribute('aria-label', `Ajouter une fiche le ${jour.split('-').reverse().join('/')}`);
  return lien;
}

/** Dessine le mois affiche : la barre de navigation, la grille et la liste. */
function dessiner() {
  const parJour = fichesParJour();
  const aujourdhui = iso(new Date());

  const barre = element('div', 'calendrier-barre');
  const precedent = element('button', 'bouton', '‹');
  precedent.type = 'button';
  precedent.setAttribute('aria-label', 'Mois précédent');
  precedent.addEventListener('click', () => changerMois(-1));
  const suivant = element('button', 'bouton', '›');
  suivant.type = 'button';
  suivant.setAttribute('aria-label', 'Mois suivant');
  suivant.addEventListener('click', () => changerMois(1));
  const ceMois = element('button', 'bouton', 'Aujourd\'hui');
  ceMois.type = 'button';
  ceMois.addEventListener('click', () => { etat.mois = debutDuMois(new Date()); dessiner(); });
  const nom = element('h2', 'calendrier-mois', MOIS.format(etat.mois));
  barre.append(precedent, nom, suivant, ceMois);

  // La grille : 7 colonnes, du lundi au dimanche.
  const grille = element('div', 'calendrier-grille');
  grille.setAttribute('role', 'grid');
  JOURS.forEach(j => grille.append(element('div', 'calendrier-entete', j)));
  const decalage = (etat.mois.getDay() + 6) % 7; // lundi = 0
  for (let i = 0; i < decalage; i++) grille.append(element('div', 'calendrier-jour calendrier-hors'));
  const nombreDeJours = new Date(etat.mois.getFullYear(), etat.mois.getMonth() + 1, 0).getDate();
  for (let n = 1; n <= nombreDeJours; n++) {
    const jour = iso(new Date(etat.mois.getFullYear(), etat.mois.getMonth(), n));
    const case_ = element('div', 'calendrier-jour');
    case_.setAttribute('role', 'gridcell');
    if (jour === aujourdhui) case_.classList.add('calendrier-aujourdhui');
    const tete = element('div', 'calendrier-numero');
    tete.append(element('span', '', String(n)));
    if (etat.peutModifier) tete.append(ajout(jour));
    case_.append(tete);
    (parJour.get(jour) ?? []).forEach(ligne => case_.append(pastille(ligne)));
    grille.append(case_);
  }

  // La liste (telephone) : les jours qui ont des fiches, plus aujourd'hui s'il est
  // dans ce mois, pour pouvoir y ajouter une fiche d'un appui (« + »).
  const liste = element('ol', 'calendrier-liste');
  const joursDeLaListe = new Set(parJour.keys());
  if (etat.peutModifier && aujourdhui.startsWith(iso(etat.mois).slice(0, 7))) joursDeLaListe.add(aujourdhui);
  [...joursDeLaListe].sort().forEach(jour => {
    const item = element('li', jour === aujourdhui ? 'calendrier-aujourdhui' : '');
    const [a, m, j] = jour.split('-').map(Number);
    const tete = element('h3', 'calendrier-liste-jour', JOUR_LONG.format(new Date(a, m - 1, j)));
    if (etat.peutModifier) tete.append(ajout(jour));
    item.append(tete);
    (parJour.get(jour) ?? []).forEach(ligne => item.append(pastille(ligne)));
    liste.append(item);
  });
  if (!joursDeLaListe.size) liste.append(element('li', 'vide', 'Rien ce mois-ci.'));

  racine.replaceChildren(barre, grille, liste);
  const total = [...parJour.values()].reduce((somme, fiches) => somme + fiches.length, 0);
  compteur.textContent = `${total} fiche(s) ce mois-ci`;
  // Les totaux portent sur les fiches du mois affiche.
  afficherTotaux([...parJour.values()].flat());
}

/**
 * Passe au mois precedent ou suivant.
 * @param {number} sens -1 pour reculer, 1 pour avancer
 */
function changerMois(sens) {
  etat.mois = new Date(etat.mois.getFullYear(), etat.mois.getMonth() + sens, 1);
  dessiner();
}

filtre?.addEventListener('input', () => {
  etat.recherche = filtre.value.trim();
  dessiner();
});

racine.addEventListener('keydown', (evenement) => {
  if (evenement.target !== racine) return;
  if (evenement.key === 'ArrowLeft' || evenement.key === 'PageUp') { evenement.preventDefault(); changerMois(-1); }
  if (evenement.key === 'ArrowRight' || evenement.key === 'PageDown') { evenement.preventDefault(); changerMois(1); }
});

(async () => {
  const donnees = await charger();
  if (!donnees) return;
  Object.assign(etat, { colonnes: donnees.colonnes, lignes: donnees.lignes, peutModifier: donnees.peutModifier });
  etat.colonneDate = etat.colonnes.find(c => c.type === 'DATE');
  if (!etat.colonneDate) {
    racine.replaceChildren(element('p', 'vide', 'Le calendrier demande un champ « Date » dans cette app.'));
    dire('');
    return;
  }
  preparerFiltres(etat.colonnes, racine.dataset.app, dessiner);
  dessiner();
  dire(`Fiches placées selon « ${etat.colonneDate.nom} ».`);
})();
