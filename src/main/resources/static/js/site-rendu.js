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
    case 'BANNIERE': {
      const banniere = balise('div', 'bloc banniere-site');
      const texte = balise('div', 'banniere-texte');
      const titre = balise('h2', 'banniere-titre', v.titre || 'Votre grand titre');
      if (!v.titre) titre.classList.add('vide-editeur');
      texte.append(titre);
      paragraphes(texte, v.accroche || 'Une phrase qui donne envie : pour qui, quoi, où.');
      texte.querySelectorAll('p').forEach(p => p.classList.add('banniere-accroche'));
      // Comme sur le site public : le bouton n'apparait que s'il a un texte ET une destination.
      if (v.bouton && v.lien) texte.append(balise('span', 'bouton-site', v.bouton));
      banniere.append(texte);
      if (v.image) {
        banniere.classList.add('avec-image');
        const img = balise('img', 'banniere-image');
        img.src = `${contexte.adresse}/images/${v.image}`;
        img.alt = '';
        img.draggable = false;
        banniere.append(img);
      }
      return { noeud: banniere, editable: { balise: titre, cle: 'titre' } };
    }
    case 'GALERIE': {
      const section = balise('section', 'bloc galerie-site');
      if (v.titre) section.append(balise('h2', '', v.titre));
      const numeros = (v.images ?? '').split(',').filter(Boolean);
      if (!numeros.length) return { noeud: invite('🖼 Choisissez les photos de la galerie (réglages à droite)'), editable: null };
      const sorte = v.affichage || 'Grille';
      const photos = balise('div', `galerie-photos ${sorte === 'Carrousel' ? 'carrousel' : sorte === 'Mosaïque' ? 'mosaique' : 'grille-photos'}`);
      numeros.forEach(n => {
        const img = balise('img');
        img.src = `${contexte.adresse}/images/${n}`;
        img.alt = '';
        img.draggable = false;
        photos.append(img);
      });
      section.append(photos);
      return { noeud: section, editable: null };
    }
    case 'CARTES': {
      const grille = balise('div', 'bloc cartes-site');
      grille.style.setProperty('--cartes', v.colonnes || '3');
      (v.lignes || '🥋 | Aiki-jutsu | Dès 6 ans\n🧘 | Self-défense | Pour les ados et adultes\n🏅 | Stages | Pendant les vacances')
        .split('\n').filter(l => l.trim()).forEach(ligne => {
          const [a, b2, c] = ligne.split('|').map(x => x.trim());
          const carte = balise('article', 'carte-icone');
          if (b2 !== undefined) carte.append(balise('span', 'icone-carte', a));
          carte.append(balise('h3', '', b2 ?? a));
          if (c) carte.append(balise('p', '', c));
          grille.append(carte);
        });
      if (!v.lignes) grille.classList.add('vide-editeur');
      return { noeud: grille, editable: null };
    }
    case 'CHIFFRES': {
      const grille = balise('div', 'bloc chiffres-site');
      (v.lignes || '120 | élèves\n15 | ans d\'expérience\n3 | dojos').split('\n').filter(l => l.trim()).forEach(ligne => {
        const [nombre, libelle] = ligne.split('|').map(x => x.trim());
        const case_ = balise('div', 'chiffre-site');
        case_.append(balise('strong', 'chiffre-nombre', nombre));
        if (libelle) case_.append(balise('span', '', libelle));
        grille.append(case_);
      });
      if (!v.lignes) grille.classList.add('vide-editeur');
      return { noeud: grille, editable: null };
    }
    case 'VIDEO': {
      // Dans l'editeur : l'image de la video (pas le lecteur, qui capterait les clics).
      // Meme regle que BlocsService.VIDEO_YOUTUBE : seule une adresse YouTube (ou un numero seul) montre un apercu.
      const trouve = (v.adresse ?? '').trim().match(/^(?:(?:https?:\/\/)?(?:www\.|m\.)?(?:youtube\.com\/(?:watch\?(?:.*&)?v=|shorts\/|embed\/)|youtu\.be\/)([A-Za-z0-9_-]{11})(?:[?&#].*)?|([A-Za-z0-9_-]{11}))$/);
      const numero = trouve?.[1] ?? trouve?.[2];
      if (!numero) return { noeud: invite('▶ Collez l\'adresse d\'une vidéo YouTube (réglages à droite)'), editable: null };
      const figure = balise('figure', 'bloc video-site');
      const cadre = balise('div', 'cadre-video');
      const img = balise('img');
      img.src = `https://i.ytimg.com/vi/${numero}/hqdefault.jpg`;
      img.alt = 'Aperçu de la vidéo';
      img.style.cssText = 'width:100%;height:100%;object-fit:cover';
      img.draggable = false;
      cadre.append(img, balise('span', 'lecture-editeur', '▶'));
      figure.append(cadre);
      if (v.legende) figure.append(balise('figcaption', '', v.legende));
      return { noeud: figure, editable: null };
    }
    case 'PLAN': {
      const carte = balise('section', 'bloc plan-site carte-site');
      if (v.adresse) paragraphes(carte, `📍 ${v.adresse}`);
      else carte.append(invite('🗺 Indiquez l\'adresse de la salle (réglages à droite)'));
      carte.append(balise('span', 'bouton-site', '🗺 Afficher le plan'));
      return { noeud: carte, editable: null };
    }
    case 'SEPARATEUR': {
      const zone = balise('div', `bloc separateur-site${v.retourne === 'true' ? ' retourne' : ''}`);
      const formes = {
        Vague: 'M0,64 C200,140 400,0 600,64 C800,128 1000,8 1200,64 L1200,120 L0,120 Z',
        'Vagues douces': 'M0,80 C150,40 300,110 450,80 C600,50 750,110 900,80 C1050,50 1125,90 1200,80 L1200,120 L0,120 Z',
        Pointes: 'M0,120 L100,40 L200,120 L300,40 L400,120 L500,40 L600,120 L700,40 L800,120 L900,40 L1000,120 L1100,40 L1200,120 Z',
        Courbe: 'M0,120 Q600,-40 1200,120 Z',
        Ligne: 'M0,54 L1200,54 L1200,66 L0,66 Z'
      };
      const ns = 'http://www.w3.org/2000/svg';
      const svg = document.createElementNS(ns, 'svg');
      svg.setAttribute('viewBox', '0 0 1200 120');
      svg.setAttribute('preserveAspectRatio', 'none');
      const chemin = document.createElementNS(ns, 'path');
      chemin.setAttribute('d', formes[v.forme] ?? formes.Vague);
      svg.append(chemin);
      zone.append(svg);
      return { noeud: zone, editable: null };
    }
    default:
      return { noeud: invite(`Bloc « ${element.type} »`), editable: null };
  }
}
