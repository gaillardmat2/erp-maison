-- Etape 9 : l'editeur visuel du site (glisser-deposer, sections, styles, themes).
--
-- 1. La mise en page d'une page (sections, colonnes ou placement libre, blocs et
--    leurs reglages de style) prend plus de place que l'ancienne liste de blocs.
--    « set data type » est compris par PostgreSQL comme par H2 (les tests).
alter table site_page alter column blocs set data type varchar(200000);

-- 2. Le theme du site : couleurs, polices, arrondi des coins, style des boutons,
--    en JSON (verifie par StylesSite). Vide : le theme de depart, a partir de la
--    couleur du site.
alter table site add column theme varchar(2000);
