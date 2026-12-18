/*
  Les filtres et les totaux d'une app du Studio, communs a toutes ses vues
  (tableur, cartes, calendrier, liste). Module JavaScript moderne, sans bibliotheque.

  Les filtres : un menu « ＋ Filtrer » propose les champs de l'app ; chaque
  filtre choisi devient une petite pastille avec sa liste de valeurs et une croix :

     [ Groupe : Enfants ▾  × ]   [ Payée : non ▾  × ]   [ ＋ Filtrer ▾ ]   Effacer les filtres

     - liste de choix, lien  → une des valeurs (ou « (vide) ») ;
     - oui / non             → oui ou non ;
     - date                  → cette semaine, ce mois-ci, le mois dernier, cette année,
                                a venir, passees, vide ;
     - les autres champs     → rempli ou vide (la recherche sert pour le texte).

  Les filtres choisis sont retenus par le navigateur, app par app : on les
  retrouve en revenant (rien n'est envoye au serveur, ils ne genent personne).

  Les totaux : sous les filtres, pour les fiches affichees (apres recherche et filtres) :
     - nombre      → total et moyenne (« Montant : 840 au total · moyenne 70 ») ;
     - oui / non   → combien de oui et de non ;
     - liste de choix (8 valeurs au plus) → combien de fiches par valeur.

  Utilisation par une vue :
     preparerFiltres(colonnes, appId, dessiner)  une fois, apres le chargement ;
     ligne => passe(ligne)                        pour garder une fiche ;
     afficherTotaux(lignesAffichees)              a chaque dessin.
*/

import { element } from './studio-commun.js';

/** Les zones de la page (gabarits studio/vue.html et studio/app.html). */
const zoneFiltres = document.getElementById('vue-filtres');
const zoneTotaux = document.getElementById('vue-totaux');

/** Les choix d'un filtre de date : valeur → texte. */
const PERIODES = [
  ['semaine', 'cette semaine'], ['mois', 'ce mois-ci'], ['mois-dernier', 'le mois dernier'],
  ['annee', 'cette année'], ['a-venir', 'à venir'], ['passees', 'passées'], ['vide', '(vide)']
];

/** Valeur speciale d'un filtre de liste : la case est vide. */
const VIDE = '∅';

/** Au-dela de ce nombre de valeurs, une liste de choix n'a pas de total par valeur (trop long). */
const VALEURS_MAX_TOTAL = 8;

/** Les nombres a la belge : « 1 250,5 ». */
const FORMAT = new Intl.NumberFormat('fr-BE', { maximumFractionDigits: 2 });

/** L'etat des filtres : colonnes de l'app, filtres actifs (cle de colonne → valeur), cle de memoire. */
const etat = { colonnes: [], actifs: new Map(), memoire: '', quandChange: () => {} };

// ============================================================ preparation

/**
 * Prepare les filtres d'une app : relit ceux retenus par le navigateur, puis
 * dessine la barre. A appeler une fois, quand les colonnes sont connues.
 * @param {Array<{cle: string, nom: string, type: string, cache: boolean, options: Array}>} colonnes
 *   les champs de l'app (GrilleService.Colonne)
 * @param {string|number} appId le numero de l'app (pour retenir ses filtres a part)
 * @param {() => void} quandChange appele a chaque changement de filtre (la vue se redessine)
 */
export function preparerFiltres(colonnes, appId, quandChange) {
  etat.colonnes = colonnes.filter(c => !c.cache);
  etat.memoire = `erp-filtres-app-${appId}`;
  etat.quandChange = quandChange;
  etat.actifs = new Map();
  // Les filtres retenus : seulement ceux dont le champ existe encore et dont la valeur est connue.
  try {
    const retenus = JSON.parse(localStorage.getItem(etat.memoire) ?? '{}');
    for (const [cle, valeur] of Object.entries(retenus)) {
      const colonne = etat.colonnes.find(c => c.cle === cle);
      if (colonne && choixDuFiltre(colonne).some(([v]) => v === valeur)) etat.actifs.set(cle, valeur);
    }
  } catch {
    // Navigateur sans memoire (navigation privee...) : on part sans filtre.
  }
  dessinerFiltres();
}

/**
 * Les valeurs proposees par le filtre d'un champ.
 * @param {{type: string, options: Array<{valeur: string, libelle: string}>}} colonne le champ
 * @returns {Array<[string, string]>} les choix : [valeur, texte affiche]
 */
function choixDuFiltre(colonne) {
  switch (colonne.type) {
    case 'CHOIX':
    case 'LIEN':
      return [...colonne.options.map(o => [o.valeur, o.libelle]), [VIDE, '(vide)']];
    case 'OUI_NON':
      return [['oui', 'oui'], ['non', 'non']];
    case 'DATE':
      return PERIODES;
    default:
      return [['rempli', 'rempli'], ['vide', 'vide']];
  }
}

// ============================================================ filtrage

