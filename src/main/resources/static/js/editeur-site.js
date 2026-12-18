/*
  L'editeur visuel du site (gabarit site/page.html) : on construit la page
  directement a l'ecran, en glissant des blocs, et on regle chaque bloc et
  chaque section dans le panneau de droite.

  Comment c'est organise :
    - « etat.mise » est la mise en page (comme MiseEnPage en Java) :
      des sections ; chacune en COLONNES (des colonnes de blocs) ou LIBRE
      (des blocs poses a une position x/y, avec une largeur l) ;
    - toute modification passe par changer() : elle garde l'etat precedent
      (pour « annuler »), redessine la page et programme l'enregistrement ;
    - l'enregistrement part tout seul (POST JSON vers /site/pages/{id}/contenu)
      un instant apres le dernier changement ; le serveur verifie tout et
      renvoie les cases refusees, affichees en rouge ;
    - le glisser-deposer utilise les « pointer events » : il marche a la
      souris, au doigt et au stylet (Fold, tablette, ordinateur).

  Le contenu des blocs est dessine par site-rendu.js, leur style par
  site-styles.js, avec les classes de site.css : ce que l'on voit ici est ce
  que verra le visiteur. JavaScript moderne, sans bibliotheque.
*/

import { dessiner } from './site-rendu.js';
import { ANIMATIONS, CHOIX_BLOC, CHOIX_SECTION, cssBloc, cssSection, cssTheme } from './site-styles.js';

// ======================================================== donnees et etat

const racine = document.getElementById('editeur-site');
/** Tout ce que le serveur a prepare (voir SiteController.afficherEditeur). */
const D = JSON.parse(racine.dataset.donnees);
const toile = document.getElementById('toile');
/** La zone qui defile autour de la toile. */
const defilement = toile.parentElement;
const panneau = document.getElementById('reglages');
const statut = document.getElementById('statut');

// (Declaree avant « etat » : normaliser() s'en sert des la lecture de la page.)
/** Le nombre maximal de photos dans une galerie (comme BlocsService.IMAGES_PAR_BLOC). */
const PHOTOS_PAR_GALERIE = 24;

const etat = {
  mise: normaliser(D.miseEnPage),
  theme: D.theme,
  selection: null,     // { sorte: 'element' | 'section', id }
  erreurs: {},         // id du bloc → { case: message } (renvoye par le serveur)
  onglet: 'contenu',   // l'onglet du panneau des reglages d'un bloc
  images: D.images     // la galerie du site : { id, nom }
};
const historique = { avant: [], apres: [] };

/**
 * Complete une mise en page lue (listes et reglages manquants), pour que le
 * reste du code n'ait jamais a verifier si une liste existe.
 * @param {object} mise la mise en page recue du serveur
 * @returns {object} la mise en page complete
 */
function normaliser(mise) {
  const sections = (mise?.sections ?? []).map(s => ({
    id: s.id || nouvelId(),
    mode: s.mode === 'LIBRE' ? 'LIBRE' : 'COLONNES',
    hauteur: s.hauteur || 480,
    style: s.style ?? {},
    colonnes: (s.colonnes ?? []).map(c => ({ taille: c.taille || 1, elements: (c.elements ?? []).map(normaliserBloc) })),
    elements: (s.elements ?? []).map(normaliserBloc)
  }));
  sections.forEach(s => { if (s.mode === 'COLONNES' && !s.colonnes.length) s.colonnes.push({ taille: 1, elements: [] }); });
  return { sections };
}

/**
 * Complete un bloc lu.
 * @param {object} e le bloc recu
 * @returns {object} le bloc complet (id, type, valeurs, style, x, y, l)
 */
function normaliserBloc(e) {
  const bloc = { id: e.id || nouvelId(), type: e.type, valeurs: e.valeurs ?? {}, style: e.style ?? {},
    x: e.x ?? 5, y: e.y ?? 20, l: e.l || 40 };
  oublierPhotosSupprimees(bloc);
  return bloc;
}

/**
 * Retire d'un bloc les photos qui ne sont plus dans la galerie du site (supprimees
 * depuis la derniere visite). Sans cela, le serveur refuserait toute la liste au
 * prochain enregistrement, et l'editeur n'aurait aucun bouton pour l'enlever.
 * Modifie le bloc directement ; ne renvoie rien.
 * @param {object} bloc le bloc lu (type et valeurs)
 */
function oublierPhotosSupprimees(bloc) {
  const existantes = new Set(D.images.map(i => String(i.id)));
  for (const c of D.types.find(t => t.nom === bloc.type)?.cases ?? []) {
    const valeur = bloc.valeurs[c.nom];
    if (!valeur) continue;
    if (c.sorte === 'IMAGES') {
      const gardees = valeur.split(',').filter(n => existantes.has(n.trim())).slice(0, PHOTOS_PAR_GALERIE);
      if (gardees.length) bloc.valeurs[c.nom] = gardees.join(','); else delete bloc.valeurs[c.nom];
    } else if (c.sorte === 'IMAGE' && !existantes.has(valeur)) {
      delete bloc.valeurs[c.nom];
    }
  }
}

/**
 * Un nouvel identifiant court (comme BlocsService.nouvelId).
 * @returns {string} 8 lettres et chiffres
 */
function nouvelId() {
  const caracteres = 'abcdefghijklmnopqrstuvwxyz0123456789';
  return Array.from(crypto.getRandomValues(new Uint8Array(8)), n => caracteres[n % caracteres.length]).join('');
}

/**
 * Copie profonde (pour l'historique et la duplication).
 * @param {any} valeur ce qu'il faut copier
 * @returns {any} la copie
 */
const copie = valeur => structuredClone(valeur);

// ============================================================ recherche

/**
 * Retrouve un bloc et l'endroit ou il est range.
 * @param {string} id l'identifiant du bloc
 * @returns {?{bloc: object, section: object, liste: object[], index: number}}
 *   le bloc, sa section, la liste qui le contient et sa place, ou null
 */
function trouverBloc(id) {
  for (const section of etat.mise.sections) {
    const listes = section.mode === 'LIBRE' ? [section.elements] : section.colonnes.map(c => c.elements);
    for (const liste of listes) {
      const index = liste.findIndex(e => e.id === id);
      if (index >= 0) return { bloc: liste[index], section, liste, index };
    }
  }
  return null;
}

/**
 * Retrouve une section.
 * @param {string} id l'identifiant de la section
 * @returns {?object} la section, ou null
 */
const trouverSection = id => etat.mise.sections.find(s => s.id === id) ?? null;

/**
 * La description d'une sorte de bloc (libelle, cases), envoyee par le serveur.
 * @param {string} nom le nom de la sorte (« TITRE »)
 * @returns {object} sa description
 */
const typeDe = nom => D.types.find(t => t.nom === nom);

// ================================================ modifier et enregistrer

/**
 * Applique une modification : l'etat d'avant est garde pour « Annuler »,
 * la page est redessinee et l'enregistrement programme.
 * @param {Function} modification ce qu'il faut changer dans etat.mise
 * @param {{redessiner?: boolean}} [options] redessiner : false quand on
 *   tape du texte directement dans la page (le texte est deja a l'ecran)
 */
function changer(modification, { redessiner = true } = {}) {
  memoriser();
  modification();
  if (redessiner) toutDessiner();
  programmerEnregistrement();
}

/**
 * Garde l'etat actuel dans l'historique, juste avant une modification. Une
 * nouvelle modification efface ce qui pouvait etre « refait ».
 */
function memoriser() {
  historique.avant.push(JSON.stringify(etat.mise));
  if (historique.avant.length > 80) historique.avant.shift();
  historique.apres.length = 0;
}

/**
 * Annule la derniere modification, ou la refait.
 * @param {boolean} refaire true pour « Refaire », false pour « Annuler »
 */
function annuler(refaire = false) {
  const depuis = refaire ? historique.apres : historique.avant;
  const vers = refaire ? historique.avant : historique.apres;
  if (!depuis.length) return;
  vers.push(JSON.stringify(etat.mise)); // (ici pas memoriser() : il viderait « refaire »)
  etat.mise = JSON.parse(depuis.pop());
  toutDessiner();
  programmerEnregistrement();
}

let minuterie = null;
let enCours = null;
let aRefaire = false;
/** Le numero de la derniere modification, et celui de la derniere enregistree par le serveur. */
let versionLocale = 0;
let versionEnregistree = 0;

/** Programme l'enregistrement un instant apres le dernier changement. */
function programmerEnregistrement() {
  versionLocale++;
  montrerStatut('Modifications…', 'attente');
  clearTimeout(minuterie);
  minuterie = setTimeout(enregistrer, 900);
}

