/*
  Le tableur d'une app du Studio (gabarit studio/vue.html, vue « grille ») : les fiches dans
  un tableau qu'on modifie comme un tableur. JavaScript moderne, sans aucune
  bibliotheque : rien a telecharger en plus, la page reste legere.

  Comment s'en servir :
    - cliquer une case la selectionne ; un second appui (ou double-clic, Entree,
      ou une lettre tapee) l'ouvre en modification ;
    - Entree enregistre et descend ; Tab enregistre et va a droite
      (Maj+Tab : a gauche) ; Echap annule ; les fleches se deplacent ;
    - Suppr efface la case selectionnee ;
    - la derniere ligne (« + ») sert a ajouter : la fiche est creee quand on
      quitte la ligne ;
    - chaque case est enregistree aussitot sur le serveur, qui la verifie
      (une date fausse revient en rouge avec son message).

  Echanges avec le serveur (StudioVuesController, via studio-commun.js), en JSON :
    GET  donnees                 -> { colonnes, lignes, peutModifier }
    POST cases                   { ficheId, champId, valeur } -> ligne a jour
    POST lignes                  { c12: ..., c13: ... }       -> nouvelle ligne
    POST lignes/{id}/suppression -> 204
*/

import { racine, filtre, compteur, appeler, dire, charger, contient } from './studio-commun.js';
import { preparerFiltres, passe, nombreDeFiltres, afficherTotaux, sommeLisible } from './studio-filtres.js';

/** L'etat de la grille : donnees du serveur, case selectionnee, ligne nouvelle. */
const etat = {
  colonnes: [],
  lignes: [],
  peutModifier: false,
  selection: { ligne: 0, colonne: 0 },
  edition: null,          // { td, colonne, saisie, ligne } pendant une modification
  nouvelle: {},           // les valeurs tapees dans la ligne « + »
  erreurs: new Map(),     // "ligne:cle" -> message
  refusees: new Map(),    // "ligne:cle" -> valeur refusee par le serveur, reproposee a la reouverture
  occupe: false,          // true pendant un envoi au serveur : clavier et clics attendent
  dejaAffichee: false,    // false au premier dessin : on ne fait pas defiler la page
  recherche: '',
  // Les fiches modifiees ou creees depuis le dernier changement de filtre : elles restent
  // affichees meme si elles ne passent plus les filtres, pour que la ligne ne disparaisse
  // pas sous les doigts (et que la selection ne saute pas sur une autre fiche).
  gardees: new Set()
};

// ------------------------------------------------------------ affichage

/** @returns {Array} les lignes qui passent la recherche et les filtres (studio-filtres.js) */
function lignesVisibles() {
  const cherche = etat.recherche.toLowerCase();
  return etat.lignes.filter(l => contient(l, cherche) && (passe(l) || etat.gardees.has(l.id)));
}

/** Redessine tout le tableau, a partir de l'etat. */
function dessiner() {
  const lignes = lignesVisibles();
  const table = document.createElement('table');
  table.className = 'grille';
  table.setAttribute('role', 'grid');
  table.setAttribute('aria-label', racine.dataset.nom);

  const entete = table.createTHead().insertRow();
  const diese = document.createElement('th');
  diese.scope = 'col';
  diese.className = 'grille-numero';
  diese.textContent = '#';
  entete.appendChild(diese);
  for (const colonne of etat.colonnes) {
    const th = document.createElement('th');
    th.scope = 'col';
    th.textContent = colonne.nom + (colonne.obligatoire ? ' *' : '');
    th.title = libelleType(colonne.type);
    entete.appendChild(th);
  }

  const corps = table.createTBody();
  lignes.forEach((ligne, i) => corps.appendChild(dessinerLigne(ligne, i)));
  if (etat.peutModifier) {
    corps.appendChild(dessinerLigne({ id: null, cases: casesNouvelles() }, lignes.length));
  }

  // La ligne « Total » sous les colonnes de nombres (fiches affichees seulement).
  if (etat.colonnes.some(c => c.type === 'NOMBRE') && lignes.length) {
    const pied = table.createTFoot().insertRow();
    pied.className = 'grille-total';
    const titre = document.createElement('th');
    titre.scope = 'row';
    titre.className = 'grille-numero';
    titre.textContent = 'Σ';
    titre.title = 'Total des fiches affichées';
    pied.appendChild(titre);
    for (const colonne of etat.colonnes) {
      const td = document.createElement('td');
      if (colonne.type === 'NOMBRE') {
        td.className = 'grille-nombre';
        td.textContent = sommeLisible(lignes, colonne.cle);
      }
      pied.appendChild(td);
    }
  }

  racine.replaceChildren(table);
  const filtree = etat.recherche || nombreDeFiltres();
  compteur.textContent = `${lignes.length} fiche(s)` + (filtree ? ` sur ${etat.lignes.length}` : '');
  afficherTotaux(lignes);
  marquerSelection();
}