/**
 * Dit si une fiche passe tous les filtres actifs.
 * @param {{cases: Object<string, {valeur: string, texte: string}>}} ligne la fiche
 * @returns {boolean} true si elle doit etre affichee
 */
export function passe(ligne) {
  for (const [cle, voulu] of etat.actifs) {
    const colonne = etat.colonnes.find(c => c.cle === cle);
    const valeur = ligne.cases[cle]?.valeur ?? '';
    if (colonne && !correspond(colonne.type, valeur, voulu)) return false;
  }
  return true;
}

/**
 * Dit si une valeur correspond au choix d'un filtre.
 * @param {string} type   la sorte du champ (« DATE »)
 * @param {string} valeur la valeur de la fiche (« 2026-12-18 », « true », « 12 »)
 * @param {string} voulu  le choix du filtre (« mois », « oui », « Enfants »)
 * @returns {boolean} true si elle correspond
 */
function correspond(type, valeur, voulu) {
  switch (type) {
    case 'CHOIX':
    case 'LIEN':
      return voulu === VIDE ? valeur === '' : valeur === voulu;
    case 'OUI_NON':
      return (valeur === 'true') === (voulu === 'oui');
    case 'DATE':
      return dansLaPeriode(valeur, voulu);
    default:
      return (valeur !== '') === (voulu === 'rempli');
  }
}

/**
 * Une date du calendrier en texte « 2026-12-18 » (heure locale, pas UTC).
 * @param {Date} date la date
 * @returns {string} la date au format des fiches
 */