/** Envoie la mise en page au serveur (un seul envoi a la fois). */
async function enregistrer() {
  if (enCours) { aRefaire = true; return; }
  montrerStatut('Enregistrement…', 'attente');
  const versionEnvoyee = versionLocale;
  enCours = fetch(`/site/pages/${D.page.id}/contenu`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json',
      [racine.dataset.csrfEntete]: racine.dataset.csrf },
    body: JSON.stringify(etat.mise)
  });
  try {
    const reponse = await enCours;
    const type = reponse.headers.get('Content-Type') ?? '';
    if (reponse.redirected || !type.includes('json')) throw new Error('Session expirée : rechargez la page.');
    const donnees = await reponse.json();
    if (!reponse.ok) throw new Error(donnees.message ?? 'Enregistrement refusé.');
    versionEnregistree = Math.max(versionEnregistree, versionEnvoyee);
    etat.erreurs = donnees.erreurs ?? {};
    const nombre = Object.keys(etat.erreurs).length;
    if (versionLocale === versionEnregistree) {
      montrerStatut(nombre ? `⚠ ${nombre} bloc(s) à corriger` : '✓ Enregistré', nombre ? 'erreur' : 'ok');
    }
    marquerErreurs();
    // Le panneau n'est redessine (pour montrer les messages) que si l'on n'y tape pas :
    // sinon le curseur sauterait au milieu de la frappe.
    if (etat.selection?.sorte === 'element' && etat.erreurs[etat.selection.id] && !panneau.contains(document.activeElement)) {
      dessinerReglages();
    }
  } catch (erreur) {
    montrerStatut(erreur instanceof TypeError ? 'Hors ligne : nouvel essai bientôt' : erreur.message, 'erreur');
    if (erreur instanceof TypeError) setTimeout(programmerEnregistrement, 5000);
  } finally {
    enCours = null;
    if (aRefaire) { aRefaire = false; enregistrer(); }
  }
}

/**
 * Affiche l'etat de l'enregistrement en haut de l'ecran.
 * @param {string} texte le message
 * @param {'ok'|'attente'|'erreur'} sorte sa couleur
 */
function montrerStatut(texte, sorte) {
  statut.textContent = texte;
  statut.dataset.sorte = sorte;
}

// Ne pas fermer la page avec des modifications pas encore envoyees.
window.addEventListener('beforeunload', evenement => {
  if (versionLocale !== versionEnregistree) evenement.preventDefault();
});

// ================================================================ dessin

/** Redessine toute la page (la toile) et le panneau des reglages. */
function toutDessiner() {
  appliquerTheme();
  toile.replaceChildren();
  etat.mise.sections.forEach((section, i) => {
    toile.append(boutonAjoutSection(i));
    toile.append(dessinerSection(section, i));
  });
  toile.append(boutonAjoutSection(etat.mise.sections.length));
  marquerErreurs();
  dessinerReglages();
}

/** La largeur de la page pour chaque appareil, en pixels CSS. */
const LARGEURS = { ordi: 1200, tablette: 820, tel: 390 };

/**
 * L'echelle de la toile : la page garde la vraie largeur de l'appareil choisi
 * (1200 px pour un ordinateur), et elle est reduite a l'ecran si la place
 * manque (« zoom »). La mise en page est ainsi exactement celle du visiteur.
 * @returns {number} l'echelle (1 = taille reelle)
 */
function echelle() {
  const largeur = LARGEURS[racine.dataset.appareil] ?? 1200;
  const disponible = defilement.clientWidth - 2 * parseFloat(getComputedStyle(defilement).paddingLeft || '0');
  return Math.min(1, Math.max(0.3, disponible / largeur));
}

/** Pose les variables du theme, la largeur et l'echelle sur la toile. */
function appliquerTheme() {
  const largeur = LARGEURS[racine.dataset.appareil] ?? 1200;
  toile.style.cssText = `${cssTheme(etat.theme)}width:${largeur}px;zoom:${echelle()};`;
  toile.classList.remove('boutons-plein', 'boutons-contour', 'boutons-pilule');
  toile.classList.add(`boutons-${etat.theme.bouton}`);
}

/**
 * Le bouton « + » entre deux sections, qui ouvre le choix d'une nouvelle section.
 * @param {number} position ou inserer la nouvelle section
 * @returns {HTMLElement} le bouton
 */
function boutonAjoutSection(position) {
  const zone = document.createElement('div');
  zone.className = 'ajout-section';
  const bouton = document.createElement('button');
  bouton.type = 'button';
  bouton.textContent = '+ Section';
  bouton.title = 'Ajouter une section ici';
  bouton.addEventListener('click', () => ouvrirChoixSection(position, bouton));
  zone.append(bouton);
  return zone;
}

/**
 * Dessine une section, sa barre d'outils et ses blocs.
 * @param {object} section la section
 * @param {number} position sa place dans la page
 * @returns {HTMLElement} la section dessinee
 */
function dessinerSection(section, position) {
  const { classes, css } = cssSection(section.style, D.adresse);
  const libre = section.mode === 'LIBRE';
  const noeud = document.createElement('section');
  noeud.className = `section-site editeur-section ${classes} ${libre ? 'mode-libre' : 'mode-colonnes'}`;
  noeud.dataset.id = section.id;
  noeud.style.cssText = css + (libre ? `--hauteur-libre:${section.hauteur}px;`
    : `--colonnes:${section.colonnes.map(c => `${c.taille}fr`).join(' ')};`);
  if (etat.selection?.sorte === 'section' && etat.selection.id === section.id) noeud.classList.add('choisie');
  noeud.addEventListener('click', evenement => {
    if (evenement.target.closest('.element-site, .barre-section, .ajout-section')) return;
    choisir('section', section.id);
  });

  noeud.append(barreSection(section, position));
  const dedans = document.createElement('div');
  dedans.className = 'section-dedans';
  if (libre) {
    dedans.classList.add('zone-libre');
    dedans.dataset.section = section.id;
    section.elements.forEach(bloc => dedans.append(dessinerBloc(bloc, true)));
    dedans.append(poigneeHauteur(section));
  } else {
    section.colonnes.forEach((colonne, i) => {
      const col = document.createElement('div');
      col.className = 'colonne-site editeur-colonne';
      col.dataset.section = section.id;
      col.dataset.colonne = String(i);
      colonne.elements.forEach(bloc => col.append(dessinerBloc(bloc, false)));
      if (!colonne.elements.length) col.append(Object.assign(document.createElement('p'),
        { className: 'colonne-vide', textContent: 'Glissez un bloc ici' }));
      dedans.append(col);
    });
  }
  noeud.append(dedans);
  // Les animations sont montrees tout de suite dans l'editeur (bouton « Rejouer » pour les revoir).
  noeud.querySelectorAll('.anim').forEach(e => e.classList.add('visible'));
  if (noeud.classList.contains('anim')) noeud.classList.add('visible');
  return noeud;
}

/**
 * La barre d'outils d'une section : monter, descendre, dupliquer, regler, supprimer.
 * @param {object} section la section
 * @param {number} position sa place dans la page
 * @returns {HTMLElement} la barre
 */
function barreSection(section, position) {
  const barre = document.createElement('div');
  barre.className = 'barre-section';
  const total = etat.mise.sections.length;
  barre.append(
    outil('↑', 'Monter la section', position === 0, () => deplacerSection(position, -1)),
    outil('↓', 'Descendre la section', position === total - 1, () => deplacerSection(position, 1)),
    outil('⚙', 'Régler la section', false, () => choisir('section', section.id)),
    outil('⧉', 'Dupliquer la section', false, () => changer(() => {
      const double = copie(section);
      double.id = nouvelId();
      [...double.elements, ...double.colonnes.flatMap(c => c.elements)].forEach(e => { e.id = nouvelId(); });
      etat.mise.sections.splice(position + 1, 0, double);
    })),
    outil('🗑', 'Supprimer la section', false, () => {
      const nombre = section.elements.length + section.colonnes.reduce((n, c) => n + c.elements.length, 0);
      if (nombre && !confirm(`Supprimer cette section et ses ${nombre} bloc(s) ? (« Annuler » permet de revenir en arrière)`)) return;
      changer(() => { etat.mise.sections.splice(position, 1); etat.selection = null; });
    }));
  const nom = document.createElement('span');
  nom.className = 'nom-section';
  nom.textContent = section.mode === 'LIBRE' ? 'Placement libre' : `${section.colonnes.length} colonne(s)`;
  barre.prepend(nom);
  return barre;
}

/**
 * Un petit bouton d'outil.
 * @param {string} icone le symbole affiche
 * @param {string} titre ce qu'il fait (bulle d'aide, lecteur d'ecran)
 * @param {boolean} inactif true pour le griser
 * @param {Function} action ce qu'il fait au clic
 * @returns {HTMLButtonElement} le bouton
 */
function outil(icone, titre, inactif, action) {
  const bouton = document.createElement('button');
  bouton.type = 'button';
  bouton.textContent = icone;
  bouton.title = titre;
  bouton.setAttribute('aria-label', titre);
  bouton.disabled = inactif;
  bouton.addEventListener('click', evenement => { evenement.stopPropagation(); action(); });
  return bouton;
}

/**
 * Deplace une section vers le haut ou le bas.
 * @param {number} position sa place
 * @param {number} sens -1 pour monter, 1 pour descendre
 */
function deplacerSection(position, sens) {
  changer(() => {
    const [section] = etat.mise.sections.splice(position, 1);
    etat.mise.sections.splice(position + sens, 0, section);
  });
}

/**
 * La poignee en bas d'une zone libre, pour changer sa hauteur.
 * @param {object} section la section libre
 * @returns {HTMLElement} la poignee
 */
function poigneeHauteur(section) {
  const poignee = document.createElement('div');
  poignee.className = 'poignee-hauteur';
  poignee.title = 'Glisser pour changer la hauteur de la zone';
  poignee.addEventListener('pointerdown', evenement => {
    evenement.preventDefault();
    evenement.stopPropagation();
    const depart = evenement.clientY;
    const hauteur = section.hauteur;
    const zone = poignee.parentElement;
    let bouge = false;
    const suivre = e => {
      if (!bouge) memoriser(); // un simple clic sur la poignee ne compte pas dans l'historique
      bouge = true;
      section.hauteur = Math.max(120, Math.min(2000, Math.round((hauteur + (e.clientY - depart) / echelle()) / 8) * 8));
      zone.closest('.section-site').style.setProperty('--hauteur-libre', `${section.hauteur}px`);
    };
    glisser(suivre, () => { if (bouge) programmerEnregistrement(); });
  });
  return poignee;
}