/**
 * Dessine une ligne.
 * @param {{id: ?number, cases: object}} ligne la ligne (id null : la ligne « + »)
 * @param {number} index sa place dans le tableau
 * @returns {HTMLTableRowElement} la ligne HTML
 */
function dessinerLigne(ligne, index) {
  const tr = document.createElement('tr');
  tr.dataset.index = index;
  if (ligne.id === null) tr.className = 'grille-nouvelle';

  const numero = document.createElement('th');
  numero.scope = 'row';
  numero.className = 'grille-numero';
  if (ligne.id === null) {
    // La ligne « + » : un bouton pour creer la fiche tout de suite.
    const ajouter = document.createElement('button');
    ajouter.type = 'button';
    ajouter.className = 'grille-ajouter';
    ajouter.textContent = '+';
    ajouter.title = 'Ajouter cette fiche (ou quittez simplement la ligne)';
    ajouter.setAttribute('aria-label', 'Ajouter la fiche tapée sur cette ligne');
    ajouter.addEventListener('click', async () => {
      if (etat.edition) await valider();
      await creer();
    });
    numero.appendChild(ajouter);
  } else {
    numero.textContent = index + 1;
    if (etat.peutModifier) {
      const effacer = document.createElement('button');
      effacer.type = 'button';
      effacer.className = 'grille-effacer';
      effacer.textContent = '×';
      effacer.title = 'Supprimer cette fiche';
      effacer.setAttribute('aria-label', `Supprimer la fiche ${index + 1}`);
      effacer.addEventListener('click', () => supprimer(ligne));
      numero.appendChild(effacer);
    }
  }
  tr.appendChild(numero);

  etat.colonnes.forEach((colonne, c) => {
    const td = document.createElement('td');
    td.dataset.ligne = index;
    td.dataset.colonne = c;
    td.setAttribute('role', 'gridcell');
    const contenu = ligne.cases[colonne.cle] || { valeur: '', texte: '' };
    td.textContent = contenu.texte;
    if (colonne.type === 'OUI_NON') td.classList.add('grille-case-oui-non', contenu.valeur === 'true' ? 'oui' : 'non');
    if (colonne.type === 'NOMBRE') td.classList.add('grille-nombre');
    if (colonne.cache) td.classList.add('grille-cachee');
    const erreur = etat.erreurs.get(`${ligne.id}:${colonne.cle}`);
    if (erreur) {
      td.classList.add('grille-erreur');
      td.title = erreur;
    }
    td.addEventListener('click', async () => {
      // Un clic dans la case en cours de modification (dans son champ de saisie) ne la ferme pas.
      if (etat.occupe || (etat.edition && etat.edition.td === td)) return;
      // Un appui sur la case deja selectionnee l'ouvre (pratique au doigt : pas de double appui).
      const dejaChoisie = !etat.edition && etat.selection.ligne === index && etat.selection.colonne === c;
      if (dejaChoisie) ouvrir();
      else await choisir(index, c);
    });
    td.addEventListener('dblclick', async () => {
      // Deja ouverte par le second clic (voir ci-dessus) : rien a faire.
      if (etat.occupe || (etat.edition && etat.edition.td === td)) return;
      // On attend la fin de choisir() (qui enregistre la case precedente) avant d'ouvrir celle-ci.
      await choisir(index, c);
      ouvrir();
    });
    tr.appendChild(td);
  });
  return tr;
}

