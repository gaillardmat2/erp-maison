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
 * « 1 200+ ») : seuls les chiffres comptent, le reste du texte est garde.
 * @param {HTMLElement} element la balise qui contient le nombre
 */
function compter(element) {
  const texte = element.textContent;
  const trouve = texte.match(/\d[\d\s.]*/);
  if (!trouve) return;
  const cible = Number(trouve[0].replace(/[\s.]/g, ''));
  if (!Number.isFinite(cible) || cible === 0) return;
  const debut = performance.now();
  const duree = 1400;
  const format = new Intl.NumberFormat('fr-BE');
  const etape = maintenant => {
    const avance = Math.min(1, (maintenant - debut) / duree);
    const facile = 1 - Math.pow(1 - avance, 3); // ralentit a la fin
    element.textContent = texte.replace(trouve[0], format.format(Math.round(cible * facile)) + (/\s$/.test(trouve[0]) ? ' ' : ''));
    if (avance < 1) requestAnimationFrame(etape);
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
    if (carrousel.parentElement.querySelector('.fleche-carrousel')) return;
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
      carrousel.parentElement.append(fleche);
    }
  });

  // Les photos des galeries : un clic les agrandit (Echap ou un clic pour fermer).
  zone.querySelectorAll('.galerie-photos img').forEach(photo => {
    photo.addEventListener('click', () => {
      const grande = document.createElement('dialog');
      grande.className = 'photo-agrandie';
      const image = document.createElement('img');
      image.src = photo.src;
      image.alt = photo.alt;
      grande.append(image);
      grande.addEventListener('click', () => grande.close());
      grande.addEventListener('close', () => grande.remove());
      document.body.append(grande);
      grande.showModal();
    });
  });

  // Le plan : il ne se charge (chez Google Maps) que si le visiteur le demande.
  zone.querySelectorAll('.plan-charger').forEach(bouton => {
    bouton.addEventListener('click', () => {
      const cadre = document.createElement('iframe');
      cadre.className = 'cadre-plan';
      cadre.title = 'Plan';
      cadre.loading = 'lazy';
      cadre.referrerPolicy = 'no-referrer-when-downgrade';
      cadre.src = bouton.dataset.plan; // adresse fabriquee par le serveur (maps.google.com + l'adresse)
      bouton.replaceWith(cadre);
    }, { once: true });
  });
}

animer();
activer();