function iso(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

/**
 * Dit si une date tombe dans une periode du filtre. Les dates « 2026-12-18 »
 * se comparent comme du texte : l'ordre alphabetique est l'ordre du temps.
 * @param {string} valeur la date de la fiche, ou vide
 * @param {string} periode la periode choisie (« mois », « a-venir »...)
 * @returns {boolean} true si la date est dans la periode
 */
function dansLaPeriode(valeur, periode) {
  if (periode === 'vide') return valeur === '';
  if (!valeur) return false;
  const maintenant = new Date();
  const aujourdhui = iso(maintenant);
  switch (periode) {
    case 'semaine': {
      // Du lundi au dimanche de cette semaine (getDay : 0 = dimanche).
      const lundi = new Date(maintenant.getFullYear(), maintenant.getMonth(), maintenant.getDate() - ((maintenant.getDay() + 6) % 7));
      const dimanche = new Date(lundi.getFullYear(), lundi.getMonth(), lundi.getDate() + 6);
      return valeur >= iso(lundi) && valeur <= iso(dimanche);
    }
    case 'mois':
      return valeur.startsWith(aujourdhui.slice(0, 7));
    case 'mois-dernier':
      return valeur.startsWith(iso(new Date(maintenant.getFullYear(), maintenant.getMonth() - 1, 1)).slice(0, 7));
    case 'annee':
      return valeur.startsWith(aujourdhui.slice(0, 4));
    case 'a-venir':
      return valeur >= aujourdhui;
    case 'passees':
      return valeur < aujourdhui;
    default:
      return true;
  }
}

/** @returns {number} le nombre de filtres actifs (0 : tout est affiche) */
export function nombreDeFiltres() {
  return etat.actifs.size;
}

// ============================================================ la barre des filtres

/** Retient les filtres dans le navigateur, puis previent la vue. */
function changer() {
  try {
    localStorage.setItem(etat.memoire, JSON.stringify(Object.fromEntries(etat.actifs)));
  } catch {
    // Sans memoire, les filtres marchent quand meme, le temps de la visite.
  }
  dessinerFiltres();
  etat.quandChange();
}

/** Dessine la barre : une pastille par filtre actif, le menu « ＋ Filtrer », « Effacer ». */
function dessinerFiltres() {
  if (!zoneFiltres) return;
  zoneFiltres.hidden = !etat.colonnes.length;
  const pastilles = [];
  for (const [cle, valeur] of etat.actifs) {
    const colonne = etat.colonnes.find(c => c.cle === cle);
    pastilles.push(pastille(colonne, valeur));
  }

  // Le menu des champs qui n'ont pas encore de filtre.
  const libres = etat.colonnes.filter(c => !etat.actifs.has(c.cle));
  const elements = [...pastilles];
  if (libres.length) {
    const menu = document.createElement('select');
    menu.className = 'filtre-ajout';
    menu.setAttribute('aria-label', 'Ajouter un filtre');
    menu.append(new Option('＋ Filtrer', ''));
    libres.forEach(c => menu.append(new Option(c.nom, c.cle)));
    menu.addEventListener('change', () => {
      const colonne = etat.colonnes.find(c => c.cle === menu.value);
      if (!colonne) return;
      etat.actifs.set(colonne.cle, choixDuFiltre(colonne)[0][0]); // la premiere valeur, a changer ensuite
      changer();
      // Le clavier passe sur la liste du nouveau filtre, pour choisir sa valeur tout de suite.
      zoneFiltres.querySelector(`[data-cle="${colonne.cle}"] select`)?.focus();
    });
    elements.push(menu);
  }
  if (etat.actifs.size) {
    const effacer = element('button', 'filtres-effacer', 'Effacer les filtres');
    effacer.type = 'button';
    effacer.addEventListener('click', () => {
      etat.actifs.clear();
      changer();
    });
    elements.push(effacer);
  }
  zoneFiltres.replaceChildren(...elements);
}

/**
 * La pastille d'un filtre actif : le nom du champ, la liste de ses valeurs, une croix.
 * @param {{cle: string, nom: string}} colonne le champ filtre
 * @param {string} valeur la valeur choisie
 * @returns {HTMLElement} la pastille
 */
function pastille(colonne, valeur) {
  const zone = element('span', 'filtre-actif');
  zone.dataset.cle = colonne.cle;
  const liste = document.createElement('select');
  liste.setAttribute('aria-label', `Filtre ${colonne.nom}`);
  choixDuFiltre(colonne).forEach(([v, texte]) => liste.append(new Option(texte, v, false, v === valeur)));
  liste.addEventListener('change', () => {
    etat.actifs.set(colonne.cle, liste.value);
    changer();
  });
  const retirer = element('button', 'filtre-retirer', '×');
  retirer.type = 'button';
  retirer.setAttribute('aria-label', `Retirer le filtre ${colonne.nom}`);
  retirer.addEventListener('click', () => {
    etat.actifs.delete(colonne.cle);
    changer();
  });
  zone.append(element('span', 'filtre-nom', `${colonne.nom} :`), liste, retirer);
  return zone;
}

// ============================================================ les totaux

/**
 * Calcule les totaux des fiches affichees, champ par champ.
 * @param {Array<{cases: Object}>} lignes les fiches affichees
 * @returns {Array<{nom: string, type: string, somme?: number, moyenne?: number,
 *   oui?: number, non?: number, parValeur?: Array<[string, number]>}>} un total par champ qui en a un
 */
export function calculerTotaux(lignes) {
  const totaux = [];
  for (const colonne of etat.colonnes) {
    const valeurs = lignes.map(l => l.cases[colonne.cle]?.valeur ?? '');
    if (colonne.type === 'NOMBRE') {
      const nombres = valeurs.filter(v => v !== '').map(Number).filter(Number.isFinite);
      if (!nombres.length) continue;
      const somme = nombres.reduce((a, b) => a + b, 0);
      totaux.push({ nom: colonne.nom, type: colonne.type, somme, moyenne: somme / nombres.length });
    } else if (colonne.type === 'OUI_NON') {
      const oui = valeurs.filter(v => v === 'true').length;
      totaux.push({ nom: colonne.nom, type: colonne.type, oui, non: valeurs.length - oui });
    } else if (colonne.type === 'CHOIX' && colonne.options.length <= VALEURS_MAX_TOTAL) {
      const parValeur = colonne.options.map(o => [o.libelle, valeurs.filter(v => v === o.valeur).length])
        .filter(([, n]) => n > 0);
      if (parValeur.length) totaux.push({ nom: colonne.nom, type: colonne.type, parValeur });
    }
  }
  return totaux;
}

/**
 * Affiche les totaux des fiches affichees (sous les filtres). Rien s'il n'y a ni
 * nombre, ni oui / non, ni liste de choix courte.
 * @param {Array<{cases: Object}>} lignes les fiches affichees
 */
export function afficherTotaux(lignes) {
  if (!zoneTotaux) return;
  const totaux = lignes.length ? calculerTotaux(lignes) : [];
  zoneTotaux.hidden = !totaux.length;
  zoneTotaux.replaceChildren(...totaux.map(total => {
    const tuile = element('div', `total total-${total.type.toLowerCase().replace('_', '-')}`);
    tuile.append(element('span', 'total-nom', total.nom));
    if (total.type === 'NOMBRE') {
      tuile.append(element('strong', 'total-valeur', FORMAT.format(total.somme)),
        element('span', 'total-detail', `au total · moyenne ${FORMAT.format(total.moyenne)}`));
    } else if (total.type === 'OUI_NON') {
      tuile.append(element('strong', 'total-valeur', `${total.oui} oui`),
        element('span', 'total-detail', `${total.non} non`));
    } else {
      tuile.append(element('span', 'total-detail',
        total.parValeur.map(([texte, n]) => `${texte} ${n}`).join(' · ')));
    }
    return tuile;
  }));
}

/**
 * La somme d'une colonne de nombres, pour la ligne « Total » du tableur.
 * @param {Array<{cases: Object}>} lignes les fiches affichees
 * @param {string} cle la cle de la colonne (« c12 »)
 * @returns {string} la somme lisible (« 1 250,5 »), ou vide si la colonne n'a aucun nombre
 */
export function sommeLisible(lignes, cle) {
  const nombres = lignes.map(l => l.cases[cle]?.valeur ?? '').filter(v => v !== '').map(Number).filter(Number.isFinite);
  return nombres.length ? FORMAT.format(nombres.reduce((a, b) => a + b, 0)) : '';
}