/** @returns {object} les cases de la ligne « + », avec ce qui y a deja ete tape */
function casesNouvelles() {
  const cases = {};
  for (const colonne of etat.colonnes) {
    const valeur = etat.nouvelle[colonne.cle] ?? '';
    cases[colonne.cle] = { valeur, texte: texteProvisoire(colonne, valeur) };
  }
  return cases;
}

/**
 * Le texte a montrer pour une valeur pas encore enregistree.
 * @param {object} colonne la colonne
 * @param {string} valeur  la valeur tapee
 * @returns {string} le texte a afficher
 */
function texteProvisoire(colonne, valeur) {
  if (colonne.type === 'OUI_NON') return valeur === 'true' ? 'Oui' : 'Non';
  if (colonne.options.length) return colonne.options.find(o => o.valeur === valeur)?.libelle ?? '';
  if (colonne.type === 'DATE' && valeur) return valeur.split('-').reverse().join('/');
  return valeur;
}

/**
 * Le nom d'une sorte de champ, pour l'info-bulle de l'en-tete.
 * @param {string} type la sorte (« DATE »)
 * @returns {string} son nom (« Date »)
 */
function libelleType(type) {
  return { TEXTE: 'Texte', NOTES: 'Long texte', NOMBRE: 'Nombre', DATE: 'Date', OUI_NON: 'Oui / non',
    CHOIX: 'Liste de choix', EMAIL: 'E-mail', TELEPHONE: 'Téléphone', LIEN: 'Lien vers une autre app' }[type] ?? type;
}

// ------------------------------------------------------------ selection

/** @returns {number} le nombre de lignes du tableau, ligne « + » comprise */
function nombreDeLignes() {
  return lignesVisibles().length + (etat.peutModifier ? 1 : 0);
}

/**
 * Selectionne une case (et enregistre celle qu'on etait en train de modifier).
 * @param {number} ligne   la ligne
 * @param {number} colonne la colonne
 */
async function choisir(ligne, colonne) {
  if (etat.edition) await valider();
  const avant = etat.selection.ligne;
  etat.selection = {
    ligne: Math.max(0, Math.min(ligne, nombreDeLignes() - 1)),
    colonne: Math.max(0, Math.min(colonne, etat.colonnes.length - 1))
  };
  // On quitte la ligne « + » : c'est le moment de creer la fiche.
  if (estNouvelle(avant) && !estNouvelle(etat.selection.ligne)) await creer();
  marquerSelection();
}

/**
 * @param {number} index une place dans le tableau
 * @returns {boolean} true si c'est la ligne « + »
 */
function estNouvelle(index) {
  return etat.peutModifier && index === lignesVisibles().length;
}

/** Montre la case selectionnee (contour) et lui donne le focus clavier. */
function marquerSelection() {
  racine.querySelectorAll('td.grille-selection').forEach(td => td.classList.remove('grille-selection'));
  const td = caseSelectionnee();
  if (td) {
    td.classList.add('grille-selection');
    // Au premier dessin, on ne fait pas sauter la page jusqu'a la grille.
    if (etat.dejaAffichee) td.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  }
  etat.dejaAffichee = true;
}

/** @returns {?HTMLTableCellElement} la case selectionnee */
function caseSelectionnee() {
  const { ligne, colonne } = etat.selection;
  return racine.querySelector(`td[data-ligne="${ligne}"][data-colonne="${colonne}"]`);
}

// ------------------------------------------------------------ modification

/**
 * Ouvre la case selectionnee en modification.
 * @param {string} [premiereLettre] la lettre tapee pour l'ouvrir (elle remplace le contenu)
 */
