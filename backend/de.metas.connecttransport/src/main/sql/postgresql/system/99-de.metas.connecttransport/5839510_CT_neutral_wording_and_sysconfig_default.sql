-- Connect-Transport (CT): neutral wording.
-- 1. IsCT_Relevant element description no longer names the carrier-specific brand.
-- 2. Sysconfig de.metas.connecttransport.SpaceExcludedProductCategoryNames: the shipped default listed one customer's product-category names;
--    the default is now empty (nothing excluded) and the value is configured per instance. Only the old shipped default is reset;
--    an instance value that was changed already stays untouched.
-- No new IDs besides the file prefix:
--   AD_MigrationScript 5839510 (file prefix, from the central ID server)

UPDATE AD_Element SET Description = 'Die Versandart der Lieferdisposition ist Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-09 10:20:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585690;
UPDATE AD_Element_Trl SET Description = 'Die Versandart der Lieferdisposition ist Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-09 10:20:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585690 AND AD_Language <> 'en_US';
UPDATE AD_Element_Trl SET Description = 'The shipping type of the shipment schedule is Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-09 10:20:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585690 AND AD_Language = 'en_US';
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585690);

SELECT backup_table('AD_SysConfig', '_ct_spaceexcluded');
UPDATE AD_SysConfig SET Value = '', Description = 'Comma-separated M_Product_Category names (case-insensitive) whose quantity is not counted as space of a Connect-Transport stop. Empty: every category counts. Configured per instance.',
       Updated = TO_TIMESTAMP('2026-12-09 10:20:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 99
WHERE Name = 'de.metas.connecttransport.SpaceExcludedProductCategoryNames' AND Value = 'Sonstiges,Ventile,Zubehör,Dienstleistungen';
