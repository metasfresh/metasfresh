-- Connect-Transport (CT): Sysconfig de.metas.connecttransport.SpaceExcludedProductCategoryNames: the shipped default listed one customer's product-category names;
-- the default is now empty (nothing excluded) and the value is configured per instance. Only the old shipped default is reset;
-- an instance value that was changed already stays untouched.
-- No new IDs besides the file prefix:
--   AD_MigrationScript 5839510 (file prefix, from the central ID server)

SELECT backup_table('AD_SysConfig', '_ct_spaceexcluded');
UPDATE AD_SysConfig SET Value = '', Description = 'Comma-separated M_Product_Category names (case-insensitive) whose quantity is not counted as space of a Connect-Transport stop. Empty: every category counts. Configured per instance.',
       Updated = TO_TIMESTAMP('2026-12-09 10:20:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 99
WHERE Name = 'de.metas.connecttransport.SpaceExcludedProductCategoryNames' AND Value = 'Sonstiges,Ventile,Zubehör,Dienstleistungen';