/**
 * Dessine un bloc : son style, son contenu, et ses poignees s'il est choisi.
 * @param {object} bloc le bloc
 * @param {boolean} libre true s'il est dans une zone libre (pose a sa position)
 * @returns {HTMLElement} le bloc dessine
 */
function dessinerBloc(bloc, libre) {
  const { classes, css } = cssBloc(bloc.style, D.adresse);
  const noeud = document.createElement('div');
  noeud.className = `element-site editeur-bloc ${classes}`;
  noeud.dataset.id = bloc.id;
  noeud.style.cssText = css + (libre ? `--x:${bloc.x}%;--y:${bloc.y}px;--l:${bloc.l}%;` : '');
  const { noeud: contenu, editable } = dessiner(bloc, { adresse: D.adresse, apps: D.apps });
  noeud.append(contenu);
  const choisi = etat.selection?.sorte === 'element' && etat.selection.id === bloc.id;
  if (choisi) {
    noeud.classList.add('choisi');
    noeud.append(barreBloc(bloc));
    if (libre) noeud.append(poigneeLargeur(bloc, noeud));
    if (editable) rendreModifiable(editable, bloc);
  }
  noeud.addEventListener('pointerdown', evenement => {
    if (evenement.target.closest('.barre-bloc, .poignee-largeur, [contenteditable]')) return;
    if (!choisi) choisir('element', bloc.id);
    // En zone libre, on deplace le bloc en le tirant n'importe ou. En colonnes, a la
    // souris aussi ; au doigt, par la poignee ⠿ (sinon on ne pourrait plus faire defiler).
    if (libre) deplacerLibre(evenement, bloc);
    else if (evenement.pointerType === 'mouse') commencerGlisser(evenement, { bloc: bloc.id });
  });
  return noeud;
}

/**
 * La barre d'outils d'un bloc choisi : poignee pour le glisser, dupliquer, supprimer.
 * @param {object} bloc le bloc
 * @returns {HTMLElement} la barre
 */
function barreBloc(bloc) {
  const barre = document.createElement('div');
  barre.className = 'barre-bloc';
  const poignee = outil('⠿', 'Glisser pour déplacer', false, () => {});
  poignee.classList.add('poignee');
  poignee.addEventListener('pointerdown', evenement => commencerGlisser(evenement, { bloc: bloc.id }));
  const nom = document.createElement('span');
  nom.textContent = typeDe(bloc.type)?.libelle ?? bloc.type;
  barre.append(poignee, nom,
    outil('⧉', 'Dupliquer le bloc', false, () => dupliquerBloc(bloc.id)),
    outil('🗑', 'Supprimer le bloc', false, () => supprimerBloc(bloc.id)));
  return barre;
}

/**
 * Rend le titre, le texte ou le bouton d'un bloc modifiable directement a l'ecran.
 * @param {{balise: HTMLElement, cle: string}} editable la partie modifiable
 * @param {object} bloc le bloc
 */
function rendreModifiable(editable, bloc) {
  const { balise, cle } = editable;
  balise.contentEditable = 'plaintext-only';
  // Les navigateurs qui ne connaissent pas « plaintext-only » restent sur « true ».
  if (balise.contentEditable !== 'plaintext-only') balise.contentEditable = 'true';
  balise.spellcheck = true;
  if (balise.classList.contains('vide-editeur')) {
    balise.addEventListener('focus', () => { balise.textContent = ''; balise.classList.remove('vide-editeur'); }, { once: true });
  }
  let premier = true;
  balise.addEventListener('input', () => {
    const texte = balise.innerText.replace(/\n$/, '');
    const avant = premier;
    premier = false;
    // Une seule entree d'historique par seance de frappe.
    if (avant) memoriser();
    bloc.valeurs[cle] = texte;
    programmerEnregistrement();
    const champ = panneau.querySelector(`[data-case="${cle}"]`);
    if (champ) champ.value = texte;
  });
  // Entree dans un titre ou un bouton : on valide au lieu de passer a la ligne.
  balise.addEventListener('keydown', evenement => {
    if (evenement.key === 'Enter' && cle === 'texte' && bloc.type !== 'TEXTE') {
      evenement.preventDefault();
      balise.blur();
    }
    evenement.stopPropagation(); // Suppr, Ctrl+Z... agissent sur le texte, pas sur le bloc
  });
}

/**
 * La poignee a droite d'un bloc libre, pour changer sa largeur.
 * @param {object} bloc le bloc
 * @param {HTMLElement} noeud le bloc dessine
 * @returns {HTMLElement} la poignee
 */
function poigneeLargeur(bloc, noeud) {
  const poignee = document.createElement('div');
  poignee.className = 'poignee-largeur';
  poignee.title = 'Glisser pour changer la largeur';
  poignee.addEventListener('pointerdown', evenement => {
    evenement.preventDefault();
    evenement.stopPropagation();
    const zone = noeud.parentElement.getBoundingClientRect();
    let bouge = false;
    glisser(e => {
      if (!bouge) memoriser();
      bouge = true;
      const largeur = ((e.clientX - zone.left) / zone.width) * 100 - bloc.x;
      bloc.l = Math.max(5, Math.min(100 - bloc.x, Math.round(largeur)));
      noeud.style.setProperty('--l', `${bloc.l}%`);
    }, () => { if (bouge) programmerEnregistrement(); });
  });
  return poignee;
}

/** Signale en rouge les blocs dont une case a ete refusee par le serveur. */
function marquerErreurs() {
  toile.querySelectorAll('.editeur-bloc').forEach(noeud => {
    noeud.classList.toggle('a-corriger', Boolean(etat.erreurs[noeud.dataset.id]));
  });
}

// ============================================================ selection

/**
 * Choisit un bloc ou une section : il est entoure, et ses reglages s'affichent.
 * @param {'element'|'section'} sorte ce qui est choisi
 * @param {string} id son identifiant
 */
function choisir(sorte, id) {
  dernierChoix = performance.now();
  const deja = etat.selection?.sorte === sorte && etat.selection.id === id;
  etat.selection = { sorte, id };
  if (sorte === 'element' && !deja) etat.onglet = 'contenu';
  toutDessiner();
  racine.classList.add('reglages-ouverts'); // sur petit ecran, le panneau s'ouvre
}

/**
 * Le moment du dernier choix. Choisir redessine la page : le « clic » qui suit
 * l'appui arrive alors sur la toile, et ne doit pas tout de suite tout deselectionner.
 */
let dernierChoix = 0;

/** Ne choisit plus rien. */
function rienChoisir() {
  if (performance.now() - dernierChoix < 500) return;
  etat.selection = null;
  toutDessiner();
}

// ============================================== ajouter, dupliquer, supprimer

/**
 * Un bloc tout neuf.
 * @param {string} type sa sorte (« TITRE »)
 * @returns {object} le bloc
 */
function nouveauBloc(type) {
  const style = type === 'TITRE' ? { taille: 'l' } : {};
  // Quelques valeurs de depart, pour que le bloc soit beau tout de suite.
  const valeurs = { SEPARATEUR: { forme: 'Vague' }, GALERIE: { affichage: 'Grille' } }[type] ?? {};
  if (type === 'BANNIERE') Object.assign(style, { animation: 'monte' });
  if (type === 'CHIFFRES' || type === 'CARTES') Object.assign(style, { animation: 'fondu' });
  return { id: nouvelId(), type, valeurs: { ...valeurs }, style, x: 5, y: 20, l: 40 };
}

/**
 * Ajoute un bloc d'un clic dans la palette : dans la section choisie (ou
 * celle du bloc choisi), sinon a la fin de la page.
 * @param {string} type la sorte de bloc
 */
function ajouterBloc(type) {
  const bloc = nouveauBloc(type);
  changer(() => {
    let section = null;
    if (etat.selection?.sorte === 'section') section = trouverSection(etat.selection.id);
    if (etat.selection?.sorte === 'element') section = trouverBloc(etat.selection.id)?.section;
    if (!section) {
      section = sectionColonnes(1);
      etat.mise.sections.push(section);
    }
    if (section.mode === 'LIBRE') {
      bloc.y = Math.min(section.hauteur - 60, 20 + section.elements.length * 40);
      section.elements.push(bloc);
    } else {
      const trouve = etat.selection?.sorte === 'element' ? trouverBloc(etat.selection.id) : null;
      if (trouve && trouve.section === section) trouve.liste.splice(trouve.index + 1, 0, bloc);
      else section.colonnes[0].elements.push(bloc);
    }
    etat.selection = { sorte: 'element', id: bloc.id };
    etat.onglet = 'contenu';
  });
}

/**
 * Une section en colonnes toute neuve.
 * @param {number} nombre le nombre de colonnes (1 a 4)
 * @param {number[]} [tailles] leurs largeurs relatives (par defaut, egales)
 * @returns {object} la section
 */
function sectionColonnes(nombre, tailles) {
  return { id: nouvelId(), mode: 'COLONNES', hauteur: 480, style: {}, elements: [],
    colonnes: Array.from({ length: nombre }, (_, i) => ({ taille: tailles?.[i] ?? 1, elements: [] })) };
}

/**
 * Duplique un bloc juste apres lui (un peu plus bas en zone libre).
 * @param {string} id le bloc
 */
function dupliquerBloc(id) {
  changer(() => {
    const trouve = trouverBloc(id);
    const double = copie(trouve.bloc);
    double.id = nouvelId();
    double.y += 30;
    trouve.liste.splice(trouve.index + 1, 0, double);
    etat.selection = { sorte: 'element', id: double.id };
  });
}

