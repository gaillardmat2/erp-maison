/*
  Le petit script du site public (public/page.html) : il joue les animations
  d'apparition, et fait vivre certains blocs (chiffres qui defilent, fleches du
  carrousel, photos agrandies, plan charge a la demande : voir activer()). Chaque bloc ou section anime (classe « anim ») est cache par
  site.css jusqu'a ce qu'il arrive a l'ecran ; on lui ajoute alors la classe
  « visible », et CSS fait le reste (fondu, glisse, zoom...).

  JavaScript moderne, sans bibliotheque. Sans ce script, rien n'est cache
  (site.css ne cache que si la page a la classe « js-actif »).
*/

/**
 * Observe les elements animes d'une zone et les revele a leur arrivee a l'ecran.
 * @param {ParentNode} zone ou chercher les elements animes (la page entiere au chargement)
 */
export function animer(zone = document) {
  const animes = zone.querySelectorAll('.anim:not(.visible)');
  // Navigateur trop ancien : on montre tout de suite.
  if (!('IntersectionObserver' in window)) {
    animes.forEach(element => element.classList.add('visible'));
    return;
  }
  const observateur = new IntersectionObserver((entrees) => {
    entrees.forEach(entree => {
      if (entree.isIntersecting) {
        entree.target.classList.add('visible');
        observateur.unobserve(entree.target); // une seule fois : il reste visible ensuite
      }
    });
  // threshold 0 : des qu'un bout apparait (meme un bloc plus haut que l'ecran est revele).
  }, { threshold: 0, rootMargin: '0px 0px -40px 0px' });
  animes.forEach(element => observateur.observe(element));
}

/**
 * Fait defiler un nombre de 0 jusqu'a sa valeur (« 120 élèves », « 98 % »,
 * « 1 200+ », « 4,8/5 », « 2024 ») : seuls les chiffres changent, le reste du
 * texte est garde, et le nombre garde la forme tapee (separateur de milliers
 * ou non, nombre de decimales). A la fin, le texte d'origine est remis tel quel.
 * @param {HTMLElement} element la balise qui contient le nombre
 */
function compter(element) {
  const texte = element.textContent;
  const trouve = texte.match(/\d(?:[\d\s.,]*\d)?/);
  if (!trouve) return;
  const nombre = trouve[0];
  // Une virgule, ou un point suivi de 1 ou 2 chiffres a la fin : ce sont des decimales (« 4,8 », « 4.8 »).
  const fin = nombre.match(/([.,])(\d{1,2})$/);
  const decimales = fin && (fin[1] === ',' || !/[.,]\d{3}[.,]/.test(nombre)) && !/^\d{1,3}\.\d{3}$/.test(nombre)
    ? fin[2].length : 0;
  const virgule = decimales ? fin[1] : '';
  const entier = decimales ? nombre.slice(0, -(decimales + 1)) : nombre;
  // Le separateur de milliers tape (espace, point...), ou aucun : « 2024 » reste « 2024 ».
  const milliers = entier.match(/\D/)?.[0] ?? '';
  const cible = Number(entier.replace(/\D/g, '') + (decimales ? '.' + fin[2] : ''));
  if (!Number.isFinite(cible) || cible === 0) return;

  /**
   * Ecrit une valeur intermediaire dans la meme forme que le nombre tape.
   * @param {number} valeur la valeur a ecrire
   * @returns {string} la valeur, avec ses milliers et ses decimales
   */
  const ecrire = valeur => {
    const [partieEntiere, partieDecimale] = valeur.toFixed(decimales).split('.');
    const groupee = milliers ? partieEntiere.replace(/\B(?=(\d{3})+$)/g, milliers) : partieEntiere;
    return groupee + (decimales ? virgule + partieDecimale : '');
  };

  const debut = performance.now();
  const duree = 1400;
  const etape = maintenant => {
    const avance = Math.min(1, (maintenant - debut) / duree);
    const facile = 1 - Math.pow(1 - avance, 3); // ralentit a la fin
    if (avance < 1) {
      element.textContent = texte.replace(nombre, ecrire(cible * facile));
      requestAnimationFrame(etape);
    } else {
      element.textContent = texte; // la valeur exacte, telle qu'elle a ete tapee
    }
  };
  requestAnimationFrame(etape);
}

/**
 * Le temps a attendre avant qu'un element soit vraiment visible : le plus long
 * delai d'animation (variable CSS --delai) parmi les blocs et sections animes
 * qui l'entourent, plus un petit temps pour que le fondu ait commence.
 * @param {HTMLElement} element l'element qui va s'animer (un nombre des chiffres cles)
 * @returns {number} l'attente en millisecondes (0 si rien autour n'est anime)
 */
function attenteAvantApparition(element) {
  let attente = 0;
  for (let parent = element.closest('.anim'); parent; parent = parent.parentElement?.closest('.anim')) {
    const delai = parseFloat(getComputedStyle(parent).getPropertyValue('--delai')) || 0;
    attente = Math.max(attente, delai + 200);
  }
  return attente;
}

