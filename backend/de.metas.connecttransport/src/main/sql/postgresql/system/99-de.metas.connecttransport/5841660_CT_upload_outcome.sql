-- Connect-Transport (CT): the outcome classes of an upload (rejected, partly imported, result unknown, final imported): the list value U
-- "Result unknown" of the send status, the check constraint of CT_Send.CT_SendStatus that allows it, and the dispatcher notices.
-- Base-language texts are German, en_US and fr_CH are translated. {0} = the send (document number); each notice about a file also names the
-- run of the file (run date and tour type) as its last parameter.

-- CT_Send status (reference 542164): U = result unknown (no answer within the read timeout): counts as sent, locks the run, is not retried
INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Reference_ID, AD_Ref_List_ID, Value, Name, EntityType, ValueName)
VALUES (0, 0, 'Y', TO_TIMESTAMP('2026-12-22 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 542164, 544425 /*From ID Server*/, 'U', 'Ergebnis unbekannt', 'de.metas.connecttransport', 'U')
;

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544425
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID)
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Result unknown', Updated = TO_TIMESTAMP('2026-12-22 09:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544425
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 09:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Ref_List_ID = 544425
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Résultat inconnu', Updated = TO_TIMESTAMP('2026-12-22 09:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Ref_List_ID = 544425
;

SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send DROP CONSTRAINT IF EXISTS CT_Send_CT_SendStatus_Check');
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD CONSTRAINT CT_Send_CT_SendStatus_Check CHECK (CT_SendStatus IN (''P'', ''S'', ''E'', ''U''))');

-- de.metas.connecttransport.UploadRejected: notification; {1} = the reason of Connect-Transport, {2} = the run of the file
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546091 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 09:10:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport hat die Übertragung {0} (Lauf {2}) abgelehnt: {1}', 'I', NULL, TO_TIMESTAMP('2026-12-22 09:10:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadRejected')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546091
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport rejected the transmission {0} (run {2}): {1}', Updated = TO_TIMESTAMP('2026-12-22 09:10:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546091
;

-- de.metas.connecttransport.UploadPartlyImported: notification; {1} = the failed orders, {2} = the failed tours, each with the error of Connect-Transport, {3} = the run of the file
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546092 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 09:10:12','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {3}) wurde teilweise importiert. Fehlgeschlagene Aufträge: {1}. Fehlgeschlagene Touren: {2}', 'I', NULL, TO_TIMESTAMP('2026-12-22 09:10:12','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadPartlyImported')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546092
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {3}) was imported partly. Failed orders: {1}. Failed tours: {2}', Updated = TO_TIMESTAMP('2026-12-22 09:10:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546092
;

-- de.metas.connecttransport.UploadPartlyImportedWithoutSteps: notification; no failed step found in the answer; {1} = an excerpt of the answer, {2} = the run of the file
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546126 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 09:10:40','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {2}) wurde teilweise importiert. Die fehlgeschlagenen Aufträge und Touren stehen in der Antwort von Connect-Transport: {1}', 'I', NULL, TO_TIMESTAMP('2026-12-22 09:10:40','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadPartlyImportedWithoutSteps')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546126
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {2}) was imported partly. The failed orders and tours are in the answer of Connect-Transport: {1}', Updated = TO_TIMESTAMP('2026-12-22 09:10:41','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546126
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La transmission Connect-Transport {0} (course {2}) a été importée partiellement. Les commandes et tournées en échec figurent dans la réponse de Connect-Transport : {1}', Updated = TO_TIMESTAMP('2026-12-22 09:10:42','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546126
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 09:10:43','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546126
;

-- de.metas.connecttransport.UploadNoConnection: notification; {1} = the technical cause, {2} = the run of the file
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546128 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 09:10:50','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {2}) fehlgeschlagen: keine Verbindung zu Connect-Transport, oder der Upload wurde nicht abgeschlossen ({1})', 'I', NULL, TO_TIMESTAMP('2026-12-22 09:10:50','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadNoConnection')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546128
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {2}) failed: no connection to Connect-Transport, or the upload was not completed ({1})', Updated = TO_TIMESTAMP('2026-12-22 09:10:51','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546128
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La transmission Connect-Transport {0} (course {2}) a échoué : pas de connexion à Connect-Transport, ou l''''envoi n''''a pas été terminé ({1})', Updated = TO_TIMESTAMP('2026-12-22 09:10:52','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546128
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 09:10:53','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546128
;

-- de.metas.connecttransport.UploadResultUnknown: notification; {1} = the run of the file
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546093 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 09:10:14','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} (Lauf {1}): Ergebnis unbekannt, bitte den Stand der Aufträge in Connect-Transport prüfen', 'I', NULL, TO_TIMESTAMP('2026-12-22 09:10:14','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadResultUnknown')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546093
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0} (run {1}): result unknown, please check the state of the orders in Connect-Transport', Updated = TO_TIMESTAMP('2026-12-22 09:10:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546093
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 09:10:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546093
;

-- de.metas.connecttransport.FinalImported: notification
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546094 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 09:10:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der endgültige Connect-Transport-Versand des Laufs {0} wurde importiert', 'I', NULL, TO_TIMESTAMP('2026-12-22 09:10:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.FinalImported')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546094
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The final Connect-Transport transmission of run {0} was imported', Updated = TO_TIMESTAMP('2026-12-22 09:10:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546094
;

-- fr_CH texts of the notices
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport a rejeté la transmission {0} (course {2}) : {1}', Updated = TO_TIMESTAMP('2026-12-22 09:10:31','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546091
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La transmission Connect-Transport {0} (course {3}) a été importée partiellement. Commandes en échec : {1}. Tournées en échec : {2}', Updated = TO_TIMESTAMP('2026-12-22 09:10:32','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546092
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} (course {1}) : résultat inconnu, veuillez vérifier l''''état des commandes dans Connect-Transport', Updated = TO_TIMESTAMP('2026-12-22 09:10:33','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546093
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L''''envoi final Connect-Transport de la course {0} a été importé', Updated = TO_TIMESTAMP('2026-12-22 09:10:34','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546094
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 09:10:35','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID IN (546091, 546092, 546094)
;

-- de.metas.connecttransport.UploadFailed (created by 5839790): notification; {1} = the stored error of the send, now also {2} = the run of the file
UPDATE AD_Message SET MsgText = 'Connect-Transport-Übertragung {0} (Lauf {2}) ist fehlgeschlagen: {1}', Updated = TO_TIMESTAMP('2026-12-22 09:11:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546054
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport-Übertragung {0} (Lauf {2}) ist fehlgeschlagen: {1}', Updated = TO_TIMESTAMP('2026-12-22 09:11:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546054
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport send {0} (run {2}) failed: {1}', Updated = TO_TIMESTAMP('2026-12-22 09:11:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546054
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La transmission Connect-Transport {0} (course {2}) a échoué : {1}', Updated = TO_TIMESTAMP('2026-12-22 09:11:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546054
;