/**
 * Supprime un bloc (« Annuler » permet de le retrouver).
 * @param {string} id le bloc
 */
function supprimerBloc(id) {
  changer(() => {
    const trouve = trouverBloc(id);
    trouve.liste.splice(trouve.index, 1);
    etat.selection = null;
  });
}

/**
 * Ouvre le choix d'une nouvelle section (colonnes, placement libre).
 * @param {number} position ou l'inserer
 * @param {HTMLElement} pres le bouton a cote duquel afficher le choix
 */
function ouvrirChoixSection(position, pres) {
  document.querySelector('.choix-section')?.remove();
  const choix = document.createElement('div');
  choix.className = 'choix-section';
  const modeles = [
    ['▭', '1 colonne', () => sectionColonnes(1)],
    ['▯▯', '2 colonnes', () => sectionColonnes(2)],
    ['▯▯▯', '3 colonnes', () => sectionColonnes(3)],
    ['▯▯▯▯', '4 colonnes', () => sectionColonnes(4)],
    ['▮▯', '2/3 + 1/3', () => sectionColonnes(2, [2, 1])],
    ['▯▮', '1/3 + 2/3', () => sectionColonnes(2, [1, 2])],
    ['✥', 'Placement libre', () => ({ ...sectionColonnes(1), mode: 'LIBRE', colonnes: [], hauteur: 480 })],
    ['🌈', 'Bannière dégradée', () => ({ ...sectionColonnes(1), style: { fond: 'degrade', fondCouleur: etat.theme.primaire,
      fondCouleur2: etat.theme.secondaire, angle: '135', marge: '120', hauteur: 'grande', alignVertical: 'centre',
      couleurTexte: '#ffffff' } })]
  ];
  for (const [icone, nom, fabriquer] of modeles) {
    const bouton = document.createElement('button');
    bouton.type = 'button';
    bouton.innerHTML = '<span class="icone"></span><span class="nom"></span>';
    bouton.querySelector('.icone').textContent = icone;
    bouton.querySelector('.nom').textContent = nom;
    bouton.addEventListener('click', () => {
      choix.remove();
      const section = fabriquer();
      changer(() => {
        etat.mise.sections.splice(position, 0, section);
        etat.selection = { sorte: 'section', id: section.id };
      });
    });
    choix.append(bouton);
  }
  pres.after(choix);
  setTimeout(() => document.addEventListener('click', function fermer(e) {
    if (!choix.contains(e.target)) { choix.remove(); document.removeEventListener('click', fermer); }
  }), 0);
}

// ====================================================== glisser-deposer

/**
 * Suit le doigt ou la souris jusqu'a ce qu'on lache. Seul le doigt (ou la
 * souris) qui a commence compte ; si le navigateur interrompt le geste
 * (« pointercancel » : defilement, appel...), rien n'est pose.
 * @param {(e: PointerEvent) => void} pendant appele a chaque mouvement
 * @param {(e: PointerEvent, annule: boolean) => void} fin appele a la fin ;
 *   annule vaut true si le geste a ete interrompu
 */
function glisser(pendant, fin) {
  let doigt = null;
  const bouger = e => {
    doigt ??= e.pointerId;
    if (e.pointerId === doigt) pendant(e);
  };
  const lacher = e => {
    if (doigt !== null && e.pointerId !== doigt) return;
    document.removeEventListener('pointermove', bouger);
    document.removeEventListener('pointerup', lacher);
    document.removeEventListener('pointercancel', lacher);
    document.body.classList.remove('glisse-en-cours');
    fin(e, e.type === 'pointercancel');
  };
  document.body.classList.add('glisse-en-cours');
  document.addEventListener('pointermove', bouger);
  document.addEventListener('pointerup', lacher);
  document.addEventListener('pointercancel', lacher);
}

/**
 * Deplace un bloc a l'interieur de sa zone libre (il suit le doigt), sans
 * sortir de la zone. Dans l'aperçu tablette ou telephone, les blocs libres
 * sont empiles : on ne les deplace pas (on passe sur « ordinateur » pour cela).
 * @param {PointerEvent} depart l'appui sur le bloc
 * @param {object} bloc le bloc
 */
function deplacerLibre(depart, bloc) {
  const noeud = toile.querySelector(`.editeur-bloc[data-id="${bloc.id}"]`);
  if (!noeud || getComputedStyle(noeud).position !== 'absolute') return;
  const hauteurZone = trouverBloc(bloc.id).section.hauteur;
  const zone = noeud.parentElement.getBoundingClientRect();
  const x0 = bloc.x;
  const y0 = bloc.y;
  let bouge = false;
  glisser(e => {
    const dx = e.clientX - depart.clientX;
    const dy = e.clientY - depart.clientY;
    if (!bouge && Math.hypot(dx, dy) < 5) return; // un simple clic n'est pas un deplacement
    if (!bouge) memoriser();
    bouge = true;
    // Aimantation : 1 % en largeur, 4 pixels en hauteur.
    bloc.x = Math.max(0, Math.min(95, Math.round(x0 + (dx / zone.width) * 100)));
    bloc.y = Math.max(0, Math.min(hauteurZone - 20, Math.round((y0 + dy / echelle()) / 4) * 4));
    noeud.style.setProperty('--x', `${bloc.x}%`);
    noeud.style.setProperty('--y', `${bloc.y}px`);
  }, () => {
    if (!bouge) return; // (interrompu ou non : la position atteinte est gardee, comme a l'ecran)
    // Rangee du haut vers le bas : c'est l'ordre de lecture sur telephone.
    trouverBloc(bloc.id).section.elements.sort((a, b) => a.y - b.y || a.x - b.x);
    programmerEnregistrement();
  });
}

/**
 * Commence a glisser un bloc de la palette (nouveau) ou un bloc existant (par
 * sa poignee). Un fantome suit le doigt ; une ligne montre ou il sera pose.
 * @param {PointerEvent} depart l'appui
 * @param {{type?: string, bloc?: string}} source la sorte d'un nouveau bloc, ou l'id d'un bloc existant
 */
function commencerGlisser(depart, source) {
  depart.preventDefault();
  depart.stopPropagation();
  const fantome = document.createElement('div');
  fantome.className = 'fantome';
  fantome.textContent = source.type ? (typeDe(source.type)?.libelle ?? source.type)
    : (typeDe(trouverBloc(source.bloc).bloc.type)?.libelle ?? 'Bloc');
  document.body.append(fantome);
  const ligne = document.createElement('div');
  ligne.className = 'ligne-depot';
  let cible = null;
  let bouge = false;

  /**
   * Trouve ou le bloc serait pose sous le doigt.
   * @param {PointerEvent} e la position
   * @returns {?object} la cible : une colonne et une place, ou une zone libre et une position
   */
  const chercherCible = e => {
    const sous = document.elementFromPoint(e.clientX, e.clientY);
    const colonne = sous?.closest('.editeur-colonne');
    if (colonne) {
      const blocs = [...colonne.querySelectorAll(':scope > .editeur-bloc')]
        .filter(b => b.dataset.id !== source.bloc);
      let place = blocs.length;
      for (let i = 0; i < blocs.length; i++) {
        const r = blocs[i].getBoundingClientRect();
        if (e.clientY < r.top + r.height / 2) { place = i; break; }
      }
      const avant = blocs[place] ?? null;
      return { colonne, section: colonne.dataset.section, index: Number(colonne.dataset.colonne), place, avant };
    }
    const zone = sous?.closest('.zone-libre');
    if (zone) {
      const r = zone.getBoundingClientRect();
      return { zone, section: zone.dataset.section,
        x: Math.max(0, Math.min(95, Math.round(((e.clientX - r.left) / r.width) * 100) - 5)),
        y: Math.max(0, Math.round(((e.clientY - r.top) / echelle() - 20) / 4) * 4) };
    }
    return null;
  };

  glisser(e => {
    if (!bouge && Math.hypot(e.clientX - depart.clientX, e.clientY - depart.clientY) < 4) return;
    bouge = true;
    fantome.style.transform = `translate(${e.clientX + 12}px, ${e.clientY + 12}px)`;
    cible = chercherCible(e);
    ligne.remove();
    if (cible?.colonne) {
      if (cible.avant) cible.avant.before(ligne);
      else cible.colonne.append(ligne);
    } else if (cible?.zone) {
      ligne.classList.add('point-libre');
      ligne.style.left = `${cible.x}%`;
      ligne.style.top = `${cible.y}px`;
      cible.zone.append(ligne);
    }
    if (!cible?.zone) ligne.classList.remove('point-libre');
    // Defilement automatique pres des bords de la toile.
    const r = defilement.getBoundingClientRect();
    if (e.clientY < r.top + 50) defilement.scrollBy(0, -12);
    if (e.clientY > r.bottom - 50) defilement.scrollBy(0, 12);
  }, (e, annule) => {
    fantome.remove();
    ligne.remove();
    if (annule) return;
    if (!bouge) {
      if (source.type) ajouterBloc(source.type); // un simple appui sur la palette : ajout direct
      return;
    }
    if (!cible) return;
    poser(source, cible);
  });
}

/**
 * Pose un bloc glisse a sa cible.
 * @param {{type?: string, bloc?: string}} source le nouveau bloc, ou le bloc deplace
 * @param {object} cible la colonne et la place, ou la zone libre et la position
 */
