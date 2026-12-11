-- Connect-Transport (CT): role whose users are notified about Connect-Transport failures (empty = only an AD_Issue is written).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838780 (file prefix)
--   AD_SysConfig 541872

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541872 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-06 21:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'AD_Role_ID of the role whose users get a notification about Connect-Transport failures (upload failed, file fetch / import failed, ...). Empty: only an AD_Issue is written.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.NotifyRoleId', TO_TIMESTAMP('2026-12-06 21:00:00','YYYY-MM-DD HH24:MI:SS'), 100, '')
;
