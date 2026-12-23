-- Connect-Transport (CT): dispatcher notification for a stop whose address (street, postcode, city and country name together) is longer than
-- CT accepts: the stop is not sent (CT does not truncate, it would not create the order). Base-language text is German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841430 (file prefix)
--   AD_Message 546084

-- de.metas.connecttransport.AddressTooLong: notification; {0} = run, {1} = order numbers, {2} = maximum length in characters
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546084 /*From ID Server*/, TO_TIMESTAMP('2026-12-21 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: nicht gesendet, die Adresse (Straße, Postleitzahl, Ort und Land) der Lieferadresse oder des Lagers ist länger als {2} Zeichen (Connect-Transport würde den Auftrag nicht anlegen): Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-21 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.AddressTooLong')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546084
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: not sent, the address (street, postcode, city and country) of the delivery address or of the depot is longer than {2} characters (Connect-Transport would not create the order): orders {1}', Updated = TO_TIMESTAMP('2026-12-21 11:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546084
;
