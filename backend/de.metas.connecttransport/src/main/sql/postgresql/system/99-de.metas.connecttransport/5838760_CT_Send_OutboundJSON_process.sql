-- Connect-Transport (CT): outbound-data process CT_Send_OutboundJSON (returns the stops of one CT_Send as JSON) and the sysconfig holding the scripted-export config id.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838760 (file prefix)
--   AD_Process 585701
--   AD_SysConfig 541871

INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID /*From ID Server*/, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585701 /*From ID Server*/, '3', 'de.metas.connecttransport.send.process.CT_Send_OutboundJSON', TO_TIMESTAMP('2026-12-06 19:10:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Returns the stops and items of a Connect-Transport send as JSON (outbound data of the scripted export).', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Connect-Transport: Send as JSON', 'Y', 'Java', TO_TIMESTAMP('2026-12-06 19:10:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_Send_OutboundJSON')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585701
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

-- Id of the ExternalSystem_Config_ScriptedExportConversion used to export a CT_Send; empty until the instance is configured.
INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541871 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-06 19:10:00','YYYY-MM-DD HH24:MI:SS'), 100, 'ExternalSystem_Config_ScriptedExportConversion_ID used to export a Connect-Transport send. Empty = not configured; sends then fail with an error message.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.ScriptedExportConfigId', TO_TIMESTAMP('2026-12-06 19:10:00','YYYY-MM-DD HH24:MI:SS'), 100, '')
;
