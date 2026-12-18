/*
  Les reglages de style de l'editeur visuel du site : les choix proposes dans
  le panneau, et leur traduction en CSS pour l'aperçu en direct.

  C'est le jumeau de la classe Java StylesSite (qui fabrique le CSS du site
  public) : les deux doivent rester d'accord. Les classes sont dans site.css.
  JavaScript moderne, sans bibliotheque.
*/

/** Les animations d'apparition proposees. */
export const ANIMATIONS = [
  ['aucune', 'Aucune'], ['fondu', 'Fondu'], ['monte', 'Monte'], ['gauche', 'Arrive de gauche'],
  ['droite', 'Arrive de droite'], ['zoom', 'Zoom'], ['rebond', 'Rebond'], ['flou', 'Flou → net']
];

/** Les choix des reglages a liste, pour les blocs. */
export const CHOIX_BLOC = {
  align: [['gauche', '⯇ Gauche'], ['centre', '☰ Centre'], ['droite', 'Droite ⯈']],
  taille: [['s', 'Petit'], ['m', 'Normal'], ['l', 'Grand'], ['xl', 'Très grand'], ['xxl', 'Énorme']],
  police: [['texte', 'Texte du thème'], ['titre', 'Titres du thème'], ['serif', 'Élégante'],
    ['manuscrite', 'Manuscrite'], ['impact', 'Impact']],
  ombre: [['aucune', 'Aucune'], ['douce', 'Douce'], ['forte', 'Forte'], ['lueur', 'Lueur colorée']],
  survol: [['aucun', 'Aucun'], ['souleve', 'Se soulève'], ['zoom', 'Grossit'], ['lueur', 'S\'illumine']],
  fond: [['aucun', 'Aucun'], ['couleur', 'Couleur'], ['degrade', 'Dégradé'], ['image', 'Image']]
};

/** Les choix des reglages a liste, pour les sections. */
export const CHOIX_SECTION = {
  largeur: [['etroite', 'Étroite'], ['normale', 'Normale'], ['large', 'Large'], ['pleine', 'Toute la largeur']],
  hauteur: [['auto', 'Selon le contenu'], ['moyenne', 'Moitié d\'écran'], ['grande', 'Grande'],
    ['ecran', 'Écran entier']],
  alignVertical: [['haut', 'En haut'], ['centre', 'Au milieu'], ['bas', 'En bas']],
  fond: CHOIX_BLOC.fond
};

/**
 * Le fond (couleur, degrade ou image avec voile), comme StylesSite.fond.
 * @param {object} s les reglages
 * @param {string} adresse le debut des adresses du site (« /s/club »)
 * @param {Set<string>} classes les classes (on y ajoute « avec-fond »...)
 * @returns {string} la variable CSS du fond, ou une chaine vide
 */
function fond(s, adresse, classes) {
  const c1 = s.fondCouleur ?? '#6c47ff';
  const c2 = s.fondCouleur2 ?? '#db2777';
  let valeur = null;
  if (s.fond === 'couleur') valeur = c1;
  if (s.fond === 'degrade') valeur = `linear-gradient(${s.angle ?? '135'}deg,${c1},${c2})`;
  if (s.fond === 'image' && s.fondImage) {
    const voile = Number(s.voile ?? '35') / 100;
    valeur = `linear-gradient(rgba(0,0,0,${voile}),rgba(0,0,0,${voile})),`
      + `url('${adresse}/images/${s.fondImage}') center/cover no-repeat`;
    classes.add('fond-image');
  }
  if (!valeur) return '';
  classes.add('avec-fond');
  return `--fond-bloc:${valeur};`;
}

/**
 * L'animation d'apparition, comme StylesSite.animation.
 * @param {object} s les reglages
 * @param {Set<string>} classes les classes (on y ajoute « anim anim-fondu »)
 * @returns {string} les variables CSS du delai et de la duree
 */
function animation(s, classes) {
  if (!s.animation || s.animation === 'aucune') return '';
  classes.add('anim');
  classes.add(`anim-${s.animation}`);
  return (s.delai ? `--delai:${s.delai}ms;` : '') + (s.duree ? `--duree:${s.duree}ms;` : '');
}

/**
 * Le CSS d'un bloc (classes et variables), comme StylesSite.cssBloc.
 * @param {object} style les reglages du bloc
 * @param {string} adresse le debut des adresses du site
 * @returns {{classes: string, css: string}} ses classes et son attribut style
 */
export function cssBloc(style = {}, adresse = '') {
  const s = style;
  const classes = new Set();
  for (const [cle, prefixe] of [['align', 'align-'], ['taille', 'taille-'], ['police', 'police-'],
    ['ombre', 'ombre-'], ['survol', 'survol-']]) {
    if (s[cle]) classes.add(prefixe + s[cle]);
  }
  if (s.gras === 'gras') classes.add('gras');
  if (s.verre === 'oui') classes.add('verre');
  let css = fond(s, adresse, classes);
  if (s.couleurTexte) css += `--texte-bloc:${s.couleurTexte};`;
  if (s.marge) css += `--pad:${s.marge}px;`;
  if (s.rayon) css += `--rayon:${s.rayon}px;`;
  if (s.bordure && s.bordure !== '0') css += `--bord:${s.bordure}px solid ${s.bordureCouleur ?? '#d0d4e4'};`;
  if (s.largeur) css += `--lmax:${s.largeur}%;`;
  if (s.hauteur) css += `--hmin:${s.hauteur}px;`;
  css += animation(s, classes);
  return { classes: [...classes].join(' '), css };
}

/**
 * Le CSS d'une section (classes et variables), comme StylesSite.cssSection.
 * @param {object} style les reglages de la section
 * @param {string} adresse le debut des adresses du site
 * @returns {{classes: string, css: string}} ses classes et son attribut style
 */
export function cssSection(style = {}, adresse = '') {
  const s = style;
  const classes = new Set([`largeur-${s.largeur ?? 'normale'}`]);
  if (s.hauteur) classes.add(`hauteur-${s.hauteur}`);
  if (s.alignVertical) classes.add(`vertical-${s.alignVertical}`);
  if (s.fixe === 'oui') classes.add('fond-fixe');
  let css = fond(s, adresse, classes);
  if (s.couleurTexte) css += `--texte-section:${s.couleurTexte};`;
  if (s.marge) css += `--marge-section:${s.marge}px;`;
  if (s.ecart) css += `--ecart:${s.ecart}px;`;
  css += animation(s, classes);
  return { classes: [...classes].join(' '), css };
}

/**
 * Les variables CSS du theme, comme StylesSite.cssTheme.
 * @param {object} theme le theme (couleurs, polices, arrondi, boutons)
 * @returns {string} les variables CSS a poser sur l'element « site »
 */
export function cssTheme(theme) {
  const famille = nom => `'${nom}',${['Playfair Display', 'Lora'].includes(nom) ? 'Georgia,serif' : 'system-ui,sans-serif'}`;
  return `--couleur:${theme.primaire};--couleur2:${theme.secondaire};--fond:${theme.fond};`
    + `--surface:${theme.surface};--texte:${theme.texte};--rayon-theme:${theme.arrondi}px;`
    + `--police:${famille(theme.policeTexte)};--police-titre:${famille(theme.policeTitre)};`;
}
