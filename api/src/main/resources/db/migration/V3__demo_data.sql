-- Jeu de démonstration.
--
-- Efface les données saisies pendant les essais et installe un contenu
-- présentable : plusieurs clients, six mois d'activité, des factures payées,
-- des impayés en retard, un brouillon et une annulation.
--
-- Les dates sont calculées à partir de CURRENT_DATE et non figées : sans cela
-- la démonstration vieillirait, l'histogramme se viderait mois après mois et les
-- retards deviendraient absurdes au bout d'un an.
--
-- Les comptes de app_user sont conservés : ce sont eux qui permettent de se
-- connecter.

TRUNCATE invoice_line, invoice, client, invoice_sequence RESTART IDENTITY CASCADE;

INSERT INTO client (name, email, siret, address_line, postal_code, city) VALUES
    ('Boulangerie Martin',          'contact@boulangerie-martin.fr', '81234567800017', '12 rue des Lilas',        '94000', 'Créteil'),
    ('Garage Dupont',               'accueil@garage-dupont.fr',      '52398471200025', '5 avenue de la Gare',     '69003', 'Lyon'),
    ('Cabinet Lefèvre & Associés',  'compta@lefevre-associes.fr',    '43987612300031', '28 boulevard Haussmann',  '75009', 'Paris'),
    ('Menuiserie Rousseau',         'devis@menuiserie-rousseau.fr',  '73456129800048', '9 chemin des Vignes',     '33000', 'Bordeaux'),
    ('Studio graphique Nova',       'hello@studio-nova.fr',          '90123456700052', '3 quai de la Fosse',      '44000', 'Nantes');

-- Le compteur est repositionné sur le nombre de factures insérées, sinon la
-- prochaine facture créée dans l'interface reprendrait au numéro 1.
INSERT INTO invoice_sequence (year, last_value)
VALUES (EXTRACT(YEAR FROM CURRENT_DATE)::int, 11);

/*
 * Chaque facture porte ses totaux figés, comme le fait l'application : ils sont
 * calculés une fois à l'émission et non recalculés à la lecture.
 * La TVA est arrondie par taux, ce qui n'a d'incidence ici que sur FA-…-0007,
 * seule facture à mélanger 20 % et 5,5 %.
 */
INSERT INTO invoice (number, client_id, status, issue_date, due_date,
                     total_excl_vat_cents, total_vat_cents, total_incl_vat_cents, paid_at)
SELECT
    'FA-' || EXTRACT(YEAR FROM CURRENT_DATE)::int || '-' || lpad(n::text, 4, '0'),
    c.id, v.status,
    CURRENT_DATE + v.issue_offset,
    CURRENT_DATE + v.due_offset,
    v.ht, v.tva, v.ttc,
    CASE WHEN v.status = 'PAID' THEN (CURRENT_DATE + v.due_offset)::timestamptz END
FROM (VALUES
    ( 1, 'Boulangerie Martin',         'PAID',      -165, -135, 240000,  48000, 288000),
    ( 2, 'Garage Dupont',              'PAID',      -150, -120,  45000,   9000,  54000),
    ( 3, 'Cabinet Lefèvre & Associés', 'PAID',      -134, -104, 210000,  42000, 252000),
    ( 4, 'Menuiserie Rousseau',        'PAID',      -113,  -83, 440000,  88000, 528000),
    ( 5, 'Boulangerie Martin',         'PAID',       -97,  -67,  45000,   9000,  54000),
    -- Trois impayés échus : c'est ce qui alimente le panneau « à relancer ».
    ( 6, 'Studio graphique Nova',      'SENT',       -78,  -48, 300000,  60000, 360000),
    ( 7, 'Garage Dupont',              'SENT',       -58,  -28, 185000,  33375, 218375),
    ( 8, 'Cabinet Lefèvre & Associés', 'SENT',       -44,  -14, 360000,  72000, 432000),
    -- Envoyée mais pas encore échue.
    ( 9, 'Menuiserie Rousseau',        'SENT',       -22,    8, 330000,  66000, 396000),
    (10, 'Boulangerie Martin',         'DRAFT',       -7,   23,  45000,   9000,  54000),
    (11, 'Studio graphique Nova',      'CANCELLED',  -26,    4, 120000,  24000, 144000)
) AS v(n, client_name, status, issue_offset, due_offset, ht, tva, ttc)
JOIN client c ON c.name = v.client_name;

INSERT INTO invoice_line (invoice_id, line_order, description, quantity, unit_price_cents, vat_rate_bp)
SELECT i.id, v.line_order, v.description, v.quantity, v.unit_price, v.vat
FROM (VALUES
    ( 1, 1, 'Refonte du site vitrine',              1.000, 240000, 2000),
    ( 2, 1, 'Maintenance mensuelle',                1.000,  45000, 2000),
    ( 3, 1, 'Audit technique (3 jours)',            3.000,  70000, 2000),
    ( 4, 1, 'Développement du catalogue en ligne',  8.000,  55000, 2000),
    ( 5, 1, 'Maintenance mensuelle',                1.000,  45000, 2000),
    ( 6, 1, 'Intégration des maquettes',            5.000,  60000, 2000),
    -- Deux taux sur la même facture : prestation à 20 %, supports à 5,5 %.
    ( 7, 1, 'Formation des utilisateurs',           2.000,  80000, 2000),
    ( 7, 2, 'Supports de cours imprimés',          10.000,   2500,  550),
    ( 8, 1, 'Conseil stratégique (4 jours)',        4.000,  90000, 2000),
    ( 9, 1, 'Développement du module devis',        6.000,  55000, 2000),
    (10, 1, 'Maintenance mensuelle',                1.000,  45000, 2000),
    (11, 1, 'Prestation annulée avant démarrage',   1.000, 120000, 2000)
) AS v(n, line_order, description, quantity, unit_price, vat)
JOIN invoice i
  ON i.number = 'FA-' || EXTRACT(YEAR FROM CURRENT_DATE)::int || '-' || lpad(v.n::text, 4, '0');
