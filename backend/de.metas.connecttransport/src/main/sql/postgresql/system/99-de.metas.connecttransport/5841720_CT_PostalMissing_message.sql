-- Connect-Transport (CT): an address without postcode (delivery or pickup) is sent without postcode, and the final send tells the dispatcher which
-- addresses they are. The notice is raised before the upload, so it says nothing about the upload outcome.
-- Base-language texts are German, en_US and fr_CH are translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841720 (file prefix)
--   AD_Message 546101

-- de.metas.connecttransport.PostalMissing: notification; {0} = run, {1} = the addresses (customer, street, city) with their order numbers
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546101 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 13:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: Adressen ohne Postleitzahl werden ohne Postleitzahl gesendet (die Orts-ID besteht nur aus der Kundennummer): {1}', 'I', NULL, TO_TIMESTAMP('2026-12-22 13:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.PostalMissing')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546101
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: addresses without postcode are sent without postcode (the place ID consists of the customer number only): {1}', Updated = TO_TIMESTAMP('2026-12-22 13:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546101
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Course Connect-Transport {0} : les adresses sans code postal sont envoyées sans code postal (l''ID de lieu se compose uniquement du numéro de client) : {1}', Updated = TO_TIMESTAMP('2026-12-22 13:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546101
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546101
;
