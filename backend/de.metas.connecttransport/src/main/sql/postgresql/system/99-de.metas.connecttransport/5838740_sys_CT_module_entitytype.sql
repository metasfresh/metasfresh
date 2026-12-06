-- Connect-Transport (CT): dedicated module EntityType, so the generated model classes of the CT tables land in de.metas.connecttransport.model.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838740 (file prefix)
--   AD_EntityType 540336
-- Only the 4 CT tables and their own columns move; CT columns on core tables (M_Delivery_Planning, M_Shipper, ...) stay EntityType 'D'.

INSERT INTO AD_EntityType (AD_EntityType_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, EntityType, Name, Description, ModelPackage, Processing, IsDisplayed)
VALUES (540336, 0, 0, 'Y', now(), 100, now(), 100, 'de.metas.connecttransport', 'de.metas.connecttransport', 'Logics Connect-Transport (CT) interface', 'de.metas.connecttransport.model', 'N', 'Y')
;

UPDATE AD_Table
SET EntityType = 'de.metas.connecttransport', Updated = now(), UpdatedBy = 100
WHERE TableName IN ('CT_Tour', 'CT_Send', 'CT_DepotTimeWindow', 'CT_BPartner_DeliveryDay')
;

UPDATE AD_Column
SET EntityType = 'de.metas.connecttransport', Updated = now(), UpdatedBy = 100
WHERE AD_Table_ID IN (SELECT AD_Table_ID FROM AD_Table WHERE TableName IN ('CT_Tour', 'CT_Send', 'CT_DepotTimeWindow', 'CT_BPartner_DeliveryDay'))
;
