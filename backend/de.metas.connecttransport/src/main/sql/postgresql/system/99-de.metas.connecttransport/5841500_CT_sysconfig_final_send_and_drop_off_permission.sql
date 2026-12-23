-- Connect-Transport (CT): settings of the final send and the drop-off permission text, as system configuration instead of shipper columns.
-- FinalSendDelayMinutes: minutes after the shipper's order cut-off time until the final send of a run (default 10).
-- FinalSendRetryMinutes: minutes between retries of a failed final send (default 5; 0 = no retry).
-- FinalSendDeadlineMinutes: minutes after the order cut-off time until which a failed final send is retried (default 60).
-- DropOffPermissionText: text sent to Connect-Transport as the drop-off permission (Z_ASG) of every delivery stop. Shipped empty
-- (no permission text); the text agreed with the customer is configured per instance.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841500 (file prefix)
--   AD_SysConfig 541878
--   AD_SysConfig 541879
--   AD_SysConfig 541880
--   AD_SysConfig 541881

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541878 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-21 18:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Minutes after the order cut-off time of the Connect-Transport shipper until the final send of a run.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.FinalSendDelayMinutes', TO_TIMESTAMP('2026-12-21 18:00:00','YYYY-MM-DD HH24:MI:SS'), 100, '10')
;

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541879 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-21 18:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'Minutes between retries of a failed Connect-Transport final send. 0: no retry.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.FinalSendRetryMinutes', TO_TIMESTAMP('2026-12-21 18:00:01','YYYY-MM-DD HH24:MI:SS'), 100, '5')
;

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541880 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-21 18:00:02','YYYY-MM-DD HH24:MI:SS'), 100, 'Minutes after the order cut-off time of the Connect-Transport shipper until which a failed final send is retried.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.FinalSendDeadlineMinutes', TO_TIMESTAMP('2026-12-21 18:00:02','YYYY-MM-DD HH24:MI:SS'), 100, '60')
;

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541881 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-21 18:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'Drop-off permission text (Z_ASG) sent to Connect-Transport with every delivery stop. Empty: no permission text. Configured per instance.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.DropOffPermissionText', TO_TIMESTAMP('2026-12-21 18:00:03','YYYY-MM-DD HH24:MI:SS'), 100, '')
;
