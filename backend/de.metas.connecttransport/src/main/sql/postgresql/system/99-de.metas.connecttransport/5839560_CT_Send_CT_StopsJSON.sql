-- Connect-Transport (CT): CT_Send.CT_StopsJSON = the file of the send (its stops as JSON), written in the send's own transaction from its
-- selection. The export uploads exactly this snapshot, so a later send of the same run that re-keys the plannings before this send's export
-- runs can no longer make this file partial or empty.
-- Internal technical column: written by the send code and read by the outbound-data process only; CT_Send has no window, hence no AD_Field.
-- Holds customer delivery addresses / names / e-mails (as sent to Connect-Transport), hence PersonalDataCategory P.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839560 (file prefix)
--   AD_Element 585721
--   AD_Column 593973

-- 1. Physical column
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD COLUMN CT_StopsJSON TEXT');

-- 2. Element
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585721 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 09:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_StopsJSON', 'CT-Stopps (JSON)', 'CT-Stopps (JSON)', 'Die Stopps der an Connect-Transport gesendeten Datei, wie beim Versand ausgewählt.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585721
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT stops (JSON)', PrintName = 'CT stops (JSON)', Description = 'The stops of the file sent to Connect-Transport, as selected by the send.', Updated = TO_TIMESTAMP('2026-12-10 09:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585721;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 09:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585721;

-- 3. Column (CT_Send 542662; Text Long reference 36)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593973 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 09:00:03','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 09:00:03','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585721, 'CT_StopsJSON', 36, NULL, NULL, 268435456,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'N',
     NULL, 'de.metas.connecttransport', 'P', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 593973
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585721);