function ouvrir(premiereLettre) {
  if (!etat.peutModifier || etat.edition || etat.occupe) return;
  const td = caseSelectionnee();
  const colonne = etat.colonnes[etat.selection.colonne];
  if (!td || colonne.cache) return;
  const index = etat.selection.ligne;
  // Une valeur refusee juste avant (case en rouge) est reproposee, pour la corriger.
  const refusee = etat.refusees.get(cleErreur(index, colonne));
  const actuelle = refusee ?? valeurDe(index, colonne);

  if (colonne.type === 'OUI_NON') {
    // Une case oui/non se coche d'un coup, sans champ de saisie.
    enregistrer(colonne, actuelle === 'true' ? 'false' : 'true');
    return;
  }

  let saisie;
  if (colonne.options.length || colonne.type === 'CHOIX' || colonne.type === 'LIEN') {
    saisie = document.createElement('select');
    saisie.add(new Option('—', ''));
    colonne.options.forEach(o => saisie.add(new Option(o.libelle, o.valeur)));
    saisie.value = actuelle;
  } else if (colonne.type === 'NOTES') {
    saisie = document.createElement('textarea');
    saisie.value = premiereLettre ?? actuelle;
  } else {
    saisie = document.createElement('input');
    saisie.type = colonne.type === 'DATE' ? 'date' : colonne.type === 'EMAIL' ? 'email'
      : colonne.type === 'TELEPHONE' ? 'tel' : 'text';
    if (colonne.type === 'NOMBRE') saisie.inputMode = 'decimal';
    saisie.value = premiereLettre ?? (colonne.type === 'NOMBRE' ? actuelle.replace('.', ',') : actuelle);
  }
  if (saisie.tagName === 'SELECT') {
    // Une liste se valide des qu'on choisit a la souris ou au doigt. Au clavier, les
    // fleches parcourent la liste (sous Windows elles declenchent aussi « change ») :
    // c'est alors Entree ou Tab qui valide.
    let auClavier = false;
    saisie.addEventListener('keydown', (e) => { auClavier = e.key.startsWith('Arrow') || e.key.length === 1; });
    saisie.addEventListener('pointerdown', () => { auClavier = false; });
    saisie.addEventListener('change', async () => {
      if (auClavier) return;
      if (etat.edition) await valider();
      racine.focus();
    });
  }
  saisie.className = 'grille-saisie';
  saisie.setAttribute('aria-label', colonne.nom);
  td.replaceChildren(saisie);
  td.classList.add('grille-en-cours');
  etat.edition = { td, colonne, saisie, ligne: index };
  saisie.focus();
  if (saisie.setSelectionRange && premiereLettre === undefined && saisie.type === 'text') saisie.select();
}

/**
 * La valeur enregistree d'une case.
 * @param {number} index   la ligne
 * @param {object} colonne la colonne
 * @returns {string} la valeur, ou vide
 */
function valeurDe(index, colonne) {
  if (estNouvelle(index)) return etat.nouvelle[colonne.cle] ?? '';
  return lignesVisibles()[index]?.cases[colonne.cle]?.valeur ?? '';
}

/** Termine la modification en cours et enregistre la valeur tapee. */
async function valider() {
  const { colonne, saisie, ligne } = etat.edition;
  etat.edition = null;
  await enregistrer(colonne, saisie.value, ligne);
}

/**
 * La cle d'une case pour les erreurs et les valeurs refusees.
 * @param {number} index   la ligne affichee
 * @param {object} colonne la colonne
 * @returns {string} « id-de-la-fiche:cle-du-champ » (« null:… » pour la ligne « + »)
 */
function cleErreur(index, colonne) {
  const id = estNouvelle(index) ? null : lignesVisibles()[index]?.id;
  return `${id}:${colonne.cle}`;
}

/** Abandonne la modification en cours (Echap) : la case reprend sa valeur. */
function annuler() {
  etat.edition = null;
  dessiner();
}

/**
 * Enregistre une valeur dans une case. Sur la ligne « + », elle est seulement
 * gardee : la fiche sera creee en quittant la ligne. Pendant l'envoi, la grille
 * est « occupee » : le clavier et les clics attendent, pour ne rien perdre.
 * @param {object} colonne la colonne
 * @param {string} valeur  la valeur tapee
 * @param {number} [index] la ligne (par defaut, celle de la case selectionnee)
 */
