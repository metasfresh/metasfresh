-- Connect-Transport (CT): notifications to the dispatcher about an order that Connect-Transport changed (moved to another tour, cancelled / not delivered)
-- after picking had started for it. Base-language text is German, en_US is translated.
-- (The import-error notice for a result without a planning reuses the existing message de.metas.connecttransport.ImportError.)
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841930 (file prefix)
--   AD_Message 546107, 546108

-- de.metas.connecttransport.OrderRepointedAfterPickingStarted: notification; {0} = order number, {1} = reference of the new tour
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546107 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport hat den Auftrag {0} auf eine andere Tour gelegt (Tour {1}), nachdem die Kommissionierung begonnen hat. Bitte prüfen.', 'I', NULL, TO_TIMESTAMP('2026-12-22 15:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrderRepointedAfterPickingStarted')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546107
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport moved order {0} to another tour (tour {1}) after picking started. Please check.', Updated = TO_TIMESTAMP('2026-12-22 15:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546107
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546107
;

-- de.metas.connecttransport.OrderCancelledAfterPickingStarted: notification; {0} = order number, {1} = result code and its text
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546108 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport hat den Auftrag {0} nicht zugestellt bzw. abgebrochen ({1}), nachdem die Kommissionierung begonnen hat; der Auftrag wird wieder eingeplant. Bitte prüfen.', 'I', NULL, TO_TIMESTAMP('2026-12-22 15:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrderCancelledAfterPickingStarted')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546108
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport reported order {0} as not delivered or cancelled ({1}) after picking started; the order is planned again. Please check.', Updated = TO_TIMESTAMP('2026-12-22 15:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546108
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546108
;
