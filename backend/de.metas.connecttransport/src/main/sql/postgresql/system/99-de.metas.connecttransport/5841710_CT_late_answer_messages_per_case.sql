-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841710 (file prefix)
--   AD_Message 546097, 546098, 546099, 546100
-- The late-answer notice (AD_Message 546096, one text with an English variable part) is replaced by one translated message per case:
-- imported, partly imported, rejected for a final send (run locked, re-upload) and rejected for an hourly send (nothing locked).

UPDATE AD_Message SET IsActive = 'N', Updated = TO_TIMESTAMP('2026-12-22 12:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Message_ID = 546096
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546097 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:02','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0}: Die Antwort kam nach Ablauf der Wartezeit: importiert', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLateImported')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546097
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0}: the answer came after the waiting time had passed: imported', Updated = TO_TIMESTAMP('2026-12-22 12:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546097
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} : la réponse est arrivée après l''expiration du délai d''attente : importée', Updated = TO_TIMESTAMP('2026-12-22 12:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546097
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546097
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546098 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:07','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0}: Die Antwort kam nach Ablauf der Wartezeit: teilweise importiert, fehlgeschlagen: {1}', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:08','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLatePartlyImported')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546098
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0}: the answer came after the waiting time had passed: imported partly, failed: {1}', Updated = TO_TIMESTAMP('2026-12-22 12:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546098
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} : la réponse est arrivée après l''expiration du délai d''attente : importée partiellement, échec : {1}', Updated = TO_TIMESTAMP('2026-12-22 12:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546098
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546098
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546099 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:12','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0}: Die Antwort kam nach Ablauf der Wartezeit: abgelehnt, nichts importiert ({1}). Der Lauf bleibt als gesendet gesperrt, bitte mit dem erneuten Hochladen erneut senden', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLateRejectedRunLocked')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546099
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0}: the answer came after the waiting time had passed: rejected, nothing imported ({1}). The run stays locked as sent, please send it again with the re-upload', Updated = TO_TIMESTAMP('2026-12-22 12:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546099
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} : la réponse est arrivée après l''expiration du délai d''attente : rejetée, rien n''a été importé ({1}). La course reste verrouillée comme envoyée, veuillez la renvoyer avec la retransmission', Updated = TO_TIMESTAMP('2026-12-22 12:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546099
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546099
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546100 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:17','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0}: Die Antwort kam nach Ablauf der Wartezeit: abgelehnt, nichts importiert ({1}). Es ist nichts gesperrt, die nächste stündliche Datei sendet die Aufträge erneut', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:18','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLateRejectedNotLocked')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546100
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0}: the answer came after the waiting time had passed: rejected, nothing imported ({1}). Nothing is locked, the next hourly file sends the orders again', Updated = TO_TIMESTAMP('2026-12-22 12:00:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546100
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} : la réponse est arrivée après l''expiration du délai d''attente : rejetée, rien n''a été importé ({1}). Rien n''est verrouillé, le prochain fichier horaire renvoie les commandes', Updated = TO_TIMESTAMP('2026-12-22 12:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546100
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546100
;
