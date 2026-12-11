-- Connect-Transport (CT): the manual re-upload of a run is refused once picking started for an order of the run; the message tells the
-- dispatcher why. It replaces the notice that was sent after a re-upload of an order in picking (de.metas.connecttransport.ReUploadedAfterPickingStarted),
-- which is removed. Base-language text is German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839810 (file prefix)
--   AD_Message 546072

-- de.metas.connecttransport.ReUploadPickingStarted: process error; {0} = document numbers of the orders in picking
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546072 /*From ID Server*/, TO_TIMESTAMP('2026-12-11 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der Lauf kann nicht erneut hochgeladen werden: die Kommissionierung hat bereits begonnen für die Aufträge {0}', 'E', 'CT_REUPLOAD_PICKING_STARTED', TO_TIMESTAMP('2026-12-11 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReUploadPickingStarted'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546072)
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546072
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The run cannot be re-uploaded: picking has already started for the orders {0}', Updated = TO_TIMESTAMP('2026-12-11 09:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546072
;

-- the notice after a re-upload of an order in picking is gone (the re-upload is refused instead)
DELETE FROM AD_Message_Trl WHERE AD_Message_ID = 546062
;

DELETE FROM AD_Message WHERE AD_Message_ID = 546062
;