function poser(source, cible) {
  changer(() => {
    let bloc;
    if (source.type) {
      bloc = nouveauBloc(source.type);
    } else {
      const trouve = trouverBloc(source.bloc);
      bloc = trouve.bloc;
      trouve.liste.splice(trouve.index, 1);
    }
    const section = trouverSection(cible.section);
    if (cible.colonne) {
      section.colonnes[cible.index].elements.splice(cible.place, 0, bloc);
    } else {
      bloc.x = cible.x;
      bloc.y = Math.min(section.hauteur - 40, cible.y);
      section.elements.push(bloc);
      section.elements.sort((a, b) => a.y - b.y || a.x - b.x);
    }
    etat.selection = { sorte: 'element', id: bloc.id };
  });
}

// La palette : glisser une sorte de bloc sur la page, ou l'appuyer pour l'ajouter.
document.querySelectorAll('[data-palette]').forEach(tuile => {
  tuile.addEventListener('pointerdown', evenement => commencerGlisser(evenement, { type: tuile.dataset.palette }));
  // Au clavier : Entree ou Espace ajoute le bloc.
  tuile.addEventListener('keydown', evenement => {
    if (evenement.key === 'Enter' || evenement.key === ' ') {
      evenement.preventDefault();
      ajouterBloc(tuile.dataset.palette);
    }
  });
});

// ============================================================ reglages

/** Redessine le panneau des reglages selon ce qui est choisi. */
function dessinerReglages() {
  panneau.replaceChildren();
  if (!etat.selection) {
    panneau.append(Object.assign(document.createElement('div'), { className: 'reglages-vide' }));
    panneau.firstChild.append(
      titre('Rien de choisi'),
      paragraphe('Touchez un bloc ou une section pour régler son contenu, sa taille, son fond et son animation.'),
      paragraphe('Glissez des blocs depuis la gauche, ou appuyez dessus pour les ajouter.'),
      paragraphe('Astuce : double-cliquez un titre ou un texte pour l\'écrire directement.'));
    return;
  }
  if (etat.selection.sorte === 'section') {
    const section = trouverSection(etat.selection.id);
    if (!section) { etat.selection = null; dessinerReglages(); return; }
    reglagesSection(section);
    return;
  }
  const trouve = trouverBloc(etat.selection.id);
  if (!trouve) { etat.selection = null; dessinerReglages(); return; }
  reglagesBloc(trouve.bloc, trouve.section);
}

/**
 * Un titre de panneau.
 * @param {string} texte le titre
 * @returns {HTMLElement} la balise
 */
const titre = texte => Object.assign(document.createElement('h2'), { textContent: texte });

/**
 * Un paragraphe d'explication.
 * @param {string} texte le texte
 * @returns {HTMLElement} la balise
 */
const paragraphe = texte => Object.assign(document.createElement('p'), { className: 'aide', textContent: texte });

/**
 * Des onglets en haut du panneau.
 * @param {Array<[string, string]>} onglets les onglets : [cle, libelle]
 * @param {string} actif la cle de l'onglet affiche
 * @param {(cle: string) => void} choisirOnglet appele au changement d'onglet
 * @returns {HTMLElement} la barre d'onglets
 */
function onglets(onglets, actif, choisirOnglet) {
  const barre = document.createElement('div');
  barre.className = 'onglets-reglages';
  barre.setAttribute('role', 'tablist');
  for (const [cle, libelle] of onglets) {
    const bouton = document.createElement('button');
    bouton.type = 'button';
    bouton.textContent = libelle;
    bouton.setAttribute('role', 'tab');
    bouton.setAttribute('aria-selected', String(cle === actif));
    bouton.addEventListener('click', () => choisirOnglet(cle));
    barre.append(bouton);
  }
  return barre;
}

/**
 * Le panneau d'un bloc : Contenu, Style, Animation.
 * @param {object} bloc le bloc choisi
 * @param {object} section sa section
 */
function reglagesBloc(bloc, section) {
  const type = typeDe(bloc.type);
  panneau.append(titre(type?.libelle ?? bloc.type));
  panneau.append(onglets([['contenu', 'Contenu'], ['style', 'Style'], ['animation', 'Animation']], etat.onglet,
    cle => { etat.onglet = cle; dessinerReglages(); }));
  const corps = document.createElement('div');
  corps.className = 'corps-reglages';
  panneau.append(corps);
  const changerStyle = (cle, valeur) => changer(() => {
    if (valeur === '' || valeur == null) delete bloc.style[cle]; else bloc.style[cle] = String(valeur);
  });

  if (etat.onglet === 'contenu') {
    if (type?.aide) corps.append(paragraphe(type.aide));
    const erreurs = etat.erreurs[bloc.id] ?? {};
    for (const c of type?.cases ?? []) corps.append(champCase(bloc, c, erreurs[c.nom]));
    return;
  }
  if (etat.onglet === 'style') {
    corps.append(
      groupe('Texte',
        boutons('Alignement', CHOIX_BLOC.align, bloc.style.align, v => changerStyle('align', v)),
        liste('Taille du texte', CHOIX_BLOC.taille, bloc.style.taille ?? 'm', v => changerStyle('taille', v)),
        liste('Police', CHOIX_BLOC.police, bloc.style.police ?? 'texte', v => changerStyle('police', v)),
        bascule('Gras', bloc.style.gras === 'gras', v => changerStyle('gras', v ? 'gras' : '')),
        couleur('Couleur du texte', bloc.style.couleurTexte, v => changerStyle('couleurTexte', v))),
      groupe('Taille',
        curseur(section.mode === 'LIBRE' ? 'Largeur (glissez aussi le bord du bloc)' : 'Largeur dans la colonne',
          section.mode === 'LIBRE' ? bloc.l : Number(bloc.style.largeur ?? 100), 20, 100, '%', v => {
            if (section.mode === 'LIBRE') changer(() => { bloc.l = v; });
            else changerStyle('largeur', v === 100 ? '' : v);
          }),
        curseur('Hauteur minimale', Number(bloc.style.hauteur ?? 0), 0, 800, 'px', v => changerStyle('hauteur', v || '')),
        curseur('Marge intérieure', Number(bloc.style.marge ?? 0), 0, 120, 'px', v => changerStyle('marge', v || ''))),
      reglagesFond(bloc.style, changerStyle),
      groupe('Forme',
        curseur('Coins arrondis', Number(bloc.style.rayon ?? 0), 0, 60, 'px', v => changerStyle('rayon', v || '')),
        liste('Ombre', CHOIX_BLOC.ombre, bloc.style.ombre ?? 'aucune', v => changerStyle('ombre', v === 'aucune' ? '' : v)),
        curseur('Bordure', Number(bloc.style.bordure ?? 0), 0, 8, 'px', v => changerStyle('bordure', v || '')),
        couleur('Couleur de la bordure', bloc.style.bordureCouleur, v => changerStyle('bordureCouleur', v)),
        bascule('Effet verre dépoli', bloc.style.verre === 'oui', v => changerStyle('verre', v ? 'oui' : '')),
        liste('Au survol de la souris', CHOIX_BLOC.survol, bloc.style.survol ?? 'aucun',
          v => changerStyle('survol', v === 'aucun' ? '' : v))));
    return;
  }
  corps.append(reglagesAnimation(bloc.style, changerStyle, bloc.id));
}

/**
 * Le panneau d'une section : Mise en page, Fond, Espacement, Animation.
 * @param {object} section la section choisie
 */
function reglagesSection(section) {
  panneau.append(titre('Section'));
  const changerStyle = (cle, valeur) => changer(() => {
    if (valeur === '' || valeur == null) delete section.style[cle]; else section.style[cle] = String(valeur);
  });
  const corps = document.createElement('div');
  corps.className = 'corps-reglages';
  panneau.append(corps);
  const libre = section.mode === 'LIBRE';
  corps.append(groupe('Disposition',
    boutons('Forme', [['COLONNES', '▯▯ Colonnes'], ['LIBRE', '✥ Libre']], section.mode, v => changerMode(section, v)),
    libre ? curseur('Hauteur de la zone', section.hauteur, 120, 2000, 'px', v => changer(() => { section.hauteur = v; }))
      : boutons('Colonnes', [['1', '1'], ['2', '2'], ['3', '3'], ['4', '4']], String(section.colonnes.length),
        v => changerNombreColonnes(section, Number(v))),
    libre ? paragraphe('Sur téléphone, les blocs libres se rangent l\'un sous l\'autre, du haut vers le bas.')
      : proportions(section)));
  corps.append(reglagesFond(section.style, changerStyle, true));
  corps.append(groupe('Espacement',
    liste('Largeur du contenu', CHOIX_SECTION.largeur, section.style.largeur ?? 'normale', v => changerStyle('largeur', v === 'normale' ? '' : v)),
    liste('Hauteur', CHOIX_SECTION.hauteur, section.style.hauteur ?? 'auto', v => changerStyle('hauteur', v === 'auto' ? '' : v)),
    liste('Contenu', CHOIX_SECTION.alignVertical, section.style.alignVertical ?? 'haut', v => changerStyle('alignVertical', v === 'haut' ? '' : v)),
    curseur('Marges haut et bas', Number(section.style.marge ?? 64), 0, 240, 'px', v => changerStyle('marge', v)),
    curseur('Écart entre les blocs', Number(section.style.ecart ?? 28), 0, 96, 'px', v => changerStyle('ecart', v)),
    couleur('Couleur du texte', section.style.couleurTexte, v => changerStyle('couleurTexte', v))));
  corps.append(reglagesAnimation(section.style, changerStyle, null));
}

