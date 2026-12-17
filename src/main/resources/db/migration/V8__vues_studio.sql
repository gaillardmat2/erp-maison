-- Etape 8 : chaque app du Studio a une vue principale, adaptee a son usage.
--   GRILLE     : un tableur, chaque case se modifie sur place (materiel, cotisations) ;
--   CALENDRIER : un calendrier du mois, d'apres le premier champ date (agenda, stages) ;
--   CARTES     : une carte par fiche, avec boutons appeler / e-mail / WhatsApp (contacts) ;
--   LISTE      : la liste avec recherche, comme avant.
-- Les apps deja creees s'ouvrent desormais en tableur.
alter table studio_app add column vue varchar(12) not null default 'GRILLE';
