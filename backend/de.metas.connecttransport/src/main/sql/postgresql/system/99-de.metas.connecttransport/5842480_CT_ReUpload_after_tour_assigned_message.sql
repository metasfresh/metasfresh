-- Connect-Transport (CT): the manual re-upload of a run is refused once Connect-Transport assigned a tour of the run (a tour_assigned
-- arrived for one of its plannings): the tour is planned there, and Connect-Transport takes no file that touches a planned tour.
-- Base-language text is German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842480 (file prefix)
--   AD_Message 546130

-- de.metas.connecttransport.ReUploadTourAssigned: process error
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
SELECT 0, 0, 546130 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der Lauf kann nicht erneut hochgeladen werden: Connect-Transport hat bereits eine Tour des Laufs zugewiesen, die Planung dort hat begonnen', 'E', 'CT_REUPLOAD_TOUR_ASSIGNED', TO_TIMESTAMP('2026-12-28 12:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReUploadTourAssigned'
WHERE NOT EXISTS (SELECT 1 FROM AD_Message WHERE AD_Message_ID = 546130)
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546130
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The run cannot be re-uploaded: Connect-Transport has already assigned a tour of the run, planning has started there', Updated = TO_TIMESTAMP('2026-12-28 12:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546130
;
