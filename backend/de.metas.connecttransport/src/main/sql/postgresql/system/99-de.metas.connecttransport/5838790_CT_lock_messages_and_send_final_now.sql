-- Connect-Transport (CT): lock message of the final send and the process "send final now" on M_Tour_Instance.
-- Base-language texts are German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838790 (file prefix)
--   AD_Message 546043 (546044 was allocated too but is not used)
--   AD_Process 585703
--   AD_Table_Process 541708
-- AD_Message 546043 is EntityType 'D': it is referenced by core (swat) code, which is always deployed.

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546043 /*From ID Server*/, TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'D', 'Y', 'Der Auftrag ist durch den Connect-Transport-Endversand gesperrt', 'E', 'CT_LOCKED_BY_FINAL_SEND', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.inoutcandidate.CTLockedByFinalSend')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546043
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID);
UPDATE AD_Message_Trl SET MsgText = 'Order is locked by the Connect-Transport final send', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 21:40:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546043 AND AD_Language = 'en_US';
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 21:40:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546043 AND AD_Language IN ('de_DE', 'de_CH');

INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID /*From ID Server*/, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585703 /*From ID Server*/, '3', 'de.metas.connecttransport.send.process.M_Tour_Instance_CT_SendFinalNow', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Sendet den endgültigen Stand des Laufs jetzt an Connect-Transport. Aufträge, die danach erfasst werden – auch vor dem Bestellschluss –, gehen in den Lauf des nächsten Liefertags, außer der Disponent lädt erneut hoch.', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Connect-Transport: Endversand jetzt senden', 'Y', 'Java', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'M_Tour_Instance_CT_SendFinalNow')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585703
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

-- the process has no menu entry: its name lives in the base row and the base-language translation rows together
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 21:40:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language IN ('de_DE', 'de_CH');
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport: Send final now',
    Description = 'Sends the final snapshot of the run to Connect-Transport now. Orders entered after this – even before the cut-off – go to the next delivery day''s run unless the dispatcher re-uploads.',
    Updated = TO_TIMESTAMP('2026-12-06 21:40:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language NOT IN ('de_DE', 'de_CH');

INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID /*From ID Server*/, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541708 /*From ID Server*/, 585703, t.AD_Table_ID, TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'M_Tour_Instance'
;
