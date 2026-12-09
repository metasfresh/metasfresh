-- Connect-Transport (CT): manual re-upload of a run after its final send (replaces the final re-send of "send final now").
-- * process "Connect-Transport re-upload" on M_Tour_Instance: offered once the run has a successful final send (CT_FinalSentAt set);
--   it ignores the lock and sends every open CT order of the run; the confirmation is the process dialog text (AD_Process.Description)
-- * M_Delivery_Planning.CT_ReEntryFromRunDate: the run date a planning left by a CT cancel / CT failure / back-office release;
--   such a planning is not in a re-upload of that run (it goes with the next delivery day's run). Internal technical column, set and
--   read by code only, hence no AD_Field (all Connect-Transport UI lives in the customer's own override windows)
-- * CT_Send.IsCT_ReUpload: the send was started by the re-upload; only its success notifies the dispatcher about orders already in picking
--   (a second pending final send of the run, e.g. an automatic one plus an early "send final now", is not a re-upload). Internal, no AD_Field
-- * "send final now" is no longer offered once the run is finally sent: new reject message RunAlreadyFinallySent; the old
--   message FinalResendNotPossible is removed; its process description loses the re-send sentence
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839550 (file prefix)
--   AD_Process 585711
--   AD_Table_Process 541714
--   AD_Element 585719 (CT_ReEntryFromRunDate), 585720 (IsCT_ReUpload)
--   AD_Column 593971 (M_Delivery_Planning.CT_ReEntryFromRunDate), 593972 (CT_Send.IsCT_ReUpload)
--   AD_Message 546053
-- Base-language texts are German, en_US is translated.

-- 1. Physical columns
SELECT public.db_alter_table('M_Delivery_Planning', 'ALTER TABLE public.M_Delivery_Planning ADD COLUMN CT_ReEntryFromRunDate TIMESTAMP WITHOUT TIME ZONE');
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD COLUMN IsCT_ReUpload CHAR(1) DEFAULT ''N'' NOT NULL');

-- 2. Elements
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585719 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-09 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-09 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ReEntryFromRunDate', 'CT-Rückkehr aus Lauf', 'CT-Rückkehr aus Lauf', 'Laufdatum, aus dem der Auftrag durch Storno, Fehlschlag oder Freigabe herausgenommen wurde; ein erneuter Upload dieses Laufs enthält ihn nicht.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585719
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT re-entry from run', PrintName = 'CT re-entry from run', Description = 'Run date the order was taken out of by a cancel, a failure or a release; a re-upload of that run does not carry it.', Updated = TO_TIMESTAMP('2026-12-09 22:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585719;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-09 22:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585719;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585720 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-09 22:00:03','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-09 22:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_ReUpload', 'Erneuter Upload', 'Erneuter Upload', 'Der Versand wurde durch einen erneuten Upload nach dem endgültigen Senden gestartet.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585720
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Re-upload', PrintName = 'Re-upload', Description = 'The send was started by a re-upload after the final send.', Updated = TO_TIMESTAMP('2026-12-09 22:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585720;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-09 22:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585720;

-- 3. Columns (M_Delivery_Planning 542259: Date reference 15; CT_Send 542662: Yes-No reference 20)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593971 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-09 22:00:06','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-09 22:00:06','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585719, 'CT_ReEntryFromRunDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593972 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-09 22:00:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-09 22:00:07','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585720, 'IsCT_ReUpload', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'N', 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID IN (593971, 593972)
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585719);
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585720);

-- 4. Copy rule: the re-entry date belongs to one run of one planning, so a copied planning does not carry it (CloningStrategy SK = skip)
UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-09 22:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Delivery_Planning') AND ColumnName IN ('CT_ReEntryFromRunDate');

-- 5. The process "Connect-Transport re-upload" on M_Tour_Instance; ShowHelp = Y: the dialog with the Description is the confirmation
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID /*From ID Server*/, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585711 /*From ID Server*/, '3', 'de.metas.connecttransport.send.process.M_Tour_Instance_CT_ReUpload', TO_TIMESTAMP('2026-12-09 22:00:09','YYYY-MM-DD HH24:MI:SS'), 100, 'Datei erneut an Connect-Transport senden? Alle offenen Aufträge dieses Laufs, auch nach dem Bestellschluss erfasste, gehen mit.', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Connect-Transport erneut hochladen', 'Y', 'Java', TO_TIMESTAMP('2026-12-09 22:00:09','YYYY-MM-DD HH24:MI:SS'), 100, 'M_Tour_Instance_CT_ReUpload')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585711
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport re-upload', Description = 'Send the file to Connect-Transport again? All open orders of this run go along, also those entered after the cut-off.', Updated = TO_TIMESTAMP('2026-12-09 22:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language NOT IN ('de_DE', 'de_CH') AND AD_Process_ID = 585711
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-09 22:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Process_ID = 585711
;

INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID /*From ID Server*/, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541714 /*From ID Server*/, 585711, t.AD_Table_ID, TO_TIMESTAMP('2026-12-09 22:00:12','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-09 22:00:12','YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'M_Tour_Instance'
;

-- 6. "Send final now" is not offered once the run is finally sent: the reject message (also the error of a direct call)
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546053 /*From ID Server*/, TO_TIMESTAMP('2026-12-09 22:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der Lauf ist bereits endgültig gesendet; für ein erneutes Senden ''Connect-Transport erneut hochladen'' verwenden.', 'E', 'CT_RUN_ALREADY_FINALLY_SENT', TO_TIMESTAMP('2026-12-09 22:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.RunAlreadyFinallySent')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Message_ID = 546053
AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The run is already finally sent; use ''Connect-Transport re-upload'' to send again.', Updated = TO_TIMESTAMP('2026-12-09 22:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language NOT IN ('de_DE', 'de_CH') AND AD_Message_ID = 546053
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-09 22:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546053
;

-- 7. The final re-send is gone: its message is removed
DELETE FROM AD_Message_Trl WHERE AD_Message_ID = 546044;
DELETE FROM AD_Message WHERE AD_Message_ID = 546044;

-- 8. "Send final now": its description no longer offers a final re-send
UPDATE AD_Process SET Description = 'Sendet den endgültigen Stand des Laufs jetzt an Connect-Transport. Aufträge, die danach erfasst werden – auch vor dem Bestellschluss –, gehen in den Lauf des nächsten Liefertags, außer der Disponent lädt erneut hoch.',
    Updated = TO_TIMESTAMP('2026-12-09 22:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703;
UPDATE AD_Process_Trl SET IsTranslated = 'Y',
    Description = 'Sendet den endgültigen Stand des Laufs jetzt an Connect-Transport. Aufträge, die danach erfasst werden – auch vor dem Bestellschluss –, gehen in den Lauf des nächsten Liefertags, außer der Disponent lädt erneut hoch.',
    Updated = TO_TIMESTAMP('2026-12-09 22:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language IN ('de_DE', 'de_CH');
UPDATE AD_Process_Trl SET IsTranslated = 'Y',
    Description = 'Sends the final snapshot of the run to Connect-Transport now. Orders entered after this – even before the cut-off – go to the next delivery day''s run unless the dispatcher re-uploads.',
    Updated = TO_TIMESTAMP('2026-12-09 22:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language NOT IN ('de_DE', 'de_CH');
