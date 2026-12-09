-- Connect-Transport (CT): remove the customer-specific delivery-location flag replaced by IsCT_DeliveryAllowed (5839480, values copied in 5839490).
-- Pre-drop dependency sweep on the live DB: no view, function, validation rule, virtual column or EXP_FormatLine references it;
-- the only AD_Field was repointed in 5839490.
-- No new IDs besides the file prefix:
--   AD_MigrationScript 5839500 (file prefix, from the central ID server)

SELECT backup_table('c_bpartner_location', '_ct_dropoldflag');

DELETE FROM AD_Column_Trl WHERE AD_Column_ID = 593929;
DELETE FROM AD_Column WHERE AD_Column_ID = 593929;
DELETE FROM AD_Element_Trl WHERE AD_Element_ID = 585692;
DELETE FROM AD_Element WHERE AD_Element_ID = 585692;

SELECT db_alter_table('C_BPartner_Location', 'ALTER TABLE C_BPartner_Location DROP COLUMN IsCT_ReifenexpressAllowed');
