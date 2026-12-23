-- Connect-Transport (CT): a run whose delivery date already belongs to another run is not sent (a non-business day was removed after the
-- other run's first send); the message tells the dispatcher why. Base-language text is German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842180 (file prefix)
--   AD_Message 546113

-- de.metas.connecttransport.RunDeliveryDateTaken: process error and notification; {0} = run, {1} = delivery date, {2} = run date of the other run
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546113 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 17:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: das Lieferdatum {1} ist bereits dem Lauf vom {2} zugeordnet. Der Lauf wird nicht gesendet. Bitte den Kalender der arbeitsfreien Tage prüfen.', 'E', 'CT_RUN_DELIVERY_DATE_TAKEN', TO_TIMESTAMP('2026-12-22 17:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.RunDeliveryDateTaken'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546113)
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546113
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546113
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: the delivery date {1} already belongs to the run of {2}. The run is not sent. Please check the calendar of non-business days.', Updated = TO_TIMESTAMP('2026-12-22 17:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546113
;