/**
 * Passe une section de colonnes a libre (ou l'inverse) sans perdre ses blocs.
 * @param {object} section la section
 * @param {'COLONNES'|'LIBRE'} mode la nouvelle forme
 */
function changerMode(section, mode) {
  if (mode === section.mode) return;
  changer(() => {
    if (mode === 'LIBRE') {
      // Chaque colonne devient une bande verticale ; les blocs s'empilent dedans.
      const nombre = section.colonnes.length;
      section.elements = section.colonnes.flatMap((c, i) => c.elements.map((e, j) => ({
        ...e, x: Math.round((i * 100) / nombre) + 2, y: 20 + j * 90, l: Math.round(100 / nombre) - 4 })));
      section.hauteur = Math.max(320, ...section.elements.map(e => e.y + 120));
      section.colonnes = [];
    } else {
      const blocs = [...section.elements].sort((a, b) => a.y - b.y || a.x - b.x);
      section.colonnes = [{ taille: 1, elements: blocs }];
      section.elements = [];
    }
    section.mode = mode;
  });
}

/**
 * Change le nombre de colonnes ; les blocs des colonnes retirees vont dans la derniere gardee.
 * @param {object} section la section
 * @param {number} nombre le nouveau nombre (1 a 4)
 */
function changerNombreColonnes(section, nombre) {
  changer(() => {
    while (section.colonnes.length < nombre) section.colonnes.push({ taille: 1, elements: [] });
    while (section.colonnes.length > nombre) {
      const retiree = section.colonnes.pop();
      section.colonnes[section.colonnes.length - 1].elements.push(...retiree.elements);
    }
  });
}

/**
 * Les proportions des colonnes (egales, 2/3 + 1/3...).
 * @param {object} section la section
 * @returns {HTMLElement} le choix
 */
function proportions(section) {
  const n = section.colonnes.length;
  if (n < 2) return document.createElement('span');
  const choix = n === 2 ? [['1,1', 'Égales'], ['2,1', '2/3 + 1/3'], ['1,2', '1/3 + 2/3']]
    : n === 3 ? [['1,1,1', 'Égales'], ['1,2,1', 'Centre large'], ['2,1,1', 'Gauche large']]
      : [['1,1,1,1', 'Égales']];
  return boutons('Proportions', choix, section.colonnes.map(c => c.taille).join(','), v => changer(() => {
    v.split(',').forEach((t, i) => { section.colonnes[i].taille = Number(t); });
  }));
}

/**
 * Les reglages du fond (aucun, couleur, degrade, image + voile).
 * @param {object} style les reglages de la section ou du bloc
 * @param {Function} changerStyle (cle, valeur) => enregistre un reglage
 * @param {boolean} [section] true pour une section (option « image fixe »)
 * @returns {HTMLElement} le groupe de reglages
 */
function reglagesFond(style, changerStyle, section = false) {
  const sorte = style.fond ?? 'aucun';
  const enfants = [boutons('Fond', CHOIX_BLOC.fond, sorte, v => changerStyle('fond', v === 'aucun' ? '' : v))];
  if (sorte === 'couleur' || sorte === 'degrade') {
    enfants.push(couleur(sorte === 'degrade' ? 'Première couleur' : 'Couleur', style.fondCouleur ?? '#6c47ff',
      v => changerStyle('fondCouleur', v)));
  }
  if (sorte === 'degrade') {
    enfants.push(couleur('Deuxième couleur', style.fondCouleur2 ?? '#db2777', v => changerStyle('fondCouleur2', v)),
      curseur('Direction', Number(style.angle ?? 135), 0, 360, '°', v => changerStyle('angle', v)));
  }
  if (sorte === 'image') {
    enfants.push(galerie(style.fondImage, id => changerStyle('fondImage', id)),
      curseur('Voile sombre (lisibilité du texte)', Number(style.voile ?? 35), 0, 80, '%', v => changerStyle('voile', v)));
    if (section) enfants.push(bascule('Image fixe (effet de profondeur)', style.fixe === 'oui', v => changerStyle('fixe', v ? 'oui' : '')));
  }
  return groupe('Fond', ...enfants);
}

/**
 * Les reglages de l'animation d'apparition, avec un bouton pour la revoir.
 * @param {object} style les reglages
 * @param {Function} changerStyle (cle, valeur) => enregistre un reglage
 * @param {?string} idBloc le bloc a rejouer (null : la section choisie)
 * @returns {HTMLElement} le groupe de reglages
 */
function reglagesAnimation(style, changerStyle, idBloc) {
  const rejouer = outil('▶ Rejouer', 'Revoir l\'animation', !style.animation, () => {
    const cible = idBloc ? toile.querySelector(`.editeur-bloc[data-id="${idBloc}"]`)
      : toile.querySelector(`.editeur-section[data-id="${etat.selection.id}"]`);
    if (!cible) return;
    cible.classList.remove('visible');
    void cible.offsetWidth; // force le navigateur a « oublier » l'etat visible, pour rejouer la transition
    requestAnimationFrame(() => cible.classList.add('visible'));
  });
  rejouer.classList.add('bouton-rejouer');
  return groupe('Apparition à l\'écran',
    liste('Animation', ANIMATIONS, style.animation ?? 'aucune', v => changerStyle('animation', v === 'aucune' ? '' : v)),
    curseur('Délai', Number(style.delai ?? 0), 0, 3000, 'ms', v => changerStyle('delai', v || '')),
    ...(idBloc ? [curseur('Durée', Number(style.duree ?? 800), 200, 3000, 'ms', v => changerStyle('duree', v === 800 ? '' : v))] : []),
    rejouer,
    paragraphe('Le bloc apparaît quand le visiteur arrive à sa hauteur en faisant défiler la page.'));
}

/**
 * Le champ d'une case du contenu d'un bloc (texte, image, lien, app...).
 * @param {object} bloc le bloc
 * @param {{nom: string, libelle: string, sorte: string, obligatoire: boolean, choix: string[]}} c la case
 *   (choix : les valeurs permises, pour la sorte CHOIX ; vide sinon)
 * @param {?string} erreur le message du serveur si la valeur a ete refusee
 * @returns {HTMLElement} le champ
 */
function champCase(bloc, c, erreur) {
  const valeur = bloc.valeurs[c.nom] ?? '';
  const changerValeur = (v, redessiner = true) => changer(() => {
    if (v === '' || v == null) delete bloc.valeurs[c.nom]; else bloc.valeurs[c.nom] = String(v);
  }, { redessiner });
  const libelle = c.libelle + (c.obligatoire ? '' : ' (facultatif)');
  let champ;
  switch (c.sorte) {
    case 'ZONE':
      champ = Object.assign(document.createElement('textarea'), { rows: 5, value: valeur, maxLength: 4000 });
      break;
    case 'IMAGE':
      return enveloppe(libelle, galerie(valeur, id => changerValeur(valeur === id ? '' : id)), erreur);
    case 'IMAGES': {
      // Plusieurs photos : un appui ajoute la photo a la fin, un second l'enleve. Le numero montre l'ordre.
      // On ne garde que les photos encore dans la galerie du site.
      const choisies = (valeur ? valeur.split(',') : []).filter(n => etat.images.some(i => String(i.id) === n));
      const pleine = choisies.length >= PHOTOS_PAR_GALERIE;
      const zone = galerie(choisies, id => {
        if (!choisies.includes(id) && pleine) return; // galerie pleine : on ne peut plus qu'enlever
        const liste = choisies.includes(id) ? choisies.filter(n => n !== id) : [...choisies, id];
        changerValeur(liste.join(','));
      });
      if (pleine) {
        zone.append(paragraphe(`${PHOTOS_PAR_GALERIE} photos au plus : enlevez-en une pour en ajouter une autre.`));
      }
      zone.querySelectorAll('button[data-image]').forEach(b => {
        const rang = choisies.indexOf(b.dataset.image);
        if (rang >= 0) b.dataset.rang = String(rang + 1);
      });
      return enveloppe(libelle, zone, erreur);
    }
    case 'CHOIX': {
      champ = selection([...(c.obligatoire ? [] : [['', '— par défaut —']]), ...c.choix.map(x => [x, x])], valeur);
      champ.addEventListener('change', () => changerValeur(champ.value));
      return enveloppe(libelle, champ, erreur);
    }
    case 'VIDEO':
      champ = Object.assign(document.createElement('input'), { type: 'url', value: valeur,
        placeholder: 'https://www.youtube.com/watch?v=…' });
      break;
    case 'CASE': {
      return bascule(c.libelle, valeur === 'true', v => changerValeur(v ? 'true' : ''));
    }
    case 'APP': {
      const apps = bloc.type === 'FORMULAIRE' ? D.apps.filter(a => a.modifiable) : D.apps;
      champ = selection([['', '— choisir —'], ...apps.map(a => [String(a.id), a.nom])], valeur);
      champ.addEventListener('change', () => changerValeur(champ.value));
      return enveloppe(libelle, champ, erreur);
    }
    case 'LIEN': {
      const pages = D.pages.map(p => [p.chemin, `Page : ${p.titre}`]);
      const choixPage = selection([['', '— une page du site —'], ...pages], pages.some(p => p[0] === valeur) ? valeur : '');
      const libre = Object.assign(document.createElement('input'), { type: 'url', placeholder: 'ou une adresse https://…',
        value: pages.some(p => p[0] === valeur) ? '' : valeur });
      choixPage.addEventListener('change', () => { libre.value = ''; changerValeur(choixPage.value); });
      libre.addEventListener('change', () => { choixPage.value = ''; changerValeur(libre.value.trim()); });
      const deux = document.createElement('div');
      deux.className = 'deux-champs';
      deux.append(choixPage, libre);
      return enveloppe(libelle, deux, erreur);
    }
    case 'NOMBRE':
      champ = Object.assign(document.createElement('input'), { type: 'number', min: 1, max: 50, value: valeur });
      break;
    case 'EMAIL':
      champ = Object.assign(document.createElement('input'), { type: 'email', value: valeur, maxLength: 160 });
      break;
    case 'TELEPHONE':
      champ = Object.assign(document.createElement('input'), { type: 'tel', value: valeur, maxLength: 25 });
      break;
    default:
      champ = Object.assign(document.createElement('input'), { type: 'text', value: valeur, maxLength: 200 });
  }
  champ.dataset.case = c.nom;
  // Pendant la frappe : la page se met a jour en direct, sans perdre le curseur du champ.
  let premier = true;
  champ.addEventListener('input', () => {
    if (premier) memoriser();
    premier = false;
    if (champ.value === '') delete bloc.valeurs[c.nom]; else bloc.valeurs[c.nom] = champ.value;
    redessinerBloc(bloc.id);
    programmerEnregistrement();
  });
  return enveloppe(libelle, champ, erreur);
}

