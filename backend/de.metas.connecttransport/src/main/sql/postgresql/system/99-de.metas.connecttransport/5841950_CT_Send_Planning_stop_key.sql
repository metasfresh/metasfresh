-- Connect-Transport (CT): CT_Send_Planning.CT_StopKey = the stop key the planning had in the file of the send. A re-entry or a re-keying clears the key from
-- the planning, a delivery address change moves it; the snapshot line keeps what metasfresh really issued, so an event of Connect-Transport for such a key
-- is recognised as "known, no longer planned" (an AD_Issue) and not reported to the dispatcher as an import error.
-- Not personal data (an id-built key, no name/address text): PersonalDataCategory NP. Reuses AD_Element 585663 (CT_StopKey).
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841950 (file prefix)
--   AD_Column 594048

-- 1. Physical column and the case-insensitive lookup (like M_Delivery_Planning: events carry the key in any case)
SELECT public.db_alter_table('CT_Send_Planning', 'ALTER TABLE public.CT_Send_Planning ADD COLUMN IF NOT EXISTS CT_StopKey VARCHAR(48)');
CREATE INDEX CT_Send_Planning_CT_StopKey_Upper ON CT_Send_Planning (UPPER(CT_StopKey));

-- 2. AD_Column + AD_Column_Trl
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(594048 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 16:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 16:00:00','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 585663, 'CT_StopKey', 10, NULL, NULL, 48,
     'N', 'N', 'N', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 594048
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 3. Propagate the element translation to the column
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585663);
