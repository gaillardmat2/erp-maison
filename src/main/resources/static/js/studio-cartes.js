/*
  Les cartes d'une app du Studio (gabarit studio/vue.html, vue « cartes ») :
  une carte par fiche, avec son titre (le premier champ), ses autres champs,
  et des boutons d'action pour les champs utiles a contacter quelqu'un :
    - e-mail    : « ✉ Écrire » (ouvre la messagerie) ;
    - telephone : « ☎ Appeler » et « WhatsApp » (ouvre TON WhatsApp, sur le
                  telephone ou WhatsApp Web, avec la conversation prete).
  Parfait pour une app de contacts, de parents, de moniteurs...
*/

import { racine, base, filtre, compteur, dire, charger, contient, element } from './studio-commun.js';
import { preparerFiltres, passe, nombreDeFiltres, afficherTotaux } from './studio-filtres.js';

/** L'etat des cartes : fiches, colonnes, recherche. */
const etat = { colonnes: [], lignes: [], recherche: '' };

/**
 * Le numero a donner a WhatsApp : chiffres seulement, avec l'indicatif du pays.
 * Un numero belge ecrit « 0470 12 34 56 » devient 32470123456.
 * @param {string} telephone le numero tel qu'il est enregistre
 * @returns {string} le numero pour WhatsApp
 */
function numeroWhatsApp(telephone) {
  const chiffres = telephone.replace(/[^+0-9]/g, '');
  if (chiffres.startsWith('+')) return chiffres.slice(1);
  if (chiffres.startsWith('00')) return chiffres.slice(2);
  if (chiffres.startsWith('0')) return `32${chiffres.slice(1)}`; // Belgique par defaut
  return chiffres;
}

/**
 * Un bouton-lien d'action.
 * @param {string} texte   le texte du bouton
 * @param {string} adresse l'adresse ouverte
 * @param {string} classe  sa couleur (classe CSS)
 * @returns {HTMLAnchorElement} le bouton
 */
function action(texte, adresse, classe) {
  const lien = element('a', `carte-action ${classe}`, texte);
  lien.href = adresse;
  if (adresse.startsWith('https://')) {
    lien.target = '_blank';
    lien.rel = 'noopener';
  }
  return lien;
}

/**
 * Les initiales d'un titre, pour la pastille de couleur de la carte.
 * @param {string} titre le titre (« Léa Dupont »)
 * @returns {string} les initiales (« LD »)
 */
function initiales(titre) {
  return titre.split(/\s+/).filter(Boolean).slice(0, 2).map(mot => mot[0].toUpperCase()).join('') || '?';
}

/**
 * Une couleur stable tiree d'un texte (la meme personne garde toujours la meme couleur).
 * @param {string} texte le texte
 * @returns {string} une teinte, de 0 a 359
 */
function teinte(texte) {
  let somme = 0;
  for (const lettre of texte) somme = (somme * 31 + lettre.codePointAt(0)) % 360;
  return String(somme);
}

/**
 * Dessine une carte.
 * @param {{id: number, cases: object}} ligne la fiche
 * @returns {HTMLElement} la carte
 */
function carte(ligne) {
  // Le titre : le premier champ qui n'est ni un e-mail, ni un telephone, ni cache
  // (ceux-la restent dans le detail, avec leurs boutons Ecrire / Appeler / WhatsApp).
  const premiere = etat.colonnes.find(c => !c.cache && c.type !== 'EMAIL' && c.type !== 'TELEPHONE')
    ?? etat.colonnes[0];
  const autres = etat.colonnes.filter(c => c !== premiere);
  const titre = ligne.cases[premiere.cle]?.texte || 'Fiche';
  const article = element('article', 'carte-fiche');

  const tete = element('a', 'carte-tete');
  tete.href = `${base}/fiches/${ligne.id}`;
  const pastille = element('span', 'carte-initiales', initiales(titre));
  pastille.style.setProperty('--teinte', teinte(titre));
  pastille.setAttribute('aria-hidden', 'true');
  tete.append(pastille, element('span', 'carte-titre', titre));
  article.append(tete);

  const details = element('dl', 'carte-details');
  const actions = element('div', 'carte-actions');
  for (const colonne of autres) {
    const contenu = ligne.cases[colonne.cle];
    if (!contenu?.texte || colonne.cache) continue;
    details.append(element('dt', '', colonne.nom), element('dd', '', contenu.texte));
    // Adresses sures : debut fixe (mailto:, tel:, https://wa.me/), et seulement des chiffres pour le telephone.
    if (colonne.type === 'EMAIL') actions.append(action('✉ Écrire', `mailto:${contenu.valeur}`, 'action-email'));
    if (colonne.type === 'TELEPHONE') {
      actions.append(action('☎ Appeler', `tel:${contenu.valeur.replace(/[^+0-9]/g, '')}`, 'action-appel'));
      actions.append(action('WhatsApp', `https://wa.me/${numeroWhatsApp(contenu.valeur)}`, 'action-whatsapp'));
    }
  }
  if (details.childElementCount) article.append(details);
  if (actions.childElementCount) article.append(actions);
  return article;
}

/** Dessine toutes les cartes qui passent la recherche et les filtres. */
function dessiner() {
  const cherche = etat.recherche.toLowerCase();
  const lignes = etat.lignes.filter(l => contient(l, cherche) && passe(l));
  const grille = element('div', 'cartes');
  lignes.forEach(ligne => grille.append(carte(ligne)));
  racine.replaceChildren(lignes.length ? grille : element('p', 'vide', 'Aucune fiche.'));
  compteur.textContent = `${lignes.length} fiche(s)` + (etat.recherche || nombreDeFiltres() ? ` sur ${etat.lignes.length}` : '');
  afficherTotaux(lignes);
}

filtre?.addEventListener('input', () => {
  etat.recherche = filtre.value.trim();
  dessiner();
});

(async () => {
  const donnees = await charger();
  if (!donnees) return;
  Object.assign(etat, { colonnes: donnees.colonnes, lignes: donnees.lignes });
  if (!etat.colonnes.length) {
    racine.replaceChildren(element('p', 'vide', 'Cette app n\'a pas encore de champ.'));
    dire('');
    return;
  }
  // Les plus recentes d'abord : c'est souvent ce qu'on cherche.
  etat.lignes.reverse();
  preparerFiltres(etat.colonnes, racine.dataset.app, dessiner);
  dessiner();
  dire('Touchez une carte pour ouvrir sa fiche.');
})();