/**
 * Redessine un seul bloc dans la page (pendant la frappe dans le panneau).
 * @param {string} id le bloc
 */
function redessinerBloc(id) {
  const ancien = toile.querySelector(`.editeur-bloc[data-id="${id}"]`);
  const trouve = trouverBloc(id);
  if (!ancien || !trouve) return;
  const nouveau = dessinerBloc(trouve.bloc, trouve.section.mode === 'LIBRE');
  nouveau.querySelectorAll('[contenteditable]').forEach(e => e.removeAttribute('contenteditable'));
  if (nouveau.classList.contains('anim')) nouveau.classList.add('visible');
  ancien.replaceWith(nouveau);
}

/**
 * La galerie d'images du site, pour choisir (ou envoyer) une image.
 * @param {string|string[]} choisie le numero de l'image choisie (ou les numeros, pour une galerie)
 * @param {(id: string) => void} choisirImage appele avec le numero choisi
 * @returns {HTMLElement} la galerie
 */
function galerie(choisie, choisirImage) {
  const zone = document.createElement('div');
  zone.className = 'galerie-editeur';
  // « choisie » : un numero, ou une liste de numeros (galerie de photos).
  const choisies = (Array.isArray(choisie) ? choisie : [choisie]).map(String);
  for (const image of etat.images) {
    const bouton = document.createElement('button');
    bouton.type = 'button';
    bouton.title = image.nom;
    bouton.dataset.image = String(image.id);
    bouton.setAttribute('aria-pressed', String(choisies.includes(String(image.id))));
    const img = Object.assign(document.createElement('img'), { src: `${D.adresse}/images/${image.id}`, alt: image.nom, loading: 'lazy' });
    bouton.append(img);
    bouton.addEventListener('click', () => choisirImage(String(image.id)));
    zone.append(bouton);
  }
  // Envoyer une nouvelle image : elle est ajoutee a la galerie et choisie aussitot.
  const envoi = document.createElement('label');
  envoi.className = 'envoi-image';
  envoi.textContent = '＋ Envoyer';
  const fichier = Object.assign(document.createElement('input'), { type: 'file', accept: 'image/png,image/jpeg,image/webp,image/gif' });
  fichier.addEventListener('change', async () => {
    if (!fichier.files.length) return;
    envoi.classList.add('en-cours');
    const image = await envoyerImage(fichier.files[0]);
    envoi.classList.remove('en-cours');
    if (image) choisirImage(String(image.id));
  });
  envoi.append(fichier);
  zone.append(envoi);
  return zone;
}

/**
 * Envoie une image au serveur (galerie du site).
 * @param {File} fichier l'image choisie ou glissee
 * @returns {Promise<?{id: number, nom: string}>} l'image enregistree, ou null en cas de refus
 */
async function envoyerImage(fichier) {
  const formulaire = new FormData();
  formulaire.append('fichier', fichier);
  montrerStatut('Envoi de l\'image…', 'attente');
  try {
    const reponse = await fetch('/site/images/envoi', {
      method: 'POST', body: formulaire,
      headers: { Accept: 'application/json', [racine.dataset.csrfEntete]: racine.dataset.csrf }
    });
    if (reponse.redirected || !(reponse.headers.get('Content-Type') ?? '').includes('json')) {
      throw new Error('Session expirée : rechargez la page.');
    }
    const donnees = await reponse.json();
    if (!reponse.ok) throw new Error(donnees.message ?? 'Image refusée.');
    etat.images.unshift(donnees);
    if (versionLocale === versionEnregistree) montrerStatut('✓ Image ajoutée', 'ok');
    return donnees;
  } catch (erreur) {
    montrerStatut(erreur.message || 'Envoi impossible.', 'erreur');
    return null;
  }
}

// ---------------------------------------------------- petits composants

/**
 * Un groupe de reglages, avec son titre.
 * @param {string} nom le titre du groupe
 * @param {...HTMLElement} enfants les reglages
 * @returns {HTMLElement} le groupe
 */
function groupe(nom, ...enfants) {
  const g = document.createElement('fieldset');
  g.className = 'groupe-reglages';
  g.append(Object.assign(document.createElement('legend'), { textContent: nom }), ...enfants);
  return g;
}

/**
 * Entoure un champ de son libelle (et de son message d'erreur).
 * @param {string} libelle le libelle
 * @param {HTMLElement} champ le champ
 * @param {?string} [erreur] le message d'erreur
 * @returns {HTMLElement} le champ avec son libelle
 */
function enveloppe(libelle, champ, erreur) {
  // Un <label> seulement autour d'un vrai champ (saisie, liste) : autour d'une galerie de
  // boutons, un clic sur le libelle « appuierait » sur le premier bouton. Sinon un <div>.
  const label = document.createElement(champ.matches('input, select, textarea') ? 'label' : 'div');
  label.className = 'reglage';
  label.append(Object.assign(document.createElement('span'), { className: 'libelle', textContent: libelle }), champ);
  if (erreur) {
    label.classList.add('en-erreur');
    label.append(Object.assign(document.createElement('span'), { className: 'erreur-reglage', textContent: erreur }));
  }
  return label;
}

/**
 * Une liste deroulante.
 * @param {Array<[string, string]>} choix les choix : [valeur, libelle]
 * @param {string} actuelle la valeur choisie
 * @returns {HTMLSelectElement} la liste
 */
function selection(choix, actuelle) {
  const select = document.createElement('select');
  choix.forEach(([v, l]) => select.append(new Option(l, v, false, v === actuelle)));
  return select;
}

/**
 * Un reglage en liste deroulante.
 * @param {string} libelle le libelle
 * @param {Array<[string, string]>} choix les choix
 * @param {string} actuelle la valeur actuelle
 * @param {(v: string) => void} quandChange appele avec la nouvelle valeur
 * @returns {HTMLElement} le reglage
 */
function liste(libelle, choix, actuelle, quandChange) {
  const select = selection(choix, actuelle);
  select.addEventListener('change', () => quandChange(select.value));
  return enveloppe(libelle, select);
}

/**
 * Un reglage en boutons (un seul choix a la fois).
 * @param {string} libelle le libelle
 * @param {Array<[string, string]>} choix les choix
 * @param {string} actuelle la valeur actuelle
 * @param {(v: string) => void} quandChange appele avec la valeur choisie
 * @returns {HTMLElement} le reglage
 */
function boutons(libelle, choix, actuelle, quandChange) {
  const rangee = document.createElement('div');
  rangee.className = 'boutons-reglage';
  rangee.setAttribute('role', 'group');
  for (const [v, l] of choix) {
    const b = document.createElement('button');
    b.type = 'button';
    b.textContent = l;
    b.setAttribute('aria-pressed', String(v === actuelle));
    b.addEventListener('click', () => quandChange(v));
    rangee.append(b);
  }
  const zone = document.createElement('div');
  zone.className = 'reglage';
  zone.append(Object.assign(document.createElement('span'), { className: 'libelle', textContent: libelle }), rangee);
  return zone;
}

/**
 * Un curseur (avec sa valeur affichee), qui met la page a jour en direct.
 * @param {string} libelle le libelle
 * @param {number} valeur la valeur actuelle
 * @param {number} min le minimum
 * @param {number} max le maximum
 * @param {string} unite l'unite affichee (« px », « % »)
 * @param {(v: number) => void} quandChange appele quand on lache le curseur
 * @returns {HTMLElement} le reglage
 */
function curseur(libelle, valeur, min, max, unite, quandChange) {
  const entree = Object.assign(document.createElement('input'), { type: 'range', min, max, value: valeur });
  const affiche = Object.assign(document.createElement('output'), { textContent: `${valeur}${unite}` });
  entree.addEventListener('input', () => { affiche.textContent = `${entree.value}${unite}`; });
  entree.addEventListener('change', () => quandChange(Number(entree.value)));
  const ligne = document.createElement('div');
  ligne.className = 'curseur';
  ligne.append(entree, affiche);
  return enveloppe(libelle, ligne);
}

/**
 * Un choix de couleur (avec un bouton pour revenir a « aucune »).
 * @param {string} libelle le libelle
 * @param {?string} valeur la couleur actuelle (« #rrggbb »), ou rien
 * @param {(v: string) => void} quandChange appele avec la couleur (ou '' pour aucune)
 * @param {boolean} [effacable] false pour ne pas proposer « couleur par defaut » (theme)
 * @returns {HTMLElement} le reglage
 */
