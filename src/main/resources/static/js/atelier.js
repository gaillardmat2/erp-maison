/*
  L'Atelier IA (gabarits atelier/liste.html et atelier/conversation.html).
  JavaScript moderne, sans aucune bibliotheque.

  Sur la page d'accueil de l'Atelier : les boutons « idee » remplissent le champ
  « Que voulez-vous suivre ? ».

  Sur la page d'une conversation :
    - le formulaire envoie le message en JSON a /atelier/{id}/messages, et
      attend la reponse de Claude (souvent 10 a 40 secondes : il construit l'app) ;
    - la reponse contient toutes les bulles et le numero de l'app : on redessine
      la conversation et on recharge l'aperçu (la vraie page de l'app, dans un cadre) ;
    - Entree envoie, Maj+Entree passe a la ligne ;
    - les boutons « idee » envoient une demande toute faite ;
    - sur telephone, deux onglets : Conversation / Apercu.
*/

// ------------------------------------------------------------ accueil

/* Les idees de l'accueil : un clic remplit le champ de la demande. */
const demande = document.getElementById('demande');
document.querySelectorAll('[data-idee]').forEach(bouton => {
  bouton.addEventListener('click', () => {
    if (!demande || demande.disabled) return;
    demande.value = bouton.dataset.idee;
    demande.focus();
  });
});

// ------------------------------------------------------------ conversation

const atelier = document.getElementById('atelier');
if (atelier) demarrer(atelier);

/**
 * Branche tout le comportement de la page d'une conversation.
 * @param {HTMLElement} racine le bloc #atelier, qui porte les data-* (numero, jeton CSRF...)
 */
