-- Connect-Transport (CT): lock and picking-gate flags on M_ShipmentSchedule (CloningStrategy SK: a copied schedule starts unlocked).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838700
--   AD_Element 585689
--   AD_Element 585690
--   AD_Element 585691
--   AD_Column 593925
--   AD_Column 593926
--   AD_Column 593927

-- 1. Physical columns
ALTER TABLE M_ShipmentSchedule ADD COLUMN IsCT_Locked CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE M_ShipmentSchedule ADD COLUMN IsCT_Relevant CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE M_ShipmentSchedule ADD COLUMN IsCT_ReadyForPicking CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE M_ShipmentSchedule ADD CONSTRAINT M_ShipmentSchedule_IsCT_Locked_Check CHECK (IsCT_Locked IN ('Y','N'));
ALTER TABLE M_ShipmentSchedule ADD CONSTRAINT M_ShipmentSchedule_IsCT_Relevant_Check CHECK (IsCT_Relevant IN ('Y','N'));
ALTER TABLE M_ShipmentSchedule ADD CONSTRAINT M_ShipmentSchedule_IsCT_ReadyForPicking_Check CHECK (IsCT_ReadyForPicking IN ('Y','N'));

-- 2. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585689 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_Locked', 'CT gesperrt', 'CT gesperrt', 'Die Lieferdisposition wurde an Connect-Transport gesendet und ist gesperrt.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585689
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT locked', PrintName = 'CT locked', Description = 'The shipment schedule was sent to Connect-Transport and is locked.', Updated = TO_TIMESTAMP('2026-12-06 11:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585689;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585689;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585690 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:03','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_Relevant', 'CT relevant', 'CT relevant', 'Die Versandart der Lieferdisposition ist Reifenexpress (Connect-Transport).', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585690
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT relevant', PrintName = 'CT relevant', Description = 'The shipping type of the shipment schedule is Reifenexpress (Connect-Transport).', Updated = TO_TIMESTAMP('2026-12-06 11:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585690;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585690;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585691 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:06','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_ReadyForPicking', 'CT bereit zur Kommissionierung', 'CT bereit zur Kommissionierung', 'Die Lieferdisposition ist von Connect-Transport zur Kommissionierung freigegeben.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585691
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT ready for picking', PrintName = 'CT ready for picking', Description = 'The shipment schedule was released for picking by Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 11:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585691;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585691;

-- 3. AD_Column + AD_Column_Trl
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, CloningStrategy)
VALUES (593925 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:09','YYYY-MM-DD HH24:MI:SS'), 100, 500221, 585689, 'IsCT_Locked', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'N', 'D', 'NP', 0, 'SK');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, CloningStrategy)
VALUES (593926 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 500221, 585690, 'IsCT_Relevant', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'N', 'D', 'NP', 0, 'SK');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, CloningStrategy)
VALUES (593927 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:11','YYYY-MM-DD HH24:MI:SS'), 100, 500221, 585691, 'IsCT_ReadyForPicking', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'N', 'D', 'NP', 0, 'SK');
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID IN (500221)
  AND t.AD_Column_ID IN (593925, 593926, 593927)
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 4. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585689), (585690), (585691)) AS x(AD_Element_ID);