function couleur(libelle, valeur, quandChange, effacable = true) {
  const entree = Object.assign(document.createElement('input'), { type: 'color', value: valeur || '#000000' });
  entree.addEventListener('change', () => quandChange(entree.value));
  const ligne = document.createElement('div');
  ligne.className = 'couleur';
  ligne.append(entree);
  if (valeur && effacable) ligne.append(outil('✕', 'Couleur par défaut', false, () => quandChange('')));
  else if (!valeur) ligne.append(Object.assign(document.createElement('span'), { className: 'aide', textContent: 'par défaut' }));
  return enveloppe(libelle, ligne);
}

/**
 * Un interrupteur oui/non.
 * @param {string} libelle le libelle
 * @param {boolean} actif l'etat actuel
 * @param {(v: boolean) => void} quandChange appele avec le nouvel etat
 * @returns {HTMLElement} le reglage
 */
function bascule(libelle, actif, quandChange) {
  const label = document.createElement('label');
  label.className = 'reglage bascule';
  const caseACocher = Object.assign(document.createElement('input'), { type: 'checkbox', checked: actif });
  caseACocher.addEventListener('change', () => quandChange(caseACocher.checked));
  label.append(caseACocher, Object.assign(document.createElement('span'), { textContent: libelle }));
  return label;
}

// ================================================================ theme

const dialogueTheme = document.getElementById('dialogue-theme');

/** Ouvre la fenetre du theme (themes prets, couleurs, polices, coins, boutons). */
function ouvrirTheme() {
  const corps = dialogueTheme.querySelector('.corps-theme');
  corps.replaceChildren();
  const modeles = document.createElement('div');
  modeles.className = 'modeles-theme';
  const noms = { ocean: 'Océan', dojo: 'Dojo', foret: 'Forêt', soleil: 'Soleil', nuit: 'Nuit', elegant: 'Élégant' };
  for (const [cle, theme] of Object.entries(D.themes)) {
    const carte = document.createElement('button');
    carte.type = 'button';
    carte.className = 'modele-theme';
    carte.setAttribute('aria-pressed', String(etat.theme.modele === cle));
    carte.style.cssText = `background:${theme.fond};color:${theme.texte};font-family:'${theme.policeTitre}',sans-serif`;
    const pastilles = document.createElement('span');
    pastilles.className = 'pastilles';
    for (const c of [theme.primaire, theme.secondaire, theme.surface]) {
      pastilles.append(Object.assign(document.createElement('span'), { style: `background:${c}` }));
    }
    carte.append(pastilles, Object.assign(document.createElement('strong'), { textContent: noms[cle] ?? cle }));
    carte.addEventListener('click', () => enregistrerTheme({ modele: cle }));
    modeles.append(carte);
  }
  corps.append(modeles);
  const t = etat.theme;
  const perso = valeur => enregistrerTheme({ ...t, modele: 'perso', ...valeur });
  const polices = D.polices.map(p => [p, p]);
  corps.append(
    groupe('Couleurs',
      couleur('Principale (boutons, liens)', t.primaire, v => v && perso({ primaire: v }), false),
      couleur('Accent (dégradés)', t.secondaire, v => v && perso({ secondaire: v }), false),
      couleur('Fond de la page', t.fond, v => v && perso({ fond: v }), false),
      couleur('Fond des cartes', t.surface, v => v && perso({ surface: v }), false),
      couleur('Texte', t.texte, v => v && perso({ texte: v }), false)),
    groupe('Polices',
      liste('Titres', polices, t.policeTitre, v => perso({ policeTitre: v })),
      liste('Texte', polices, t.policeTexte, v => perso({ policeTexte: v }))),
    groupe('Formes',
      curseur('Coins arrondis', Number(t.arrondi), 0, 32, 'px', v => perso({ arrondi: String(v) })),
      boutons('Boutons', [['plein', 'Pleins'], ['contour', 'Contour'], ['pilule', 'Pilule']], t.bouton,
        v => perso({ bouton: v }))));
  if (!dialogueTheme.open) dialogueTheme.showModal();
}

/**
 * Enregistre le theme et l'applique tout de suite a la page.
 * @param {object} theme les reglages (un modele, ou des reglages personnalises)
 */
async function enregistrerTheme(theme) {
  montrerStatut('Enregistrement du thème…', 'attente');
  try {
    const reponse = await fetch('/site/theme', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json',
        [racine.dataset.csrfEntete]: racine.dataset.csrf },
      body: JSON.stringify(theme)
    });
    const donnees = await reponse.json();
    if (!reponse.ok) throw new Error(donnees.message ?? 'Thème refusé.');
    etat.theme = donnees;
    appliquerTheme();
    if (versionLocale === versionEnregistree) montrerStatut('✓ Thème enregistré', 'ok');
    if (dialogueTheme.open) ouvrirTheme(); // redessine la fenetre (choix actif), sans la rouvrir si elle est fermee
  } catch (erreur) {
    montrerStatut(erreur.message || 'Thème non enregistré.', 'erreur');
  }
}

// ============================================================ commandes

document.getElementById('bouton-theme').addEventListener('click', ouvrirTheme);
document.getElementById('bouton-annuler').addEventListener('click', () => annuler(false));
document.getElementById('bouton-refaire').addEventListener('click', () => annuler(true));
dialogueTheme.querySelector('.fermer').addEventListener('click', () => dialogueTheme.close());

// Les appareils : la toile prend la largeur d'un telephone, d'une tablette ou d'un ordinateur.
// (« .appareils » : l'editeur lui-meme porte aussi un attribut data-appareil.)
document.querySelectorAll('.appareils [data-appareil]').forEach(bouton => {
  bouton.addEventListener('click', () => {
    racine.dataset.appareil = bouton.dataset.appareil;
    appliquerTheme();
    document.querySelectorAll('.appareils [data-appareil]').forEach(b => b.setAttribute('aria-pressed', String(b === bouton)));
  });
});

// Sur petit ecran (Fold plie), les panneaux s'ouvrent par les boutons du bas.
document.querySelectorAll('[data-panneau]').forEach(bouton => {
  bouton.addEventListener('click', () => {
    const classe = `${bouton.dataset.panneau}-ouverts`;
    const ouvert = racine.classList.contains(classe);
    racine.classList.remove('blocs-ouverts', 'reglages-ouverts');
    if (!ouvert) racine.classList.add(classe);
  });
});

// Un clic dans le vide de la toile : plus rien n'est choisi.
toile.addEventListener('click', evenement => {
  if (evenement.target === toile) rienChoisir();
});
defilement.addEventListener('click', evenement => {
  if (evenement.target === defilement) rienChoisir();
});

// Une image glissee depuis l'ordinateur sur la toile : elle devient un bloc image.
// Une image lachee a cote de la toile ne doit pas etre ouverte par le navigateur (on quitterait l'editeur).
document.addEventListener('dragover', evenement => evenement.preventDefault());
document.addEventListener('drop', evenement => evenement.preventDefault());
toile.addEventListener('dragover', evenement => evenement.preventDefault());
toile.addEventListener('drop', async evenement => {
  const fichier = [...(evenement.dataTransfer?.files ?? [])].find(f => f.type.startsWith('image/'));
  if (!fichier) return;
  evenement.preventDefault();
  const image = await envoyerImage(fichier);
  if (!image) return;
  const bloc = nouveauBloc('IMAGE');
  bloc.valeurs.image = String(image.id);
  changer(() => {
    if (!etat.mise.sections.length) etat.mise.sections.push(sectionColonnes(1));
    const section = etat.mise.sections[etat.mise.sections.length - 1];
    if (section.mode === 'LIBRE') section.elements.push(bloc); else section.colonnes[0].elements.push(bloc);
    etat.selection = { sorte: 'element', id: bloc.id };
  });
});

// Le clavier : Ctrl+Z annule, Ctrl+Y refait, Suppr supprime le bloc choisi, Echap ne choisit plus rien.
document.addEventListener('keydown', evenement => {
  if (dialogueTheme.open) return; // la fenetre du theme gere elle-meme Echap
  if (evenement.target.closest?.('input, textarea, select, [contenteditable="true"], [contenteditable="plaintext-only"]')) return;
  const ctrl = evenement.ctrlKey || evenement.metaKey;
  if (ctrl && evenement.key.toLowerCase() === 'z') { evenement.preventDefault(); annuler(evenement.shiftKey); }
  else if (ctrl && evenement.key.toLowerCase() === 'y') { evenement.preventDefault(); annuler(true); }
  else if (ctrl && evenement.key.toLowerCase() === 'd' && etat.selection?.sorte === 'element') {
    evenement.preventDefault();
    dupliquerBloc(etat.selection.id);
  } else if ((evenement.key === 'Delete' || evenement.key === 'Backspace') && etat.selection?.sorte === 'element') {
    evenement.preventDefault();
    supprimerBloc(etat.selection.id);
  } else if (evenement.key === 'Escape') rienChoisir();
});

// Sur un petit ecran (Fold plie, telephone), on commence par l'aperçu « telephone ».
if (window.innerWidth < 700) {
  racine.dataset.appareil = 'tel';
  document.querySelectorAll('.appareils [data-appareil]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.appareil === 'tel')));
}

// La fenetre change de taille (Fold que l'on ouvre, panneau...) : la toile se reajuste.
// (requestAnimationFrame : on attend l'image suivante, pour ne pas changer la taille pendant que le navigateur la mesure.)
new ResizeObserver(() => requestAnimationFrame(appliquerTheme)).observe(defilement);

toutDessiner();
montrerStatut('✓ À jour', 'ok');