function demarrer(racine) {
  const bulles = document.getElementById('atelier-bulles');
  const formulaire = document.getElementById('atelier-formulaire');
  const texte = document.getElementById('atelier-texte');
  const cadre = document.getElementById('atelier-cadre');
  const attente = document.getElementById('atelier-attente');
  const ouvrir = document.getElementById('atelier-ouvrir');
  const publier = document.getElementById('atelier-publier');
  const ongletApercu = document.querySelector('[data-montrer="apercu"]');
  const adresse = `/atelier/${racine.dataset.conversation}/messages`;
  let occupe = false;

  /**
   * Ajoute une bulle a la conversation.
   * @param {string} auteur « moi », « claude », « action », « erreur » ou « attente »
   * @param {string} contenu le texte de la bulle
   * @returns {HTMLLIElement} la bulle ajoutee
   */
  function bulle(auteur, contenu) {
    const li = document.createElement('li');
    li.className = `bulle bulle-${auteur}`;
    li.textContent = contenu; // textContent : le texte n'est jamais interprete comme du HTML
    bulles.append(li);
    li.scrollIntoView({ block: 'end', behavior: 'smooth' });
    return li;
  }

  /**
   * Redessine la page avec l'etat renvoye par le serveur.
   * @param {{bulles: Array<{auteur: string, texte: string}>, appId: ?number, terminee: boolean}} etat
   */
  function afficher(etat) {
    bulles.replaceChildren();
    etat.bulles.forEach(b => bulle(b.auteur, b.texte));
    if (etat.appId) {
      const page = `/studio/apps/${etat.appId}`;
      // Le parametre « t » change a chaque fois : le cadre recharge vraiment la page.
      cadre.src = `${page}?t=${Date.now()}`;
      cadre.hidden = false;
      attente.hidden = true;
      ouvrir.href = page;
      ouvrir.hidden = false;
      if (publier) publier.hidden = etat.terminee;
      // Sur telephone, on signale qu'il y a du nouveau dans l'onglet Apercu.
      if (racine.dataset.montre !== 'apercu') ongletApercu?.classList.add('nouveau');
    }
    if (etat.terminee) {
      // App publiee : on ne peut plus ecrire ; la page rechargee affichera les liens vers l'app.
      formulaire?.querySelectorAll('textarea, button').forEach(element => { element.disabled = true; });
    }
  }

  /**
   * Envoie un message a Claude et attend sa reponse.
   * @param {string} message ce que la personne a ecrit
   */
  async function envoyer(message) {
    if (occupe || !message.trim()) return;
    occupe = true;
    formulaire?.classList.add('occupe');
    bulle('moi', message);
    const patience = bulle('attente', 'Claude construit votre app…');
    try {
      const reponse = await fetch(adresse, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'application/json',
          [racine.dataset.csrfEntete]: racine.dataset.csrf
        },
        body: JSON.stringify({ texte: message }),
        // Garde-fou : le serveur s'arrete de lui-meme vers 2 min 30 ; au-dela de 3 min 20, quelque chose est bloque.
        signal: AbortSignal.timeout(200000)
      });
      const type = reponse.headers.get('Content-Type') ?? '';
      // Session expiree : le navigateur a suivi la redirection vers la connexion (page HTML).
      if (reponse.redirected || !type.includes('json')) {
        throw new Error('Votre session a expiré : rechargez la page pour vous reconnecter.');
      }
      const donnees = await reponse.json();
      if (!reponse.ok) throw new Error(donnees.message ?? 'Claude n\'a pas pu répondre.');
      afficher(donnees);
      if (texte) texte.value = '';
    } catch (erreur) {
      patience.remove();
      // Le serveur a peut-etre deja garde le message et fait une partie du travail :
      // on relit la conversation pour le montrer (et recharger l'apercu).
      const garde = await relire();
      const derniere = garde?.bulles.filter(b => b.auteur === 'moi').at(-1)?.texte ?? '';
      // Le message n'est remis dans le champ que s'il n'a PAS ete garde (sinon il serait envoye deux fois).
      if (texte && !texte.value && !derniere.endsWith(message.trim())) texte.value = message;
      let explication = erreur.message;
      if (erreur.name === 'TimeoutError') explication = 'Claude met trop de temps : rechargez la page dans un instant.';
      else if (erreur instanceof TypeError) explication = 'Pas de connexion : réessayez dans un instant.';
      bulle('erreur', explication);
    } finally {
      occupe = false;
      formulaire?.classList.remove('occupe');
      texte?.focus();
    }
  }

  /**
   * Relit l'etat de la conversation sur le serveur et redessine la page.
   * @returns {Promise<?object>} l'etat relu, ou null si la lecture a echoue
   */
  async function relire() {
    try {
      const reponse = await fetch(`/atelier/${racine.dataset.conversation}/etat`, { headers: { Accept: 'application/json' } });
      if (!reponse.ok || reponse.redirected) return null;
      const etat = await reponse.json();
      afficher(etat);
      return etat;
    } catch {
      return null;
    }
  }

  formulaire?.addEventListener('submit', (evenement) => {
    evenement.preventDefault();
    const message = texte.value;
    texte.value = '';
    envoyer(message);
  });

  // Entree envoie ; Maj+Entree passe a la ligne (comme dans une messagerie).
  texte?.addEventListener('keydown', (evenement) => {
    if (evenement.key === 'Enter' && !evenement.shiftKey && !evenement.isComposing) {
      evenement.preventDefault();
      formulaire.requestSubmit();
    }
  });

  // Les demandes toutes faites.
  racine.querySelectorAll('[data-envoyer]').forEach(bouton => {
    bouton.addEventListener('click', () => {
      if (!texte?.disabled) envoyer(bouton.dataset.envoyer);
    });
  });

  // Sur telephone : les onglets Conversation / Apercu.
  document.querySelectorAll('[data-montrer]').forEach(onglet => {
    onglet.addEventListener('click', () => {
      racine.dataset.montre = onglet.dataset.montrer;
      document.querySelectorAll('[data-montrer]').forEach(o => o.classList.toggle('actif', o === onglet));
      onglet.classList.remove('nouveau');
    });
  });

  // Le premier message (venu de la page d'accueil de l'Atelier) part tout de suite.
  if (racine.dataset.aEnvoyer) envoyer(racine.dataset.aEnvoyer);
  bulles.lastElementChild?.scrollIntoView({ block: 'end' });
}
