/*
  L'aperçu du contenu des blocs dans l'editeur visuel du site.

  Chaque sorte de bloc est dessinee avec les memes balises et les memes classes
  que le site public (fragments/blocs-site.html) : l'editeur montre ce que le
  visiteur verra. Les blocs relies au Studio (formulaire, liste) montrent une
  silhouette : leurs vraies donnees n'apparaissent que sur le site.

  Tout le texte est pose avec textContent : il n'est jamais interprete comme du
  HTML. JavaScript moderne, sans bibliotheque.
*/

/**
 * Fabrique une balise.
 * @param {string} nom le nom de la balise (« h2 »)
 * @param {string} [classes] ses classes
 * @param {string} [texte] son texte
 * @returns {HTMLElement} la balise
 */
function balise(nom, classes = '', texte = '') {
  const element = document.createElement(nom);
  if (classes) element.className = classes;
  if (texte) element.textContent = texte;
  return element;
}

/**
 * Remplit une balise avec un texte en paragraphes (ligne vide = nouveau
 * paragraphe, retour a la ligne = <br>), comme le site public.
 * @param {HTMLElement} dans la balise a remplir
 * @param {string} texte le texte
 */
function paragraphes(dans, texte) {
  texte.split(/\n\s*\n/).filter(p => p.trim()).forEach(paragraphe => {
    const p = balise('p');
    paragraphe.trim().split('\n').forEach((ligne, i) => {
      if (i > 0) p.append(balise('br'));
      p.append(document.createTextNode(ligne));
    });
    dans.append(p);
  });
}

/**
 * Un texte d'invitation, quand un bloc n'est pas encore rempli.
 * @param {string} texte ce qu'il faut faire
 * @returns {HTMLElement} la balise grisee
 */
function invite(texte) {
  return balise('p', 'bloc invite-editeur', texte);
}

/**
 * Dessine le contenu d'un bloc.
 * @param {{type: string, valeurs: object}} element le bloc (sa sorte et ses cases)
 * @param {object} contexte ce qu'il faut pour dessiner :
 *   adresse (debut des adresses du site), apps (apps du Studio : id, nom)
 * @returns {{noeud: HTMLElement, editable: ?{balise: HTMLElement, cle: string}}}
 *   la balise du bloc, et la partie modifiable directement a l'ecran (titre,
 *   texte, bouton), avec le nom de la case qu'elle remplit
 */
export function dessiner(element, contexte) {
  const v = element.valeurs ?? {};
  const nomApp = id => contexte.apps.find(a => String(a.id) === String(id))?.nom ?? '(app à choisir)';
  switch (element.type) {
    case 'TITRE': {
      const h2 = balise('h2', 'bloc bloc-titre', v.texte || 'Votre titre');
      if (!v.texte) h2.classList.add('vide-editeur');
      return { noeud: h2, editable: { balise: h2, cle: 'texte' } };
    }
    case 'TEXTE': {
      const div = balise('div', 'bloc bloc-texte');
      const zone = balise('p', 'texte-editeur', v.texte || 'Écrivez votre texte ici…');
      if (!v.texte) zone.classList.add('vide-editeur');
      div.append(zone);
      return { noeud: div, editable: { balise: zone, cle: 'texte' } };
    }
    case 'IMAGE': {
      if (!v.image) return { noeud: invite('🖼 Choisissez ou glissez une image (réglages à droite)'), editable: null };
      const figure = balise('figure', 'bloc bloc-image');
      const img = balise('img');
      img.src = `${contexte.adresse}/images/${v.image}`;
      img.alt = v.legende ?? '';
      img.draggable = false;
      figure.append(img);
      if (v.legende) figure.append(balise('figcaption', '', v.legende));
      return { noeud: figure, editable: null };
    }
    case 'BOUTON': {
      const p = balise('p', 'bloc bloc-bouton');
      const a = balise('a', 'bouton-site', v.texte || 'Mon bouton');
      a.href = '#';
      a.addEventListener('click', evenement => evenement.preventDefault());
      p.append(a);
      return { noeud: p, editable: { balise: a, cle: 'texte' } };
    }
    case 'HORAIRES': {
      const carte = balise('section', 'bloc carte-site');
      carte.append(balise('h2', '', v.titre || 'Horaires'));
      const table = balise('table', 'horaires');
      const corps = balise('tbody');
      (v.lignes || 'Lundi | 18h-19h | Enfants\nMercredi | 19h-20h30 | Adultes').split('\n')
        .filter(l => l.trim()).forEach(ligne => {
          const tr = balise('tr');
          ligne.split('|').forEach((colonne, i) => tr.append(balise('td', i === 0 ? 'jour' : '', colonne.trim())));
          corps.append(tr);
        });
      table.append(corps);
      carte.append(table);
      return { noeud: carte, editable: null };
    }
    case 'CONTACT': {
      const carte = balise('section', 'bloc carte-site');
      carte.append(balise('h2', '', 'Nous trouver'));
      if (v.adresse) paragraphes(carte, v.adresse);
      const liste = balise('ul', 'contact');
      // Une pastille par moyen de contact (append ne renvoie rien : on fabrique le li d'abord).
      const pastille = texte => {
        const li = balise('li');
        li.append(balise('a', '', texte));
        liste.append(li);
      };
      if (v.telephone) pastille(`☎ ${v.telephone}`);
      if (v.email) pastille(`✉ ${v.email}`);
      if (v.carte === 'true') pastille('🗺 Voir sur la carte');
      carte.append(liste);
      if (!v.adresse && !v.telephone && !v.email) carte.append(invite('Ajoutez l\'adresse, le téléphone ou l\'e-mail.'));
      return { noeud: carte, editable: null };
    }
    case 'FORMULAIRE': {
      const carte = balise('section', 'bloc carte-site');
      if (v.titre) carte.append(balise('h2', '', v.titre));
      carte.append(invite(v.app ? `📝 Formulaire : chaque envoi devient une fiche de « ${nomApp(v.app)} ».`
        : '📝 Choisissez l\'app du Studio qui reçoit les envois.'));
      const bouton = balise('span', 'bouton-site', v.bouton || 'Envoyer');
      carte.append(bouton);
      return { noeud: carte, editable: null };
    }
    case 'LISTE': {
      const carte = balise('section', 'bloc carte-site');
      if (v.titre) carte.append(balise('h2', '', v.titre));
      carte.append(invite(v.app ? `📋 Les fiches de « ${nomApp(v.app)} » s'afficheront ici.`
        : '📋 Choisissez l\'app du Studio à afficher.'));
      return { noeud: carte, editable: null };
    }
    default:
      return { noeud: invite(`Bloc « ${element.type} »`), editable: null };
  }
}
