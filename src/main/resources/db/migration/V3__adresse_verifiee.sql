-- Etape 3 : savoir si l'adresse e-mail d'un compte a ete prouvee.
--
-- La connexion unique dit aux apps (Presences) « cette personne est bien
-- lina@club.be ». Presences ouvre alors la session du moniteur qui a cette
-- adresse. Il ne faut donc l'affirmer que si la personne a montre qu'elle
-- recoit les e-mails de cette adresse : en suivant un lien PARTI PAR E-MAIL.
--
-- Un lien d'invitation affiche a l'administrateur (quand l'envoi d'e-mails
-- n'est pas configure) ne prouve rien : l'administrateur pourrait l'ouvrir
-- lui-meme avec l'adresse de quelqu'un d'autre.

-- true quand la personne a suivi un lien recu par e-mail (ou pour le
-- super-administrateur, dont l'adresse est donnee par l'exploitant).
alter table utilisateur add column email_verifie boolean not null default false;

-- true quand le lien est reellement parti par e-mail.
alter table jeton_compte add column par_email boolean not null default false;

-- Le super-administrateur existant : son adresse vient de ERP_ADMIN_EMAIL.
update utilisateur set email_verifie = true where super_admin = true;
