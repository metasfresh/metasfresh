-- Connect-Transport (CT): processes of the return pickup on M_ReturnPickup (window "Rückholung") and their messages.
-- * "Ware erhalten" (M_ReturnPickup_GoodsReceived): creates and completes the customer return into the quality-return warehouse
-- * "Stornieren" (M_ReturnPickup_Cancel): cancels the pickup; a sent one leaves the next file of its run
-- ShowHelp = Y: the dialog with the Description is the confirmation. Base-language texts are German; de_CH writes ss for ß; en_US and fr_CH are translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842600 (file prefix)
--   AD_Process 585719, 585720
--   AD_Table_Process 541721, 541722
--   AD_Message 546137, 546138, 546139, 546140

-- M_ReturnPickup_GoodsReceived
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
SELECT 0, 0, 585719 /*From ID Server*/, '3', 'de.metas.connecttransport.pickup.process.M_ReturnPickup_GoodsReceived', TO_TIMESTAMP('2026-12-28 16:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'Die abgeholte Ware ist im Lager angekommen: eine Kundenrücklieferung wird erstellt und ins Lager für Qualitätsretouren gebucht.', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Ware erhalten', 'Y', 'Java', TO_TIMESTAMP('2026-12-28 16:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'M_ReturnPickup_GoodsReceived'
WHERE NOT EXISTS (SELECT 1 FROM AD_Process WHERE AD_Process_ID = 585719)
;
INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Process_ID = 585719
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 16:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Process_ID = 585719
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Ware erhalten', Description = 'Die abgeholte Ware ist im Lager angekommen: eine Kundenrücklieferung wird erstellt und ins Lager für Qualitätsretouren gebucht.', Updated = TO_TIMESTAMP('2026-12-28 16:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Process_ID = 585719
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Goods received', Description = 'The picked-up goods have arrived at the warehouse: a customer return is created and booked into the quality-return warehouse.', Updated = TO_TIMESTAMP('2026-12-28 16:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Process_ID = 585719
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Marchandise reçue', Description = 'La marchandise enlevée est arrivée à l’entrepôt : un retour client est créé et comptabilisé dans l’entrepôt des retours qualité.', Updated = TO_TIMESTAMP('2026-12-28 16:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585719
;
INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541721 /*From ID Server*/, 585719, t.AD_Table_ID, TO_TIMESTAMP('2026-12-28 16:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-28 16:00:01','YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'M_ReturnPickup'
  AND NOT EXISTS (SELECT 1 FROM AD_Table_Process WHERE AD_Table_Process_ID = 541721)
;

-- M_ReturnPickup_Cancel
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
SELECT 0, 0, 585720 /*From ID Server*/, '3', 'de.metas.connecttransport.pickup.process.M_ReturnPickup_Cancel', TO_TIMESTAMP('2026-12-28 16:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'Rückholung stornieren? Ist sie an Connect-Transport übermittelt, lässt die nächste Datei ihres Laufs sie weg.', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Stornieren', 'Y', 'Java', TO_TIMESTAMP('2026-12-28 16:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'M_ReturnPickup_Cancel'
WHERE NOT EXISTS (SELECT 1 FROM AD_Process WHERE AD_Process_ID = 585720)
;
INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Process_ID = 585720
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 16:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Process_ID = 585720
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Stornieren', Description = 'Rückholung stornieren? Ist sie an Connect-Transport übermittelt, lässt die nächste Datei ihres Laufs sie weg.', Updated = TO_TIMESTAMP('2026-12-28 16:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Process_ID = 585720
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Cancel pickup', Description = 'Cancel the return pickup? If it was sent to Connect-Transport, the next file of its run leaves it out.', Updated = TO_TIMESTAMP('2026-12-28 16:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Process_ID = 585720
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Annuler l’enlèvement', Description = 'Annuler l’enlèvement retour ? S’il a été transmis à Connect-Transport, le prochain fichier de sa course ne le contient plus.', Updated = TO_TIMESTAMP('2026-12-28 16:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585720
;
INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541722 /*From ID Server*/, 585720, t.AD_Table_ID, TO_TIMESTAMP('2026-12-28 16:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-28 16:00:06','YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'M_ReturnPickup'
  AND NOT EXISTS (SELECT 1 FROM AD_Table_Process WHERE AD_Table_Process_ID = 541722)
;

-- de.metas.connecttransport.ReturnPickupNotReceivable
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546137 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 16:00:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', '„Ware erhalten“ ist nur für eine abgeholte Rückholung möglich, oder für eine endgültig übermittelte, deren Liefertag vorbei ist.', 'E', 'CT_RETURN_PICKUP_NOT_RECEIVABLE', TO_TIMESTAMP('2026-12-28 16:00:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupNotReceivable'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546137)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546137
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 16:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546137
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = '„Ware erhalten“ ist nur für eine abgeholte Rückholung möglich, oder für eine endgültig übermittelte, deren Liefertag vorbei ist.', Updated = TO_TIMESTAMP('2026-12-28 16:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546137
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Goods received is only possible for a picked-up return pickup, or for a finally sent one whose delivery date has passed.', Updated = TO_TIMESTAMP('2026-12-28 16:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546137
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Marchandise reçue n’est possible que pour un enlèvement retour enlevé, ou pour un enlèvement transmis définitivement dont la date de livraison est passée.', Updated = TO_TIMESTAMP('2026-12-28 16:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546137
;

-- de.metas.connecttransport.ReturnPickupNoReturnWarehouse
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546138 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 16:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Es gibt kein Lager für Qualitätsretouren: die Kundenrücklieferung kann nicht erstellt werden.', 'E', 'CT_RETURN_PICKUP_NO_RETURN_WAREHOUSE', TO_TIMESTAMP('2026-12-28 16:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupNoReturnWarehouse'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546138)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546138
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 16:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546138
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Es gibt kein Lager für Qualitätsretouren: die Kundenrücklieferung kann nicht erstellt werden.', Updated = TO_TIMESTAMP('2026-12-28 16:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546138
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'There is no quality-return warehouse: the customer return cannot be created.', Updated = TO_TIMESTAMP('2026-12-28 16:00:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546138
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Il n’y a pas d’entrepôt de retours qualité : le retour client ne peut pas être créé.', Updated = TO_TIMESTAMP('2026-12-28 16:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546138
;

-- de.metas.connecttransport.ReturnPickupFinallySent
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546139 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 16:00:21','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Die Rückholung ist endgültig an Connect-Transport übermittelt. Stornieren ist erst nach ihrem Liefertag möglich, wenn kein Ergebnis kam.', 'E', 'CT_RETURN_PICKUP_FINALLY_SENT', TO_TIMESTAMP('2026-12-28 16:00:21','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupFinallySent'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546139)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546139
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 16:00:22','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546139
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Die Rückholung ist endgültig an Connect-Transport übermittelt. Stornieren ist erst nach ihrem Liefertag möglich, wenn kein Ergebnis kam.', Updated = TO_TIMESTAMP('2026-12-28 16:00:23','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546139
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The return pickup was finally sent to Connect-Transport: it can be cancelled only after its delivery date, if no result came.', Updated = TO_TIMESTAMP('2026-12-28 16:00:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546139
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L’enlèvement retour a été transmis définitivement à Connect-Transport : il ne peut être annulé qu’après sa date de livraison, si aucun résultat n’est arrivé.', Updated = TO_TIMESTAMP('2026-12-28 16:00:25','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546139
;

-- de.metas.connecttransport.ReturnPickupNotCancellable
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546140 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 16:00:26','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Die Rückholung kann nicht storniert werden: sie ist abgeholt, erhalten oder bereits storniert, oder ein Versand hat sie eben geändert (bitte erneut versuchen).', 'E', 'CT_RETURN_PICKUP_NOT_CANCELLABLE', TO_TIMESTAMP('2026-12-28 16:00:26','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupNotCancellable'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546140)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546140
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 16:00:27','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546140
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Die Rückholung kann nicht storniert werden: sie ist abgeholt, erhalten oder bereits storniert, oder ein Versand hat sie eben geändert (bitte erneut versuchen).', Updated = TO_TIMESTAMP('2026-12-28 16:00:28','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546140
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The return pickup cannot be cancelled: it is picked up, received or already cancelled, or a send has just changed it (please try again).', Updated = TO_TIMESTAMP('2026-12-28 16:00:29','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546140
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L’enlèvement retour ne peut pas être annulé : il est enlevé, reçu ou déjà annulé, ou un envoi vient de le modifier (veuillez réessayer).', Updated = TO_TIMESTAMP('2026-12-28 16:00:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546140
;
