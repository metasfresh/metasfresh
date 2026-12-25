-- Connect-Transport (CT): the instant before which the feedback poller fetches nothing from the carrier (cut-over).
-- Shipped empty = not configured = nothing is fetched at all; the value is set per instance (ISO-8601 date-time with offset, e.g. 2027-01-18T15:40:00+01:00).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841790 (file prefix)
--   AD_SysConfig 541884

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541884 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-22 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Connect-Transport: the feedback poller fetches nothing before this instant (ISO-8601 date-time with offset, e.g. 2027-01-18T15:40:00+01:00). Empty: nothing is fetched. Configured per instance.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.FetchFrom', TO_TIMESTAMP('2026-12-22 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, '')
;
