/*
  Ce que partagent les vues d'une app du Studio dessinees dans le navigateur
  (tableur, calendrier, cartes) : la zone de la page, les echanges avec le
  serveur en JSON, et les petits messages. Module JavaScript moderne, sans
  bibliotheque : chaque vue l'importe avec « import ... from './studio-commun.js' ».
*/

/** La zone ou la vue se dessine (gabarit studio/vue.html), avec ses reglages en data-*. */
export const racine = document.getElementById('vue');

/** Le debut des adresses de l'app (« /studio/apps/12 »). */
export const base = `/studio/apps/${racine.dataset.app}`;

const jeton = { entete: racine.dataset.csrfEntete, valeur: racine.dataset.csrf };
const annonce = document.getElementById('vue-annonce');

/** La case de recherche et le compteur de fiches, au-dessus de la vue. */
export const filtre = document.getElementById('vue-filtre');
export const compteur = document.getElementById('vue-compteur');

/**
 * Appelle le serveur en JSON, avec le jeton de securite (CSRF) pour les envois.
 * @param {string} chemin  la fin de l'adresse (« donnees », « cases »)
 * @param {object} [corps] ce qu'il faut envoyer (POST), ou rien (GET)
 * @returns {Promise<{ok: boolean, statut: number, donnees: any}>} la reponse lue
 */
export async function appeler(chemin, corps) {
  const options = { headers: { Accept: 'application/json' } };
  if (corps !== undefined) {
    options.method = 'POST';
    options.headers['Content-Type'] = 'application/json';
    options.headers[jeton.entete] = jeton.valeur;
    options.body = JSON.stringify(corps);
  }
  let reponse;
  try {
    reponse = await fetch(`${base}/${chemin}`, options);
  } catch {
    return { ok: false, statut: 0, donnees: { message: 'Pas de connexion : réessayez dans un instant.' } };
  }
  // Session expiree : le navigateur suit la redirection vers la page de connexion
  // et recoit du HTML (code 200). Ce n'est pas une reussite : on le dit clairement.
  const enJson = (reponse.headers.get('Content-Type') ?? '').includes('json');
  if (reponse.redirected || (!enJson && reponse.status !== 204)) {
    return { ok: false, statut: 401,
      donnees: { message: 'Votre session a expiré : rechargez la page pour vous reconnecter.' } };
  }
  const texte = await reponse.text();
  let donnees = null;
  try {
    donnees = texte ? JSON.parse(texte) : null;
  } catch {
    donnees = { message: 'Réponse inattendue du serveur.' };
  }
  return { ok: reponse.ok, statut: reponse.status, donnees };
}

/**
 * Affiche un court message pour tout le monde, lecteurs d'ecran compris.
 * @param {string} message  le message
 * @param {boolean} [erreur] true pour un message d'erreur (en rouge)
 */
export function dire(message, erreur = false) {
  annonce.textContent = message;
  annonce.classList.toggle('vue-annonce-erreur', erreur);
}

/**
 * Charge les fiches de l'app : colonnes, lignes, et le droit de modifier.
 * @returns {Promise<?{colonnes: Array, lignes: Array, peutModifier: boolean}>} les donnees, ou null en cas d'echec
 */
export async function charger() {
  const reponse = await appeler('donnees');
  if (!reponse.ok) {
    dire(reponse.donnees?.message ?? 'Les fiches n\'ont pas pu être chargées.', true);
    return null;
  }
  return reponse.donnees;
}

/**
 * Dit si une ligne contient le texte cherche (dans n'importe quelle case).
 * @param {{cases: object}} ligne   la ligne
 * @param {string}          cherche le texte cherche, en minuscules
 * @returns {boolean} true si une case le contient
 */
export function contient(ligne, cherche) {
  return !cherche || Object.values(ligne.cases).some(c => c.texte.toLowerCase().includes(cherche));
}

/**
 * Cree un element HTML avec une classe et un texte (le texte est toujours
 * ecrit comme du texte, jamais comme du HTML : rien de tape ne peut s'executer).
 * @param {string} balise  la balise (« div »)
 * @param {string} [classe] sa classe
 * @param {string} [texte]  son texte
 * @returns {HTMLElement} l'element
 */
export function element(balise, classe, texte) {
  const el = document.createElement(balise);
  if (classe) el.className = classe;
  if (texte !== undefined) el.textContent = texte;
  return el;
}
