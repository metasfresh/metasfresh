-- Notices of an answer that arrives after the send was declared result unknown, one translated message per case:
-- imported, partly imported (with the failed orders and tours, or without a failed step found in the answer), rejected for a final send (run locked, re-upload) and rejected for an hourly send (nothing locked).
-- {0} = the send (document number); the run of the file (run date and tour type) is the last parameter.

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546097 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:02','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {1}): Die Antwort kam nach Ablauf der Wartezeit: importiert', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLateImported')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546097
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {1}): the answer came after the waiting time had passed: imported', Updated = TO_TIMESTAMP('2026-12-22 12:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546097
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} (course {1}) : la réponse est arrivée après l''''expiration du délai d''''attente : importée', Updated = TO_TIMESTAMP('2026-12-22 12:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546097
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546097
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546098 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:07','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {3}): Die Antwort kam nach Ablauf der Wartezeit: teilweise importiert. Fehlgeschlagene Aufträge: {1}. Fehlgeschlagene Touren: {2}', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:08','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLatePartlyImported')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546098
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {3}): the answer came after the waiting time had passed: imported partly. Failed orders: {1}. Failed tours: {2}', Updated = TO_TIMESTAMP('2026-12-22 12:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546098
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} (course {3}) : la réponse est arrivée après l''''expiration du délai d''''attente : importée partiellement. Commandes en échec : {1}. Tournées en échec : {2}', Updated = TO_TIMESTAMP('2026-12-22 12:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546098
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546098
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546099 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:12','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {2}): Die Antwort kam nach Ablauf der Wartezeit: abgelehnt, nichts importiert ({1}). Der Lauf bleibt als gesendet gesperrt, bitte mit der Aktion „Connect-Transport erneut hochladen“ erneut senden', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLateRejectedRunLocked')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546099
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {2}): the answer came after the waiting time had passed: rejected, nothing imported ({1}). The run stays locked as sent, please send it again with the action "Connect-Transport re-upload"', Updated = TO_TIMESTAMP('2026-12-22 12:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546099
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} (course {2}) : la réponse est arrivée après l''''expiration du délai d''''attente : rejetée, rien n''''a été importé ({1}). La course reste verrouillée comme envoyée, veuillez la renvoyer avec l''''action « Connect-Transport re-upload »', Updated = TO_TIMESTAMP('2026-12-22 12:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546099
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546099
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546100 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:17','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {2}): Die Antwort kam nach Ablauf der Wartezeit: abgelehnt, nichts importiert ({1}). Es ist nichts gesperrt, die nächste stündliche Datei sendet die Aufträge erneut', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:18','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLateRejectedNotLocked')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546100
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {2}): the answer came after the waiting time had passed: rejected, nothing imported ({1}). Nothing is locked, the next hourly file sends the orders again', Updated = TO_TIMESTAMP('2026-12-22 12:00:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546100
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} (course {2}) : la réponse est arrivée après l''''expiration du délai d''''attente : rejetée, rien n''''a été importé ({1}). Rien n''''est verrouillé, le prochain fichier horaire renvoie les commandes', Updated = TO_TIMESTAMP('2026-12-22 12:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546100
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546100
;

-- de.metas.connecttransport.UploadLatePartlyImportedWithoutSteps: notification; no failed step found in the answer; {1} = an excerpt of the answer, {2} = the run of the file
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546127 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 12:00:30','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {2}): Die Antwort kam nach Ablauf der Wartezeit: teilweise importiert. Die fehlgeschlagenen Aufträge und Touren stehen in der Antwort von Connect-Transport: {1}', 'I', NULL, TO_TIMESTAMP('2026-12-22 12:00:30','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadLatePartlyImportedWithoutSteps')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546127
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {2}): the answer came after the waiting time had passed: imported partly. The failed orders and tours are in the answer of Connect-Transport: {1}', Updated = TO_TIMESTAMP('2026-12-22 12:00:31','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546127
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} (course {2}) : la réponse est arrivée après l''''expiration du délai d''''attente : importée partiellement. Les commandes et tournées en échec figurent dans la réponse de Connect-Transport : {1}', Updated = TO_TIMESTAMP('2026-12-22 12:00:32','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546127
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 12:00:33','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546127
;
