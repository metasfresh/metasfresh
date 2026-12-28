-- Connect-Transport (CT): CT_Send_Planning.Qty = the quantity the planning had in the file of the send (the schedule's effective quantity to deliver
-- when the file was built). Stored, because the live quantity to deliver drops as the goods are picked; the tour labels count the pieces of this
-- quantity (the newest snapshot of the planning's current stop). Snapshot lines written before this column have none (NULL).
-- Updateable: the export sets it again from the file as built. Not personal data: PersonalDataCategory NP. Reuses AD_Element 526 (Qty).
-- IDs allocated from the central ID server:
--   AD_MigrationScript 5842730 (file prefix)
--   AD_Column 594101

-- 1. Physical column
SELECT public.db_alter_table('CT_Send_Planning', 'ALTER TABLE public.CT_Send_Planning ADD COLUMN IF NOT EXISTS Qty NUMERIC');

-- 2. AD_Column + AD_Column_Trl
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(594101 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 22:00:00','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 526, 'Qty', 29, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 594101
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 3. Propagate the element translation to the column
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(526);
