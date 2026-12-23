-- Connect-Transport (CT): the re-upload asks the dispatcher to confirm that planning in Connect-Transport has not started yet: Connect-Transport takes
-- no file that touches a tour after the start of its planning. The process refuses to run without the confirmation (message ReUploadPlanningNotConfirmed),
-- so the Yes/No parameter itself is not mandatory (a Yes/No parameter always has a value).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID (585767 and 543386 on 2026-12-23):
--   AD_MigrationScript 5841670 (file prefix)
--   AD_Element 585767 (IsReUploadConfirmed)
--   AD_Process_Para 543386 (process 585711 "Connect-Transport re-upload")
--   AD_Message 546095
-- Base-language texts are German, en_US and fr_CH are translated.

-- 1. AD_Element of the parameter
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585767 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'IsReUploadConfirmed', 'Planung in Connect-Transport noch nicht begonnen', 'Planung in Connect-Transport noch nicht begonnen', 'Bestätigung, dass die Planung der Touren dieses Laufs in Connect-Transport noch nicht begonnen hat', 'de.metas.connecttransport')
;

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585767
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID)
;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Planning in Connect-Transport not started yet', PrintName = 'Planning in Connect-Transport not started yet', Description = 'Confirmation that the planning of the tours of this run in Connect-Transport has not started yet', Updated = TO_TIMESTAMP('2026-12-22 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585767
;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585767
;

-- 2. The Yes/No parameter, default N
INSERT INTO AD_Process_Para (AD_Client_ID, AD_Org_ID, AD_Process_Para_ID /*From ID Server*/, AD_Process_ID, AD_Element_ID, AD_Reference_ID, ColumnName, Created, CreatedBy, Description, EntityType, FieldLength, DefaultValue, IsActive, IsAutocomplete, IsCentrallyMaintained, IsEncrypted, IsMandatory, IsRange, Name, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 543386 /*From ID Server*/, 585711, 585767, 20, 'IsReUploadConfirmed', TO_TIMESTAMP('2026-12-22 10:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'Bestätigung, dass die Planung der Touren dieses Laufs in Connect-Transport noch nicht begonnen hat', 'de.metas.connecttransport', 1, 'N', 'Y', 'N', 'Y', 'N', 'N', 'N', 'Planung in Connect-Transport noch nicht begonnen', 10, TO_TIMESTAMP('2026-12-22 10:00:03','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Process_Para_Trl (AD_Language, AD_Process_Para_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_Para_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process_Para t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Process_Para_ID = 543386
AND NOT EXISTS (SELECT 1 FROM AD_Process_Para_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_Para_ID = t.AD_Process_Para_ID)
;

UPDATE AD_Process_Para_Trl SET IsTranslated = 'Y', Name = 'Planning in Connect-Transport not started yet', Description = 'Confirmation that the planning of the tours of this run in Connect-Transport has not started yet', Updated = TO_TIMESTAMP('2026-12-22 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_Para_ID = 543386
;

UPDATE AD_Process_Para_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Process_Para_ID = 543386
;

-- 3. The process description (the dialog text) says why: Connect-Transport takes no file that touches a tour once its planning has begun
UPDATE AD_Process SET Description = 'Datei erneut an Connect-Transport senden? Alle offenen Aufträge dieses Laufs, auch nach dem Bestellschluss erfasste, gehen mit. Connect-Transport nimmt keine Datei mehr an, die eine Tour berührt, deren Planung begonnen hat: nur bestätigen, wenn die Planung noch nicht begonnen hat.', Updated = TO_TIMESTAMP('2026-12-22 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585711
;

UPDATE AD_Process_Trl SET Description = 'Send the file to Connect-Transport again? All open orders of this run go along, also those entered after the cut-off. Connect-Transport accepts no file that touches a tour whose planning has begun: confirm only if planning has not started yet.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language NOT IN ('de_DE', 'de_CH') AND AD_Process_ID = 585711
;

UPDATE AD_Process_Trl SET Description = 'Datei erneut an Connect-Transport senden? Alle offenen Aufträge dieses Laufs, auch nach dem Bestellschluss erfasste, gehen mit. Connect-Transport nimmt keine Datei mehr an, die eine Tour berührt, deren Planung begonnen hat: nur bestätigen, wenn die Planung noch nicht begonnen hat.', Updated = TO_TIMESTAMP('2026-12-22 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Process_ID = 585711
;

-- 4. The refusal without the confirmation
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546095 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 10:00:09','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der Lauf wird nicht erneut hochgeladen: Die Bestätigung, dass die Planung in Connect-Transport noch nicht begonnen hat, fehlt', 'E', 'CT_REUPLOAD_PLANNING_NOT_CONFIRMED', TO_TIMESTAMP('2026-12-22 10:00:09','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReUploadPlanningNotConfirmed')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546095
AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The run is not re-uploaded: the confirmation that planning in Connect-Transport has not started yet is missing', Updated = TO_TIMESTAMP('2026-12-22 10:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546095
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID = 546095
;

-- 5. fr_CH texts
UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La course n''est pas retransmise : la confirmation que la planification dans Connect-Transport n''a pas encore commencé est manquante', Updated = TO_TIMESTAMP('2026-12-22 10:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546095
;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Planification dans Connect-Transport pas encore commencée', PrintName = 'Planification dans Connect-Transport pas encore commencée', Description = 'Confirmation que la planification des tournées de cette course dans Connect-Transport n''a pas encore commencé', Updated = TO_TIMESTAMP('2026-12-22 10:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585767
;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585767, 'fr_CH');

UPDATE AD_Process_Para_Trl SET IsTranslated = 'Y', Name = 'Planification dans Connect-Transport pas encore commencée', Description = 'Confirmation que la planification des tournées de cette course dans Connect-Transport n''a pas encore commencé', Updated = TO_TIMESTAMP('2026-12-22 10:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_Para_ID = 543386
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Description = 'Renvoyer le fichier à Connect-Transport ? Toutes les commandes ouvertes de cette course sont incluses, y compris celles saisies après l''heure limite. Connect-Transport n''accepte plus de fichier touchant une tournée dont la planification a commencé : ne confirmer que si la planification n''a pas encore commencé.', Updated = TO_TIMESTAMP('2026-12-22 10:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585711
;
