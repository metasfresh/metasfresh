-- Connect-Transport (CT): carry the delivery-location flag over to the neutral column from 5839480.
-- 1. copy the values of the old column (backup first, business table), 2. repoint the existing window field to the new column.
-- No new IDs besides the file prefix:
--   AD_MigrationScript 5839490 (file prefix, from the central ID server)

SELECT backup_table('c_bpartner_location', '_ct_deliveryallowed');
UPDATE C_BPartner_Location SET IsCT_DeliveryAllowed = IsCT_ReifenexpressAllowed WHERE IsCT_ReifenexpressAllowed = 'Y';

-- the field keeps its tab, position and UI element; only column and the element-derived texts change
UPDATE AD_Field f SET AD_Column_ID = 593969, Name = e.Name, Description = e.Description, Help = e.Help,
       Updated = TO_TIMESTAMP('2026-12-09 10:10:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
FROM AD_Element e
WHERE e.AD_Element_ID = 585716 AND f.AD_Column_ID = 593929;

SELECT update_FieldTranslation_From_AD_Name_Element(585716);

-- the UI element of that field carries its own name copy
UPDATE AD_UI_Element ue SET Name = f.Name, Updated = TO_TIMESTAMP('2026-12-09 10:10:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
FROM AD_Field f
WHERE f.AD_Column_ID = 593969 AND ue.AD_Field_ID = f.AD_Field_ID;