/**
 * Montre une photo en grand, par-dessus la page. On ferme avec le bouton ✕,
 * la touche Echap ou un clic ; le clavier revient alors sur la photo.
 * @param {HTMLImageElement} photo la photo a agrandir
 */
function agrandir(photo) {
  const grande = document.createElement('dialog');
  grande.className = 'photo-agrandie';
  grande.setAttribute('aria-label', photo.alt);
  const fermer = document.createElement('button');
  fermer.type = 'button';
  fermer.className = 'fermer-photo';
  fermer.textContent = '✕';
  fermer.setAttribute('aria-label', 'Fermer');
  const image = document.createElement('img');
  image.src = photo.src;
  image.alt = photo.alt;
  grande.append(fermer, image);
  grande.addEventListener('click', () => grande.close()); // un clic n'importe ou ferme (le bouton aussi)
  grande.addEventListener('close', () => {
    grande.remove();
    photo.focus();
  });
  document.body.append(grande);
  grande.showModal();
  fermer.focus();
}

/**
 * Prepare les blocs « vivants » d'une zone : chiffres qui defilent, fleches du
 * carrousel, photos qui s'agrandissent, plan charge a la demande.
 * @param {ParentNode} zone ou chercher (la page entiere au chargement)
 */
export function activer(zone = document) {
  const moinsDeMouvement = matchMedia('(prefers-reduced-motion: reduce)').matches;

  // Les chiffres cles : ils defilent quand ils arrivent a l'ecran.
  const chiffres = zone.querySelectorAll('.chiffre-nombre');
  if (!moinsDeMouvement && 'IntersectionObserver' in window) {
    const observateur = new IntersectionObserver(entrees => entrees.forEach(entree => {
      if (entree.isIntersecting) {
        // Si le bloc (ou sa section) a une animation d'apparition, on attend son delai :
        // sinon les nombres defileraient alors que le bloc est encore invisible.
        const cible = entree.target;
        setTimeout(() => compter(cible), attenteAvantApparition(cible));
        observateur.unobserve(cible);
      }
    }), { threshold: 0.4 });
    chiffres.forEach(c => observateur.observe(c));
  }

  // Le carrousel : deux fleches qui font defiler d'une photo.
  zone.querySelectorAll('.carrousel').forEach(carrousel => {
    if (carrousel.parentElement.classList.contains('carrousel-cadre')) return; // deja prepare
    // Un cadre autour des photos seules : les fleches se centrent sur elles (pas sur le titre).
    const cadre = document.createElement('div');
    cadre.className = 'carrousel-cadre';
    carrousel.before(cadre);
    cadre.append(carrousel);
    for (const [sens, symbole, nom] of [[-1, '‹', 'Photo précédente'], [1, '›', 'Photo suivante']]) {
      const fleche = document.createElement('button');
      fleche.type = 'button';
      fleche.className = `fleche-carrousel ${sens < 0 ? 'avant' : 'apres'}`;
      fleche.textContent = symbole;
      fleche.setAttribute('aria-label', nom);
      fleche.addEventListener('click', () => {
        const pas = carrousel.firstElementChild?.getBoundingClientRect().width ?? carrousel.clientWidth;
        carrousel.scrollBy({ left: sens * (pas + 16), behavior: moinsDeMouvement ? 'auto' : 'smooth' });
      });
      cadre.append(fleche);
    }
  });

  // Les photos des galeries : un clic (ou Entree / Espace au clavier) les agrandit.
  zone.querySelectorAll('.galerie-photos').forEach(photos => {
    const toutes = [...photos.querySelectorAll('img')];
    toutes.forEach((photo, rang) => {
      // Atteignable au clavier, et annoncee aux lecteurs d'ecran comme un bouton.
      photo.tabIndex = 0;
      photo.setAttribute('role', 'button');
      photo.alt = `Photo ${rang + 1} sur ${toutes.length}`;
      photo.setAttribute('aria-label', `Agrandir la photo ${rang + 1} sur ${toutes.length}`);
      photo.addEventListener('click', () => agrandir(photo));
      photo.addEventListener('keydown', evenement => {
        if (evenement.key === 'Enter' || evenement.key === ' ') {
          evenement.preventDefault(); // Espace ne fait pas defiler la page
          agrandir(photo);
        }
      });
    });
  });

  // Le plan : il ne se charge (chez Google Maps) que si le visiteur le demande.
  zone.querySelectorAll('.plan-charger').forEach(bouton => {
    // Par prudence, seule une adresse Google Maps est chargee (elle vient du serveur, qui la fabrique).
    if (!(bouton.dataset.plan ?? '').startsWith('https://maps.google.com/maps?')) return;
    bouton.addEventListener('click', () => {
      const cadre = document.createElement('iframe');
      cadre.className = 'cadre-plan';
      cadre.title = 'Plan';
      cadre.loading = 'lazy';
      // Seule l'adresse du site part chez Google, pas celle de la page exacte.
      cadre.referrerPolicy = 'strict-origin-when-cross-origin';
      cadre.src = bouton.dataset.plan; // adresse fabriquee par le serveur (maps.google.com + l'adresse)
      bouton.replaceWith(cadre);
    }, { once: true });
  });
}

animer();
activer();
