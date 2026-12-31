INSERT INTO gestion.contrat (numero, assure, type, formule, statut)
SELECT * FROM (VALUES
    ('CTR-1001', 'Camille Martin', 'HABITATION', 'Confort', 'ACTIF'),
    ('CTR-1002', 'Camille Martin', 'AUTO', 'Tous risques', 'ACTIF'),
    ('CTR-1003', 'Samir Benali', 'AUTO', 'Tiers', 'ACTIF'),
    ('CTR-1004', 'Jeanne Leroy', 'HABITATION', 'Essentiel', 'RESILIE')
) AS d (numero, assure, type, formule, statut)
WHERE NOT EXISTS (SELECT 1 FROM gestion.contrat);

INSERT INTO gestion.sinistre (numero, numero_contrat, nature, date_sinistre, montant_estime, statut, description)
SELECT * FROM (VALUES
    ('SIN-2001', 'CTR-1001', 'Dégât des eaux', DATE '2026-12-12', 2400.00, 'EN_ATTENTE_PIECES', 'Fuite sous l''évier de la cuisine. Factures du mobilier non reçues.'),
    ('SIN-2002', 'CTR-1002', 'Vol du véhicule', DATE '2026-12-20', 14500.00, 'EN_COURS', 'Véhicule volé, clés laissées sur le contact. Dépôt de plainte reçu.'),
    ('SIN-2003', 'CTR-1003', 'Collision', DATE '2026-11-30', 6200.00, 'EXPERTISE', 'Choc arrière sur parking. Expert à missionner sur place.')
) AS d (numero, numero_contrat, nature, date_sinistre, montant_estime, statut, description)
WHERE NOT EXISTS (SELECT 1 FROM gestion.sinistre);
