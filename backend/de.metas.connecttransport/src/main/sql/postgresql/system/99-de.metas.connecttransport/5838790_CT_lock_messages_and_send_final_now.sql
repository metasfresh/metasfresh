-- Connect-Transport (CT): lock messages of the final send and the process "send final now" on M_Tour_Instance.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838790 (file prefix)
--   AD_Message 546043, 546044
--   AD_Process 585703
--   AD_Table_Process 541708
-- AD_Message 546043 is EntityType 'D': it is referenced by core (swat) code, which is always deployed.

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546043 /*From ID Server*/, TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'D', 'Y', 'Order is locked by the Connect-Transport final send', 'E', 'CT_LOCKED_BY_FINAL_SEND', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.inoutcandidate.CTLockedByFinalSend')
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546044 /*From ID Server*/, TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Final re-send not possible: Connect-Transport assigned a tour or picking started', 'E', 'CT_FINAL_RESEND_NOT_POSSIBLE', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.FinalResendNotPossible')
;

INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID /*From ID Server*/, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585703 /*From ID Server*/, '3', 'de.metas.connecttransport.send.process.M_Tour_Instance_CT_SendFinalNow', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Sends the final snapshot of the run to Connect-Transport now (also as a final re-send while no tour is assigned and no picking started).', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Connect-Transport: Send final now', 'Y', 'Java', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'M_Tour_Instance_CT_SendFinalNow')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585703
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID /*From ID Server*/, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541708 /*From ID Server*/, 585703, t.AD_Table_ID, TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-06 21:40:00','YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'M_Tour_Instance'
;
