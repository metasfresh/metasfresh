-- Connect-Transport (CT): CT_Send.CT_FileSend_ID = the send whose export writes the upload file this send is part of.
-- One file per time slot: the runs sent in one slot (or by one manual action) go out in one file; every send of the file points to the
-- first send of that file, which points to itself and is the one exported. The upload result applies to every send of the file.
-- Internal technical link: set and read by the send code only. CT_Send has no window, so the column has no AD_Field.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839820 (file prefix)
--   AD_Element 585727
--   AD_Column 593990
--   AD_Reference 542168
-- Base-language texts are German, en_US is translated.

-- 1. Physical column (self reference)
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD COLUMN CT_FileSend_ID NUMERIC(10)');
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD CONSTRAINT CTFileSend_CTSend FOREIGN KEY (CT_FileSend_ID) REFERENCES public.CT_Send (CT_Send_ID) DEFERRABLE INITIALLY DEFERRED');

-- 2. Element
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585727 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-11 09:30:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-11 09:30:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_FileSend_ID', 'Datei-Versand', 'Datei-Versand', 'Der Connect-Transport-Versand, dessen Export die Upload-Datei schreibt, zu der dieser Versand gehört.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585727
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'File send', PrintName = 'File send', Description = 'The Connect-Transport send whose export writes the upload file this send is part of.', Updated = TO_TIMESTAMP('2026-12-11 09:30:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585727;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-11 09:30:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585727;

-- 3. Table reference CT_Send (key CT_Send_ID 593906, display DocumentNo 593914)
INSERT INTO AD_Reference (AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, IsOrderByValue, Updated, UpdatedBy, AD_Reference_ID, ValidationType, Name, Description, EntityType)
VALUES (0, 0, 'Y', TO_TIMESTAMP('2026-12-11 09:30:03','YYYY-MM-DD HH24:MI:SS'), 100, 'N', TO_TIMESTAMP('2026-12-11 09:30:03','YYYY-MM-DD HH24:MI:SS'), 100, 542168 /*From ID Server*/, 'T', 'CT_Send', 'Connect-Transport-Versände', 'de.metas.connecttransport');
INSERT INTO AD_Reference_Trl (AD_Language, AD_Reference_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Reference_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Reference t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Reference_ID = 542168
  AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Reference_ID = t.AD_Reference_ID);
INSERT INTO AD_Ref_Table (AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Reference_ID, AD_Table_ID, AD_Key, AD_Display, IsValueDisplayed, ShowInactiveValues, EntityType)
VALUES (0, 0, 'Y', TO_TIMESTAMP('2026-12-11 09:30:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-11 09:30:04','YYYY-MM-DD HH24:MI:SS'), 100, 542168, 542662, 593906, 593914, 'N', 'N', 'de.metas.connecttransport');

-- 4. Column (CT_Send 542662; Search reference 30 with the table reference above)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593990 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-11 09:30:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-11 09:30:05','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585727, 'CT_FileSend_ID', 30, 542168, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 593990
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585727);
