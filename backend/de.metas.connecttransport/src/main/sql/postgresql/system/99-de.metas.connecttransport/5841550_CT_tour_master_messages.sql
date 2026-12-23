-- Connect-Transport (CT): dispatcher notifications of the final send for orders the tour master does not let go out: the delivery address
-- is on tours of both tour types and the order has no tour type; or the address is on tours of the run's type, none of them every week on
-- the tour day, and one has another frequency (every n-th week, monthly, none). Base-language text is German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841550 (file prefix)
--   AD_Message 546088, 546089

-- de.metas.connecttransport.OrdersOnToursOfBothTourTypes: notification; {0} = run, {1} = order numbers
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546088 /*From ID Server*/, TO_TIMESTAMP('2026-12-21 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: nicht gesendet, die Lieferadresse ist auf Touren beider Tourarten und der Auftrag hat keine Tourart: Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-21 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrdersOnToursOfBothTourTypes')
;

-- de.metas.connecttransport.OrdersOnTourWithUnsupportedFrequency: notification; {0} = run, {1} = order numbers
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546089 /*From ID Server*/, TO_TIMESTAMP('2026-12-21 22:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: zurückgehalten, die Tour der Lieferadresse fährt nicht jede Woche (Connect-Transport sendet nur wöchentliche Touren): Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-21 22:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrdersOnTourWithUnsupportedFrequency')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID IN (546088, 546089)
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: not sent, the delivery address is on tours of both tour types and the order has no tour type: orders {1}', Updated = TO_TIMESTAMP('2026-12-21 22:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546088
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: held back, the tour of the delivery address does not run every week (Connect-Transport sends weekly tours only): orders {1}', Updated = TO_TIMESTAMP('2026-12-21 22:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546089
;
