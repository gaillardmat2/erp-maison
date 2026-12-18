/*
  Le petit script du site public (public/page.html) : il joue les animations
  d'apparition. Chaque bloc ou section anime (classe « anim ») est cache par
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

animer();
