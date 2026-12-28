-- Connect-Transport (CT): printing the tour labels by hand and the notices of the automatic print.
--   * process "print tour labels" on the CT tour (CT_Tour): all labels of the tour's stops;
--   * process "reprint tour labels" on the sales order (C_Order): the order's labels with their label IDs, or only the one with the label ID
--     given in the parameter (e.g. scanned from a damaged label);
--   * messages: notices of the automatic print (waits for the tour assignment, labels outdated, print failed) and the process errors;
--   * the label report process 585721 (5842680) gets German base texts, English as translation.
-- IDs allocated from the central ID server:
--   AD_MigrationScript 5842700 (file prefix)
--   AD_Process 585722 (CT_Tour_PrintTourLabels), 585723 (C_Order_CT_ReprintTourLabels)
--   AD_Element 585779 (CT_TourLabelNo)
--   AD_Process_Para 543388
--   AD_Table_Process 541723 (CT_Tour), 541724 (C_Order)
--   AD_Message 546142 - 546146
-- The base-language texts are German; en_US and fr_CH are translated.

-- 1. Label report process: German base texts
UPDATE AD_Process SET Name = 'Connect-Transport: Tour-Etikett',
    Description = 'Tour-Etikett von Connect-Transport: ein Etikett 100 x 50 mm pro Stück. Wird von Connect-Transport ohne Vorschau gedruckt; der Drucker ergibt sich aus dem Drucker-Routing dieses Prozesses.',
    Updated = TO_TIMESTAMP('2026-12-28 18:00:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585721
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport: tour label',
    Description = 'Tour label of Connect-Transport: one 100 x 50 mm label per piece. Printed by Connect-Transport without preview; the printer is set by the printer routing of this process.',
    Updated = TO_TIMESTAMP('2026-12-28 18:00:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_ID = 585721
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport : étiquette de tournée',
    Description = 'Étiquette de tournée de Connect-Transport : une étiquette 100 x 50 mm par pièce. Imprimée par Connect-Transport sans aperçu ; l''imprimante est définie par le routage d''impression de ce processus.',
    Updated = TO_TIMESTAMP('2026-12-28 18:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585721
;

-- 2. Process "print tour labels" on the CT tour
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585722 /*From ID Server*/, '3', 'de.metas.connecttransport.label.process.CT_Tour_PrintTourLabels', TO_TIMESTAMP('2026-12-28 18:00:03', 'YYYY-MM-DD HH24:MI:SS'), 100,
        'Druckt alle Tour-Etiketten der Stopps dieser Tour, auch bereits gedruckte (mit denselben Etikett-Nummern).', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Tour-Etiketten drucken', 'Y', 'Java',
        TO_TIMESTAMP('2026-12-28 18:00:03', 'YYYY-MM-DD HH24:MI:SS'), 100, 'CT_Tour_PrintTourLabels')
;

-- 3. Process "reprint tour labels" on the sales order, with the optional label number
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585723 /*From ID Server*/, '3', 'de.metas.connecttransport.label.process.C_Order_CT_ReprintTourLabels', TO_TIMESTAMP('2026-12-28 18:00:04', 'YYYY-MM-DD HH24:MI:SS'), 100,
        'Druckt die Tour-Etiketten des Auftrags mit ihren Etikett-Nummern erneut; mit einer Etikett-Nummer nur dieses eine Etikett.', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Tour-Etiketten erneut drucken', 'Y', 'Java',
        TO_TIMESTAMP('2026-12-28 18:00:04', 'YYYY-MM-DD HH24:MI:SS'), 100, 'C_Order_CT_ReprintTourLabels')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID IN (585722, 585723)
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Print tour labels', Description = 'Prints all tour labels of this tour''s stops, also those printed before (with the same label numbers).', Updated = TO_TIMESTAMP('2026-12-28 18:00:05', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_ID = 585722
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Imprimer les étiquettes de tournée', Description = 'Imprime toutes les étiquettes de tournée des arrêts de cette tournée, aussi celles déjà imprimées (avec les mêmes numéros d''étiquette).', Updated = TO_TIMESTAMP('2026-12-28 18:00:06', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585722
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Reprint tour labels', Description = 'Prints the tour labels of the order again with their label numbers; with a label number only that one label.', Updated = TO_TIMESTAMP('2026-12-28 18:00:07', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_ID = 585723
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Réimprimer les étiquettes de tournée', Description = 'Réimprime les étiquettes de tournée de la commande avec leurs numéros d''étiquette ; avec un numéro d''étiquette, seulement cette étiquette.', Updated = TO_TIMESTAMP('2026-12-28 18:00:08', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585723
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 18:00:09', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Process_ID IN (585722, 585723)
;

-- 4. Parameter CT_TourLabelNo (the label ID printed on the label, e.g. scanned), optional
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585779 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 18:00:10', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 18:00:10', 'YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TourLabelNo', 'Etikett-Nr.', 'Etikett-Nr.',
        'Nummer eines Tour-Etiketts (Barcode auf dem Etikett); leer = alle Etiketten des Auftrags.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585779
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Label no.', PrintName = 'Label no.', Description = 'Number of a tour label (barcode on the label); empty = all labels of the order.', Updated = TO_TIMESTAMP('2026-12-28 18:00:11', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585779;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'N° d''étiquette', PrintName = 'N° d''étiquette', Description = 'Numéro d''une étiquette de tournée (code-barres sur l''étiquette) ; vide = toutes les étiquettes de la commande.', Updated = TO_TIMESTAMP('2026-12-28 18:00:12', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585779;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 18:00:13', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585779;

INSERT INTO AD_Process_Para (AD_Client_ID, AD_Org_ID, AD_Process_Para_ID, AD_Process_ID, AD_Element_ID, AD_Reference_ID, ColumnName, Created, CreatedBy, Description, EntityType, FieldLength, IsActive, IsAutocomplete, IsCentrallyMaintained, IsEncrypted, IsMandatory, IsRange, Name, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 543388 /*From ID Server*/, 585723, 585779, 10, 'CT_TourLabelNo', TO_TIMESTAMP('2026-12-28 18:00:14', 'YYYY-MM-DD HH24:MI:SS'), 100,
        'Nummer eines Tour-Etiketts (Barcode auf dem Etikett); leer = alle Etiketten des Auftrags.', 'de.metas.connecttransport', 30, 'Y', 'N', 'Y', 'N', 'N', 'N', 'Etikett-Nr.', 10, TO_TIMESTAMP('2026-12-28 18:00:14', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Process_Para_Trl (AD_Language, AD_Process_Para_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_Para_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process_Para t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_Para_ID = 543388
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Para_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_Para_ID = t.AD_Process_Para_ID)
;
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585779);

-- 5. The processes on their windows (tables CT_Tour and C_Order; the preconditions limit them to records with tour labels / CT stops)
INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541723 /*From ID Server*/, 585722, t.AD_Table_ID, TO_TIMESTAMP('2026-12-28 18:00:15', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-28 18:00:15', 'YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'CT_Tour'
;
INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541724 /*From ID Server*/, 585723, t.AD_Table_ID, TO_TIMESTAMP('2026-12-28 18:00:16', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-28 18:00:16', 'YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'C_Order'
;

-- 6. Messages ({n} = parameters)
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546142 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 18:00:17', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y',
        'Kommissionierung von Auftrag {0} gestartet, bevor Connect-Transport die Tour zugeordnet hat. Die Tour-Etiketten werden gedruckt, sobald die Zuordnung eintrifft.', 'I', NULL, TO_TIMESTAMP('2026-12-28 18:00:17', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.TourLabelsWaitForTourAssignment'),
       (0, 0, 546143 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 18:00:18', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y',
        'Die Tour-Etiketten von Auftrag {0} sind veraltet: Connect-Transport hat den Stopp verschoben, jetzt Tour {1}, Stopp {2}. Bitte die Etiketten erneut drucken.', 'I', NULL, TO_TIMESTAMP('2026-12-28 18:00:18', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.TourLabelsOutdated'),
       (0, 0, 546144 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 18:00:19', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y',
        'Die Tour-Etiketten von Auftrag {0} wurden nicht gedruckt: {1}', 'E', 'CT_TOUR_LABEL_PRINT_FAILED', TO_TIMESTAMP('2026-12-28 18:00:19', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.TourLabelPrintFailed'),
       (0, 0, 546145 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 18:00:20', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y',
        'Das Tour-Etikett {0} gehört nicht zu diesem Auftrag.', 'E', 'CT_TOUR_LABEL_NOT_OF_ORDER', TO_TIMESTAMP('2026-12-28 18:00:20', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.TourLabelNotOfOrder'),
       (0, 0, 546146 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 18:00:21', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y',
        'Keine Tour-Etiketten: Connect-Transport hat noch keine Tour zugeordnet, oder es wurden noch keine Etiketten gedruckt.', 'E', 'CT_NO_TOUR_LABELS', TO_TIMESTAMP('2026-12-28 18:00:21', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.NoTourLabels')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID IN (546142, 546143, 546144, 546145, 546146)
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Picking of order {0} started before Connect-Transport assigned the tour. The tour labels print as soon as the assignment arrives.', Updated = TO_TIMESTAMP('2026-12-28 18:00:22', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546142;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The tour labels of order {0} are outdated: Connect-Transport moved the stop, now tour {1}, stop {2}. Please reprint the labels.', Updated = TO_TIMESTAMP('2026-12-28 18:00:23', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546143;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The tour labels of order {0} were not printed: {1}', Updated = TO_TIMESTAMP('2026-12-28 18:00:24', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546144;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The tour label {0} does not belong to this order.', Updated = TO_TIMESTAMP('2026-12-28 18:00:25', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546145;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'No tour labels: Connect-Transport has not assigned a tour yet, or no labels were printed yet.', Updated = TO_TIMESTAMP('2026-12-28 18:00:26', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546146;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Préparation de la commande {0} commencée avant que Connect-Transport n''''ait affecté la tournée. Les étiquettes de tournée s''''impriment dès que l''''affectation arrive.', Updated = TO_TIMESTAMP('2026-12-28 18:00:27', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546142;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Les étiquettes de tournée de la commande {0} sont obsolètes : Connect-Transport a déplacé l''''arrêt, maintenant tournée {1}, arrêt {2}. Veuillez réimprimer les étiquettes.', Updated = TO_TIMESTAMP('2026-12-28 18:00:28', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546143;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Les étiquettes de tournée de la commande {0} n''''ont pas été imprimées : {1}', Updated = TO_TIMESTAMP('2026-12-28 18:00:29', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546144;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L''''étiquette de tournée {0} n''''appartient pas à cette commande.', Updated = TO_TIMESTAMP('2026-12-28 18:00:30', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546145;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Pas d''étiquettes de tournée : Connect-Transport n''a pas encore affecté de tournée, ou aucune étiquette n''a encore été imprimée.', Updated = TO_TIMESTAMP('2026-12-28 18:00:31', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546146;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 18:00:32', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID IN (546142, 546143, 546144, 546145, 546146)
;