async function enregistrer(colonne, valeur, index = etat.selection.ligne) {
  if (estNouvelle(index)) {
    etat.nouvelle[colonne.cle] = valeur;
    dessiner();
    return;
  }
  const ligne = lignesVisibles()[index];
  if (!ligne) return;
  // Un nombre s'affiche « 12,5 » mais s'enregistre « 12.5 » : on compare les deux sous la meme forme.
  const comparable = colonne.type === 'NOMBRE' ? valeur.replace(',', '.') : valeur;
  if ((ligne.cases[colonne.cle]?.valeur ?? '') === comparable && !etat.refusees.has(cleErreur(index, colonne))) {
    dessiner();
    return;
  }
  const cle = `${ligne.id}:${colonne.cle}`;
  etat.occupe = true;
  try {
    const reponse = await appeler('cases', { ficheId: ligne.id, champId: colonne.id, valeur });
    if (reponse.ok) {
      etat.erreurs.delete(cle);
      etat.refusees.delete(cle);
      remplacer(reponse.donnees);
      dire('Enregistré.');
    } else {
      etat.erreurs.set(cle, reponse.donnees?.message ?? 'Valeur refusée.');
      etat.refusees.set(cle, valeur);
      dire(`${colonne.nom} : ${reponse.donnees?.message ?? 'valeur refusée.'}`, true);
    }
  } finally {
    etat.occupe = false;
  }
  dessiner();
}

/**
 * Remplace une ligne par sa version a jour renvoyee par le serveur.
 * @param {{id: number, cases: object}} nouvelle la ligne a jour
 */
function remplacer(nouvelle) {
  const place = etat.lignes.findIndex(l => l.id === nouvelle.id);
  if (place >= 0) etat.lignes[place] = nouvelle;
  etat.gardees.add(nouvelle.id); // reste a sa place, meme si elle ne passe plus les filtres
}

/**
 * Cree la fiche de la ligne « + », si quelque chose y a ete tape. Une seule
 * creation a la fois (etat.occupe) : un double appui ne cree pas deux fiches.
 */
async function creer() {
  const valeurs = Object.fromEntries(Object.entries(etat.nouvelle).filter(([, v]) => v !== '' && v !== 'false'));
  if (!Object.keys(valeurs).length || etat.occupe) return;
  etat.occupe = true;
  let reponse;
  try {
    reponse = await appeler('lignes', etat.nouvelle);
  } finally {
    etat.occupe = false;
  }
  if (reponse.ok) {
    etat.lignes.push(reponse.donnees);
    etat.gardees.add(reponse.donnees.id); // visible meme si elle ne passe pas les filtres
    etat.nouvelle = {};
    [...etat.erreurs.keys()].filter(k => k.startsWith('null:')).forEach(k => etat.erreurs.delete(k));
    dire(passe(reponse.donnees) ? 'Fiche ajoutée.'
      : 'Fiche ajoutée. Elle ne passe pas les filtres : elle sera cachée au prochain changement de filtre.');
  } else {
    const champs = reponse.donnees?.champs ?? {};
    Object.entries(champs).forEach(([cle, message]) => etat.erreurs.set(`null:${cle}`, message));
    dire(reponse.donnees?.message ?? 'Fiche refusée : corrigez les cases en rouge.', true);
    etat.selection.ligne = lignesVisibles().length; // on reste sur la ligne « + »
  }
  dessiner();
}

/**
 * Supprime une fiche, apres confirmation.
 * @param {{id: number}} ligne la ligne a supprimer
 */
async function supprimer(ligne) {
  if (!confirm('Supprimer cette fiche ? C\'est définitif.')) return;
  const reponse = await appeler(`lignes/${ligne.id}/suppression`, {});
  if (reponse.ok) {
    etat.lignes = etat.lignes.filter(l => l.id !== ligne.id);
    dire('Fiche supprimée.');
    dessiner();
  } else {
    dire(reponse.donnees?.message ?? 'Suppression refusée.', true);
  }
}

// ------------------------------------------------------------ clavier

