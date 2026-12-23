-- Connect-Transport (CT): dispatcher notification, once per day, for a Connect-Transport shipper without order cut-off time: it is not
-- scheduled, so its orders are not transmitted (instead of the shipper being skipped silently). Base-language text is German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841540 (file prefix)
--   AD_Message 546087

-- de.metas.connecttransport.ShipperWithoutOrderCutOffTime: notification; {0} = shipper name
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546087 /*From ID Server*/, TO_TIMESTAMP('2026-12-21 21:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der Connect-Transport-Lieferweg {0} hat keinen Auftragsannahmeschluss: seine Aufträge werden nicht an Connect-Transport übermittelt', 'I', NULL, TO_TIMESTAMP('2026-12-21 21:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ShipperWithoutOrderCutOffTime')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546087
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The Connect-Transport shipper {0} has no order cut-off time: its orders are not transmitted to Connect-Transport', Updated = TO_TIMESTAMP('2026-12-21 21:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546087
;
