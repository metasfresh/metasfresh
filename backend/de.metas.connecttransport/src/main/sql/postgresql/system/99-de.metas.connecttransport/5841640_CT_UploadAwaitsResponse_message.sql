-- Connect-Transport (CT): refusal of a manual send (send final now, re-upload) while an upload still awaits the answer of Connect-Transport;
-- it takes one file at a time. Base-language text is German, en_US and fr_CH are translated.

-- de.metas.connecttransport.UploadAwaitsResponse: process rejection
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546090 /*From ID Server*/, TO_TIMESTAMP('2026-12-21 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Eine Übertragung an Connect-Transport wartet noch auf die Antwort. Bitte in einigen Minuten erneut versuchen', 'E', 'CT_UPLOAD_AWAITS_RESPONSE', TO_TIMESTAMP('2026-12-21 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadAwaitsResponse')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546090
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'A transmission to Connect-Transport is still awaiting the response. Please try again in a few minutes', Updated = TO_TIMESTAMP('2026-12-21 22:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546090
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Une transmission à Connect-Transport attend encore la réponse. Veuillez réessayer dans quelques minutes', Updated = TO_TIMESTAMP('2026-12-21 22:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546090
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-21 22:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID IN (546090)
;