racine.addEventListener('keydown', async (evenement) => {
  const { key, shiftKey } = evenement;
  const { ligne, colonne } = etat.selection;
  // Sur un bouton de la grille (« × », « + »), Entree et Espace gardent leur role : cliquer.
  if (evenement.target.tagName === 'BUTTON') return;
  // Pendant un envoi au serveur, on attend (sinon la saisie serait perdue au redessin).
  if (etat.occupe) {
    if (key !== 'Tab') evenement.preventDefault();
    return;
  }

  if (etat.edition) {
    const multiligne = etat.edition.saisie.tagName === 'TEXTAREA';
    if (key === 'Escape') { evenement.preventDefault(); annuler(); racine.focus(); }
    else if (key === 'Enter' && !(multiligne && shiftKey)) {
      evenement.preventDefault();
      await valider();
      if (estNouvelle(ligne)) {
        // Sur la ligne « + », Entree avance vers la droite ; apres la derniere case, la fiche
        // est creee et on repart au debut de la nouvelle ligne « + ».
        if (colonne === etat.colonnes.length - 1) {
          await creer();
          if (!Object.keys(etat.nouvelle).length) {
            etat.selection = { ligne: lignesVisibles().length, colonne: 0 };
            marquerSelection();
          }
        } else {
          await choisir(ligne, colonne + 1);
        }
      } else {
        await choisir(ligne + 1, colonne);
      }
      racine.focus();
    } else if (key === 'Tab') {
      evenement.preventDefault();
      await valider();
      await choisir(ligne, colonne + (shiftKey ? -1 : 1));
      racine.focus();
    }
    return;
  }

  const deplacements = { ArrowUp: [-1, 0], ArrowDown: [1, 0], ArrowLeft: [0, -1], ArrowRight: [0, 1] };
  if (deplacements[key]) {
    evenement.preventDefault();
    await choisir(ligne + deplacements[key][0], colonne + deplacements[key][1]);
  } else if (key === 'Tab') {
    // Au bord de la grille, Tab sort vers le reste de la page (on n'enferme pas le clavier).
    const auBord = shiftKey ? colonne === 0 : colonne === etat.colonnes.length - 1;
    if (auBord) return;
    evenement.preventDefault();
    await choisir(ligne, colonne + (shiftKey ? -1 : 1));
  } else if (key === 'Enter' || key === 'F2' || key === ' ') {
    evenement.preventDefault();
    ouvrir();
  } else if ((key === 'Delete' || key === 'Backspace') && etat.peutModifier) {
    evenement.preventDefault();
    const col = etat.colonnes[colonne];
    if (!col.cache && col.type !== 'OUI_NON') await enregistrer(col, '');
  } else if (key.length === 1 && !evenement.ctrlKey && !evenement.metaKey) {
    // Une lettre tapee ouvre la case et remplace son contenu, comme un tableur.
    const col = etat.colonnes[colonne];
    if (!['CHOIX', 'LIEN', 'DATE', 'OUI_NON'].includes(col.type)) {
      evenement.preventDefault();
      ouvrir(key);
    }
  }
});

// Un clic hors de la case en cours l'enregistre (sur telephone, pas de touche Entree a portee).
document.addEventListener('click', async (evenement) => {
  if (etat.edition && !etat.edition.td.contains(evenement.target)) {
    await valider();
  }
});

filtre?.addEventListener('input', () => {
  etat.recherche = filtre.value.trim();
  etat.gardees.clear();
  etat.selection = { ligne: 0, colonne: etat.selection.colonne };
  dessiner();
});

// ------------------------------------------------------------ demarrage

(async () => {
  const donnees = await charger();
  if (!donnees) return;
  Object.assign(etat, { colonnes: donnees.colonnes, lignes: donnees.lignes, peutModifier: donnees.peutModifier });
  if (!etat.colonnes.length) {
    racine.innerHTML = '<p class="vide">Cette app n\'a pas encore de champ.</p>';
    return;
  }
  preparerFiltres(etat.colonnes, racine.dataset.app, () => {
    etat.gardees.clear(); // nouveaux filtres : on repart des fiches qui les passent
    etat.selection = { ligne: 0, colonne: etat.selection.colonne };
    dessiner();
  });
  dessiner();
  dire(etat.peutModifier ? 'Cliquez sur une case pour la modifier.' : 'Consultation seulement.');
})();
