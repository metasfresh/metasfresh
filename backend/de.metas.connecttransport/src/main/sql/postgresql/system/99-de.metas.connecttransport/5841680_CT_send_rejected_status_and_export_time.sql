-- Connect-Transport (CT): upload outcome follow-ups.
-- * CT_Send status list value R "Rejected": rejected for good (an HTTP 4xx other than 408 and 429, or any rejection that arrived after the result was declared unknown), the final send is not retried automatically
-- * check constraint of CT_Send.CT_SendStatus: allows the list values U (result unknown, previous script) and R
-- * CT_Send.CT_ExportedAt: when the export of the send was invoked (set by code); an upload awaits its answer for the read timeout after it, then its result is unknown
--   (Connect-Transport integration state: EntityType de.metas.connecttransport; internal, set and read by code only, hence no AD_Field)
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841680 (file prefix)
--   AD_Ref_List 544426
--   AD_Element 585742 (CT_ExportedAt)
--   AD_Column 594007 (CT_Send.CT_ExportedAt)
-- Base-language texts are German, en_US and fr_CH are translated.

-- 1. Status R (reference 542164)
INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Reference_ID, AD_Ref_List_ID, Value, Name, EntityType, ValueName)
VALUES (0, 0, 'Y', TO_TIMESTAMP('2026-12-22 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 542164, 544426 /*From ID Server*/, 'R', 'Abgelehnt', 'de.metas.connecttransport', 'R')
;

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544426
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID)
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Rejected', Updated = TO_TIMESTAMP('2026-12-22 11:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544426
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Rejeté', Updated = TO_TIMESTAMP('2026-12-22 11:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Ref_List_ID = 544426
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Ref_List_ID = 544426
;

SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send DROP CONSTRAINT IF EXISTS CT_Send_CT_SendStatus_Check');
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD CONSTRAINT CT_Send_CT_SendStatus_Check CHECK (CT_SendStatus IN (''P'', ''S'', ''E'', ''U'', ''R''))');

-- 2. Element and column CT_ExportedAt
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD COLUMN CT_ExportedAt TIMESTAMP WITH TIME ZONE');

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585742 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 11:01:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 11:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ExportedAt', 'Exportiert am', 'Exportiert am', 'Zeitpunkt, zu dem der Export der Übertragung angestoßen wurde; ab dann wartet sie auf die Antwort von Connect-Transport', 'de.metas.connecttransport')
;

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585742
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID)
;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Exported at', PrintName = 'Exported at', Description = 'When the export of the send was invoked; from then on it awaits the answer of Connect-Transport', Updated = TO_TIMESTAMP('2026-12-22 11:01:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585742
;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:01:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585742
;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Exporté le', PrintName = 'Exporté le', Description = 'Moment où l''export de l''envoi a été lancé; il attend ensuite la réponse de Connect-Transport', Updated = TO_TIMESTAMP('2026-12-22 11:01:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585742
;

INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel)
SELECT 594007 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 11:01:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 11:01:04','YYYY-MM-DD HH24:MI:SS'), 100,
       t.AD_Table_ID, 585742, 'CT_ExportedAt', 16, NULL, NULL, 29,
       'N', 'N', 'N', 'Y', 'N', 'N', NULL,
       'N', 'N', 'N', 'Y',
       NULL, 'de.metas.connecttransport', 'NP', 0, 'Y'
FROM AD_Table t WHERE t.TableName = 'CT_Send'
;

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 594007
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID)
;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585742, NULL);
