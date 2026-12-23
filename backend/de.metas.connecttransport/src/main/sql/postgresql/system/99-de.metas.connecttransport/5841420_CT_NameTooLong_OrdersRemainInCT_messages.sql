-- Connect-Transport (CT): two dispatcher notifications. A stop whose name is longer than CT accepts is not sent (CT does not truncate,
-- it would not create the order); a run with nothing left to send is not in the upload file, so CT keeps the orders sent for it before.
-- Base-language texts are German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841420 (file prefix)
--   AD_Message 546082, 546083

-- de.metas.connecttransport.NameTooLong: notification; {0} = run, {1} = order numbers, {2} = maximum length in characters
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546082 /*From ID Server*/, TO_TIMESTAMP('2026-12-21 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: nicht gesendet, der Name der Lieferadresse ist länger als {2} Zeichen (Connect-Transport würde den Auftrag nicht anlegen): Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-21 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.NameTooLong')
;

-- de.metas.connecttransport.OrdersRemainInCT: notification; {0} = run, {1} = order numbers
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546083 /*From ID Server*/, TO_TIMESTAMP('2026-12-21 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: nichts mehr zu senden, die Tour ist daher nicht in der Datei und Connect-Transport behält die zuvor gesendeten Aufträge; bitte in Connect-Transport von Hand entfernen: Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-21 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrdersRemainInCT')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID IN (546082, 546083)
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: not sent, the name of the delivery address is longer than {2} characters (Connect-Transport would not create the order): orders {1}', Updated = TO_TIMESTAMP('2026-12-21 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546082
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: nothing left to send, so the tour is not in the file and Connect-Transport keeps the orders sent before; remove them by hand in Connect-Transport: orders {1}', Updated = TO_TIMESTAMP('2026-12-21 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546083
;
