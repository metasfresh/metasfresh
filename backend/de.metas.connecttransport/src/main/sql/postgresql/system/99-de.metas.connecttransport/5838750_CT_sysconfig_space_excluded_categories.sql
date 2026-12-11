-- Connect-Transport (CT): product categories (M_Product_Category.Name, comma list, case-insensitive) whose quantity does not count as stop space.
-- Shipped empty (every category counts); configured per instance.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838750 (file prefix)
--   AD_SysConfig 541870

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541870 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-06 18:35:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Comma-separated M_Product_Category names (case-insensitive) whose quantity is not counted as space of a Connect-Transport stop. Empty: every category counts. Configured per instance.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.SpaceExcludedProductCategoryNames', TO_TIMESTAMP('2026-12-06 18:35:00','YYYY-MM-DD HH24:MI:SS'), 100, '')
;
