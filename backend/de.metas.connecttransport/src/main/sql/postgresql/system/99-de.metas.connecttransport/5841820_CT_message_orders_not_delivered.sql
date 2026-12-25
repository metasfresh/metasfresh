-- Connect-Transport (CT): notification "orders re-entered after Connect-Transport reported their stops as not delivered" (red stop or cancelled tour).
-- Own text instead of the re-entry text of the nightly run: it has no "waiting remainders" part. {0} = one entry per order: order number, result code, text of the code.
-- Base-language text is German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841820 (file prefix)
--   AD_Message 546102

-- de.metas.connecttransport.OrdersNotDelivered: notification; {0} = orders with result code and text
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546102 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport hat Stopps als nicht zugestellt gemeldet, die Aufträge werden wieder eingeplant: {0}', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrdersNotDelivered')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546102
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport reported stops as not delivered, the orders are planned again: {0}', Updated = TO_TIMESTAMP('2026-12-22 12:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546102
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546102
;
