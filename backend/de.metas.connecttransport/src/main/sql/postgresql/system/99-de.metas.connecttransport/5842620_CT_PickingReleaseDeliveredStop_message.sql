-- Connect-Transport (CT): the manual release for picking leaves out a stop Connect-Transport reported delivered (the picking gate never opens
-- for it) and refuses an order that has nothing else to release.
-- New message de.metas.connecttransport.PickingReleaseDeliveredStop; {0} = order number. Base-language text is German; en_US and fr_CH are translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842620 (file prefix)
--   AD_Message 546141

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546141 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 13:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport hat Auftrag {0} als geliefert gemeldet; er kann nicht zur Kommissionierung freigegeben werden. Für einen offenen Rest bitte zuerst "Connect-Transport: Sperre aufheben" ausführen', 'E', 'CT_PICKING_RELEASE_DELIVERED', TO_TIMESTAMP('2026-12-28 13:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.PickingReleaseDeliveredStop')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546141
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport reported order {0} delivered; it cannot be released for picking. For an open remainder, use "Connect-Transport: Release lock" first', Updated = TO_TIMESTAMP('2026-12-28 13:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546141
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport a signalé la commande {0} comme livrée ; elle ne peut pas être libérée pour la préparation. Pour un reste ouvert, lever d''''abord le verrou Connect-Transport', Updated = TO_TIMESTAMP('2026-12-28 13:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546141
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 13:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546141
;
