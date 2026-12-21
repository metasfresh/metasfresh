-- Connect-Transport (CT): the CT tables and their columns get the module EntityType (created in 5838670), so their generated model classes land in de.metas.connecttransport.model.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838740 (file prefix)
-- Only the CT tables and their own columns move here; the Connect-Transport integration columns on core tables carry this EntityType
-- (with IsForceIncludeInGeneratedModel = Y) from their own migrations, the vendor-neutral master data columns stay EntityType 'D'.

UPDATE AD_Table
SET EntityType = 'de.metas.connecttransport', Updated = TO_TIMESTAMP('2026-12-06 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE TableName IN ('CT_Send', 'CT_DepotTimeWindow', 'CT_BPartner_DeliveryDay')
;

UPDATE AD_Column
SET EntityType = 'de.metas.connecttransport', Updated = TO_TIMESTAMP('2026-12-06 10:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID IN (SELECT AD_Table_ID FROM AD_Table WHERE TableName IN ('CT_Send', 'CT_DepotTimeWindow', 'CT_BPartner_DeliveryDay'))
;
