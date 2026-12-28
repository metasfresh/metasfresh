-- Connect-Transport (CT): messages of the return pickup edit / delete rules (M_ReturnPickup interceptor). Base-language text is German;
-- de_CH writes ss for ß; en_US and fr_CH are translated. No parameters.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842550 (file prefix)
--   AD_Message 546133, 546134, 546135, 546136

-- de.metas.connecttransport.ReturnPickupNotEditable
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546133 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 13:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Die Rückholung ist nicht mehr offen: Geschäftspartner, Lieferadresse, Lieferposition, Produkt, Menge, Beschreibung und Aktiv können nicht mehr geändert werden.', 'E', 'CT_RETURN_PICKUP_NOT_EDITABLE', TO_TIMESTAMP('2026-12-28 13:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupNotEditable'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546133)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546133
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 13:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546133
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Die Rückholung ist nicht mehr offen: Geschäftspartner, Lieferadresse, Lieferposition, Produkt, Menge, Beschreibung und Aktiv können nicht mehr geändert werden.', Updated = TO_TIMESTAMP('2026-12-28 13:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546133
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The return pickup is no longer open: business partner, delivery address, shipment line, product, quantity, description and the active flag can no longer be changed.', Updated = TO_TIMESTAMP('2026-12-28 13:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546133
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L’enlèvement retour n’est plus ouvert : partenaire, adresse de livraison, ligne de livraison, produit, quantité, description et actif ne peuvent plus être modifiés.', Updated = TO_TIMESTAMP('2026-12-28 13:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546133
;

-- de.metas.connecttransport.ReturnPickupNotDeletable
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546134 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 13:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Die Rückholung kann nicht gelöscht werden. Nur eine offene Rückholung, die noch nie an Connect-Transport übermittelt wurde, kann gelöscht werden.', 'E', 'CT_RETURN_PICKUP_NOT_DELETABLE', TO_TIMESTAMP('2026-12-28 13:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupNotDeletable'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546134)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546134
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 13:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546134
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Die Rückholung kann nicht gelöscht werden. Nur eine offene Rückholung, die noch nie an Connect-Transport übermittelt wurde, kann gelöscht werden.', Updated = TO_TIMESTAMP('2026-12-28 13:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546134
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The return pickup cannot be deleted: only an open return pickup that was never sent to Connect-Transport can be deleted.', Updated = TO_TIMESTAMP('2026-12-28 13:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546134
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L’enlèvement retour ne peut pas être supprimé : seul un enlèvement retour ouvert, jamais transmis à Connect-Transport, peut être supprimé.', Updated = TO_TIMESTAMP('2026-12-28 13:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546134
;

-- de.metas.connecttransport.ReturnPickupQtyNotPositive
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546135 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 13:00:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Die Menge der Rückholung muss größer als 0 sein.', 'E', 'CT_RETURN_PICKUP_QTY_NOT_POSITIVE', TO_TIMESTAMP('2026-12-28 13:00:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupQtyNotPositive'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546135)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546135
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 13:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546135
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Die Menge der Rückholung muss grösser als 0 sein.', Updated = TO_TIMESTAMP('2026-12-28 13:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546135
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The quantity of the return pickup must be greater than 0.', Updated = TO_TIMESTAMP('2026-12-28 13:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546135
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La quantité de l’enlèvement retour doit être supérieure à 0.', Updated = TO_TIMESTAMP('2026-12-28 13:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546135
;

-- de.metas.connecttransport.ReturnPickupLocationOfOtherPartner
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546136 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 13:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Die Lieferadresse gehört nicht zum Geschäftspartner der Rückholung.', 'E', 'CT_RETURN_PICKUP_OTHER_PARTNER_LOCATION', TO_TIMESTAMP('2026-12-28 13:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReturnPickupLocationOfOtherPartner'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546136)
;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546136
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 13:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546136
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Die Lieferadresse gehört nicht zum Geschäftspartner der Rückholung.', Updated = TO_TIMESTAMP('2026-12-28 13:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546136
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The delivery address does not belong to the business partner of the return pickup.', Updated = TO_TIMESTAMP('2026-12-28 13:00:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Message_ID = 546136
;
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L’adresse de livraison n’appartient pas au partenaire de l’enlèvement retour.', Updated = TO_TIMESTAMP('2026-12-28 13:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546136
;

