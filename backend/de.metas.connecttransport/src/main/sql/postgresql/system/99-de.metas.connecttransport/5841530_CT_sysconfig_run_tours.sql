-- Connect-Transport (CT): the two run tours (M_Tour_ID) the Connect-Transport runs are kept on, one per tour type. A tour is a run tour
-- only if it is named here, not because it has a tour type (M_Tour.TourType is vendor-neutral master data that any tour may carry).
-- Shipped empty: without a run tour of a tour type, its runs are not sent and the dispatcher is notified once a day. Configured per
-- instance, at system level (ConfigurationLevel S: the value is read for client 0 / org 0 only).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841530 (file prefix)
--   AD_SysConfig 541882
--   AD_SysConfig 541883

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541882 /*From ID Server*/, 'S', TO_TIMESTAMP('2026-12-21 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'M_Tour_ID of the Connect-Transport run tour of the night tours. Empty: night runs are not sent. Configured per instance.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.RunTourId.Night', TO_TIMESTAMP('2026-12-21 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100, '')
;

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541883 /*From ID Server*/, 'S', TO_TIMESTAMP('2026-12-21 20:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'M_Tour_ID of the Connect-Transport run tour of the day tours. Empty: day runs are not sent. Configured per instance.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.RunTourId.Day', TO_TIMESTAMP('2026-12-21 20:00:01','YYYY-MM-DD HH24:MI:SS'), 100, '')
;
